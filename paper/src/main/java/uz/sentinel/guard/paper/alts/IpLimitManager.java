package uz.sentinel.guard.paper.alts;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import uz.sentinel.guard.network.IpAddresses;
import uz.sentinel.guard.network.IpLimit;
import uz.sentinel.guard.paper.GuardPlugin;
import uz.sentinel.guard.paper.network.NetworkService;
import uz.sentinel.guard.paper.util.DataFiles;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Accounts per address (config "ip-limit"). Network mode keeps the slots in the shared database (the Velocity proxy
 * enforces the same table); a single server keeps them in ip_slots.yml.
 */
public final class IpLimitManager {
    private final GuardPlugin plugin;
    private final File file;
    private final Map<UUID, IpLimit.Slot> local = new HashMap<>(); // guarded by this
    private boolean dirty; // guarded by this
    private volatile IpLimit.Settings settings = IpLimit.Settings.OFF;

    public IpLimitManager(GuardPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ip_slots.yml");
        reload();
        load();
    }

    public IpLimit.Settings settings() { return settings; }

    public void reload() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("ip-limit");
        if (c == null || !c.getBoolean("enabled", false)) { settings = IpLimit.Settings.OFF; return; }
        Map<String, Integer> overrides = new HashMap<>();
        for (String entry : c.getStringList("per-ip")) { // "ip=limit"; a section would split IPv4 keys at the dots
            int eq = entry.lastIndexOf('=');
            try {
                if (eq > 0) overrides.put(entry.substring(0, eq).trim(), Integer.parseInt(entry.substring(eq + 1).trim()));
                else plugin.getLogger().warning("ip-limit.per-ip: expected \"ip=limit\", got \"" + entry + "\"");
            } catch (NumberFormatException e) {
                plugin.getLogger().warning("ip-limit.per-ip: bad limit in \"" + entry + "\"");
            }
        }
        settings = new IpLimit.Settings(c.getInt("max-accounts", 3), TimeUnit.DAYS.toMillis(Math.max(0, c.getLong("forget-after-days", 30))),
                overrides, new HashSet<>(c.getStringList("exempt-players")));
    }

    /**
     * Called on the async login thread. Moves the account's slot to this address when the join is allowed.
     * @return the kick message, or null when the player may join
     */
    public String check(UUID uuid, String name, String ip) {
        IpLimit.Settings current = settings;
        String network = IpAddresses.network(ip);
        if (!current.enabled() || network == null || plugin.getStaffRegistry().isStaff(uuid)) return null;
        List<IpLimit.Slot> blockers;
        try {
            NetworkService service = plugin.getNetwork();
            blockers = service != null
                    ? service.submit(store -> store.claimIpSlot(uuid, name, ip, current, Instant.now())).get(5, TimeUnit.SECONDS)
                    : claimLocal(uuid, name, network, current);
        } catch (Exception e) {
            // A limiter outage never locks players out; bans are checked separately and still deny on database errors.
            plugin.getLogger().log(Level.WARNING, "IP limit check failed for " + name + "; letting them in", e);
            return null;
        }
        if (blockers.isEmpty()) return null;
        int limit = current.limitFor(network);
        String names = String.join(", ", blockers.stream().map(s -> s.name() == null ? s.player().toString().substring(0, 8) : s.name()).toList());
        String alert = plugin.getConfigManager().colorize(plugin.getConfig().getString("ip-limit.staff-alert",
                        "&8[&cIP-LIMIT&8] &e{player} &7kira olmadi: &f{ip} &7da {count}/{limit} akkaunt bor (&f{accounts}&7)"))
                .replace("{player}", name).replace("{ip}", network).replace("{count}", String.valueOf(blockers.size()))
                .replace("{limit}", String.valueOf(limit)).replace("{accounts}", names);
        plugin.getLogger().info("IP limit: " + name + " refused on " + network + " (" + blockers.size() + "/" + limit + ": " + names + ")");
        uz.sentinel.common.Sched.global(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.hasPermission("sentinel.guard.alts")) p.sendMessage(alert);
        });
        return plugin.getConfigManager().colorize(plugin.getConfig().getString("ip-limit.kick-message",
                        "&cBu IP manzildan allaqachon {count} ta akkaunt o'ynaydi (limit: {limit}).\n&7Boshqa akkauntingizdan kiring yoki adminga murojaat qiling."))
                .replace("{count}", String.valueOf(blockers.size())).replace("{limit}", String.valueOf(limit));
    }

    private synchronized List<IpLimit.Slot> claimLocal(UUID uuid, String name, String network, IpLimit.Settings current) {
        long now = System.currentTimeMillis();
        List<IpLimit.Slot> blockers = IpLimit.blockers(uuid, name, network, local.values(), current, now);
        if (blockers.isEmpty() && !current.exempt(uuid, name)) {
            local.put(uuid, new IpLimit.Slot(uuid, name, network, now));
            dirty = true;
        }
        return blockers;
    }

    /** The slots on an address, oldest first (all of them, also forgotten ones, so staff see the whole picture). */
    public List<IpLimit.Slot> slotsOn(String ip) throws Exception {
        String network = IpAddresses.network(ip);
        if (network == null) return List.of();
        NetworkService service = plugin.getNetwork();
        List<IpLimit.Slot> slots;
        if (service != null) slots = service.submit(store -> store.ipSlots(network)).get(5, TimeUnit.SECONDS);
        else synchronized (this) { slots = local.values().stream().filter(s -> network.equals(s.network())).toList(); }
        List<IpLimit.Slot> sorted = new ArrayList<>(slots);
        sorted.sort(Comparator.comparingLong(IpLimit.Slot::lastSeenMs));
        return sorted;
    }

    public Optional<IpLimit.Slot> slotOf(UUID uuid) throws Exception {
        NetworkService service = plugin.getNetwork();
        if (service != null) return service.submit(store -> store.ipSlotOf(uuid)).get(5, TimeUnit.SECONDS);
        synchronized (this) { return Optional.ofNullable(local.get(uuid)); }
    }

    public boolean release(UUID uuid) throws Exception {
        NetworkService service = plugin.getNetwork();
        if (service != null) return service.submit(store -> store.releaseIpSlot(uuid)).get(5, TimeUnit.SECONDS);
        synchronized (this) {
            boolean removed = local.remove(uuid) != null;
            dirty |= removed;
            return removed;
        }
    }

    private synchronized void load() {
        local.clear();
        if (!file.exists()) return;
        ConfigurationSection players = DataFiles.load(file, "players", plugin.getLogger());
        if (players == null) return;
        for (String key : players.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                String network = IpAddresses.network(players.getString(key + ".ip"));
                if (network != null) local.put(uuid, new IpLimit.Slot(uuid, players.getString(key + ".name"), network, players.getLong(key + ".last-seen")));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("ip_slots.yml: skipping bad entry " + key);
            }
        }
    }

    public void save() {
        String data;
        synchronized (this) {
            if (!dirty) return;
            dirty = false;
            YamlConfiguration out = new YamlConfiguration();
            out.createSection("players"); // present even without slots, so an empty list is not taken for a damaged file
            for (IpLimit.Slot s : local.values()) {
                String key = "players." + s.player();
                out.set(key + ".name", s.name());
                out.set(key + ".ip", s.network());
                out.set(key + ".last-seen", s.lastSeenMs());
            }
            data = out.saveToString();
        }
        try {
            DataFiles.save(file, data);
        } catch (IOException e) {
            synchronized (this) { dirty = true; }
            plugin.getLogger().log(Level.SEVERE, "Could not save ip_slots.yml", e);
        }
    }
}
