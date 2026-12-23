package uz.sentinel.guard.paper.network;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import uz.sentinel.guard.network.JdbcPunishmentStore;
import uz.sentinel.guard.network.NetworkPlayer;
import uz.sentinel.guard.network.NetworkPunishment;
import uz.sentinel.guard.network.NetworkSus;
import uz.sentinel.guard.network.OutboxCursor;
import uz.sentinel.guard.network.OutboxEvent;
import uz.sentinel.guard.network.ServerScope;
import uz.sentinel.guard.paper.GuardPlugin;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Network mode: MariaDB is authoritative. All JDBC runs on a bounded executor; results are
 * handed back to the server thread. Redis (optional) only wakes the outbox poller and carries staff chat.
 */
public final class NetworkService implements AutoCloseable {
    @FunctionalInterface
    public interface SqlCall<T> { T call(JdbcPunishmentStore store) throws Exception; }

    private final GuardPlugin plugin;
    private final String serverId;
    private final ServerScope scope;
    private final HikariDataSource pool;
    private final JdbcPunishmentStore store;
    private final ThreadPoolExecutor executor;
    private final AtomicBoolean polling = new AtomicBoolean();
    private final OutboxCursor cursor;
    private volatile boolean closed;
    private uz.sentinel.common.Sched.Task pollTask, pruneTask;
    private RedisBridge redis;

    private NetworkService(GuardPlugin plugin, ConfigurationSection section) throws Exception {
        this.plugin = plugin;
        this.serverId = section.getString("server-id", "server");
        if (serverId.isBlank() || serverId.length() > 128) throw new IllegalArgumentException("network.server-id must be 1-128 characters");
        this.scope = new ServerScope(serverId, section.getBoolean("scope.enforce-bans", true), section.getBoolean("scope.enforce-mutes", true));
        ConfigurationSection db = section.getConfigurationSection("database");
        if (db == null) throw new IllegalArgumentException("network.database section missing");
        HikariConfig config = new HikariConfig();
        config.setPoolName("SentinelGuard-" + serverId);
        config.setDriverClassName(db.getString("driver", "org.mariadb.jdbc.Driver"));
        config.setJdbcUrl(db.getString("jdbc-url"));
        config.setUsername(db.getString("username"));
        config.setPassword(db.getString("password"));
        int poolSize = Math.max(2, db.getInt("pool-size", 4));
        config.setMaximumPoolSize(poolSize);
        config.setConnectionTimeout(3000);
        config.setValidationTimeout(2000);
        // Hosts close idle connections after as little as 30-60 s (MariaDB wait_timeout); a connection is probed every
        // 20 s so it never idles that long, and replaced before it can reach the limit (maxLifetime counts from creation).
        config.setKeepaliveTime(Math.max(10_000L, db.getLong("keepalive-seconds", 20L) * 1000L));
        config.setMaxLifetime(Math.max(config.getKeepaliveTime() + 10_000L, db.getLong("max-lifetime-seconds", 240L) * 1000L));
        config.addDataSourceProperty("connectTimeout", "3000");
        config.addDataSourceProperty("socketTimeout", "5000");
        AtomicInteger threads = new AtomicInteger();
        this.executor = new ThreadPoolExecutor(poolSize, poolSize, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2048), r -> {
            Thread t = new Thread(r, "SentinelGuard-DB-" + threads.incrementAndGet());
            t.setDaemon(true);
            return t;
        }, new ThreadPoolExecutor.AbortPolicy());
        HikariDataSource created = new HikariDataSource(config);
        try {
            JdbcPunishmentStore ready = new JdbcPunishmentStore(created);
            ready.initialize();
            ready.registerServer(scope, Instant.now()); // proxy and other servers learn what this server enforces
            this.store = ready;
            this.pool = created;
            this.cursor = OutboxCursor.atEnd(ready);
        } catch (Exception e) {
            created.close();
            executor.shutdownNow();
            throw e;
        }
    }

    /** Blocking start; call from onEnable (database must be reachable before players join). */
    public static NetworkService start(GuardPlugin plugin, ConfigurationSection section) throws Exception {
        NetworkService service = new NetworkService(plugin, section);
        long interval = Math.max(10L, section.getLong("poll-interval-ticks", 40L));
        service.pollTask = uz.sentinel.common.Sched.asyncTimer(plugin, service::poll, interval, interval);
        long retentionDays = Math.max(1L, section.getLong("outbox-retention-days", 7L));
        service.pruneTask = uz.sentinel.common.Sched.asyncTimer(plugin, () -> service.submit(store -> {
            int removed = store.pruneOutbox(Instant.now().minus(Duration.ofDays(retentionDays)));
            if (removed > 0) plugin.getLogger().fine("Pruned " + removed + " outbox rows");
            return removed;
        }), 20L * 60, 20L * 3600);
        ConfigurationSection redis = section.getConfigurationSection("redis");
        if (redis != null && redis.getBoolean("enabled", false)) {
            try {
                service.redis = new RedisBridge(plugin, service, redis.getString("uri", "redis://127.0.0.1:6379"),
                        redis.getString("channel", "sentinelguard"));
                service.redis.start();
            } catch (LinkageError | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Redis unavailable; SQL polling remains authoritative.", e);
                service.redis = null;
            }
        }
        return service;
    }

    public String serverId() { return serverId; }
    /** Whether bans (account and IP) given anywhere apply on this server. */
    public boolean enforcesBans() { return scope.enforceBans(); }
    /** Whether mutes given anywhere apply on this server. */
    public boolean enforcesMutes() { return scope.enforceMutes(); }
    /** Whether punishments of this type are enforced, and therefore announced, here. */
    public boolean enforces(NetworkPunishment.Type type) { return scope.enforces(type); }
    public JdbcPunishmentStore store() { return store; }
    public long lastSequence() { return cursor.last(); }
    public boolean redisConnected() { return redis != null && redis.connected(); }

    /** Runs blocking SQL on the database executor. */
    public <T> CompletableFuture<T> submit(SqlCall<T> call) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (closed) { future.completeExceptionally(new IllegalStateException("Network service closed")); return future; }
        try {
            executor.execute(() -> {
                try { future.complete(call.call(store)); }
                catch (Throwable t) { future.completeExceptionally(t); }
            });
        } catch (RejectedExecutionException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /** Completes on the server thread; failures are logged and passed to onError. */
    public <T> void submit(SqlCall<T> call, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        submit(call).whenComplete((value, error) -> sync(() -> {
            if (error == null) { onSuccess.accept(value); return; }
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            plugin.getLogger().log(Level.WARNING, "SentinelGuard database operation failed", cause);
            onError.accept(cause);
        }));
    }

    public void sync(Runnable task) {
        if (!plugin.isEnabled()) return;
        if (Bukkit.isPrimaryThread()) task.run(); else uz.sentinel.common.Sched.global(plugin, task);
    }

    private record Changes(List<NetworkPunishment> punishments, List<NetworkPlayer> players, Map<UUID, Optional<NetworkSus>> sus) {}

    private interface Row<T> { Optional<T> of(UUID id) throws java.sql.SQLException; }

    /** A row that cannot be parsed is logged and skipped, so it does not stop every later change. A database error is retried. */
    private <T> Optional<T> read(String what, UUID id, Row<T> row) throws java.sql.SQLException {
        try {
            return row.of(id);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Skipped the " + what + " row " + id + ": it cannot be read", e);
            return Optional.empty();
        }
    }

    /** Reads committed outbox events and applies them; safe to call from any thread. */
    public void poll() {
        if (closed || !polling.compareAndSet(false, true)) return;
        submit(s -> {
            List<NetworkPunishment> punishments = new ArrayList<>();
            Set<UUID> players = new LinkedHashSet<>(), sus = new LinkedHashSet<>();
            List<OutboxEvent> events = cursor.unread();
            for (OutboxEvent event : events) {
                switch (event.action()) {
                    case CREATED, REVOKED -> { if (event.punishmentId() != null) read("punishment", event.punishmentId(), s::find).ifPresent(punishments::add); }
                    case PLAYER -> { if (event.player() != null) players.add(event.player()); }
                    case SUS -> { if (event.player() != null) sus.add(event.player()); }
                    case UNKNOWN -> plugin.getLogger().warning("Skipped outbox row " + event.sequence() + ": this version cannot read it.");
                }
            }
            List<NetworkPlayer> playerRows = new ArrayList<>();
            for (UUID id : players) read("player", id, s::player).ifPresent(playerRows::add);
            Map<UUID, Optional<NetworkSus>> susRows = new LinkedHashMap<>();
            for (UUID id : sus) susRows.put(id, s.sus(id));
            events.forEach(cursor::done);
            return new Changes(punishments, playerRows, susRows);
        }).whenComplete((changes, error) -> {
            polling.set(false);
            if (error != null) {
                plugin.getLogger().log(Level.WARNING, "Outbox poll failed; will retry", error);
                return;
            }
            if (changes.punishments().isEmpty() && changes.players().isEmpty() && changes.sus().isEmpty()) return;
            sync(() -> {
                changes.players().forEach(plugin.getAltManager()::applyRemote);
                changes.sus().forEach((id, row) -> plugin.getSusManager().applyRemote(id, row.orElse(null)));
                changes.punishments().forEach(plugin.getPunishmentManager()::applyRemote);
            });
        });
    }

    /** Signal other servers that a commit happened; they still read the change from SQL. */
    public void publishChange() {
        if (redis != null) redis.publish("wake");
    }

    /** Network staff chat; returns false when Redis is not connected (caller shows it locally only). */
    public boolean publishStaffChat(String sender, String message) {
        return redis != null && redis.publish("sc\t" + serverId + "\t" + sender + "\t" + message);
    }

    @Override
    public void close() {
        closed = true;
        if (pollTask != null) pollTask.cancel();
        if (pruneTask != null) pruneTask.cancel();
        if (redis != null) redis.close();
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        pool.close();
    }
}
