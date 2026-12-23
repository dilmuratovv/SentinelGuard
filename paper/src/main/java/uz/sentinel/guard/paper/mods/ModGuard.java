package uz.sentinel.guard.paper.mods;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import uz.sentinel.guard.paper.GuardPlugin;

/**
 * Banned mods: checks the plugin channels a client declares (on join, a moment later, and whenever it registers more)
 * and its client brand. A match kicks the player (action kick) or only tells staff (action alert). Clients that hide
 * their channels are not seen: this stops mods that announce themselves, it is not a full mod inventory.
 */
public final class ModGuard implements Listener {
    public static final String BYPASS = "sentinel.guard.mods.bypass";
    public static final String ALERTS = "sentinel.guard.mods.alerts";

    private final GuardPlugin plugin;
    private volatile ModPolicy policy = new ModPolicy(List.of(), List.of(), List.of(), s -> { });
    private volatile boolean enabled, kick, addSus;
    /** True only while reload() inspects the players already online: that pass reports but never kicks. */
    private volatile boolean reloading;
    private volatile int delayTicks;
    /** Human-readable mod names by namespace / channel / "brand:x" (mods.display-names), lower case keys. */
    private volatile Map<String, String> names = Map.of();
    private final Map<UUID, uz.sentinel.common.Sched.Task> rechecks = new ConcurrentHashMap<>();
    /** Players already handled this session (one alert / kick per player, not one per channel). */
    private final Set<UUID> handled = ConcurrentHashMap.newKeySet();
    private final AtomicLong detections = new AtomicLong(), kicks = new AtomicLong();
    /** Last staff alert per player and mod, and how many repeats were folded into the next one. */
    private final Map<String, long[]> alerted = new ConcurrentHashMap<>();
    private volatile long mergeMillis = 60_000L;

    public ModGuard(GuardPlugin plugin) { this.plugin = plugin; }

    public void reload() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("mods");
        if (c == null) {
            enabled = false;
            plugin.getLogger().warning("config.yml has no 'mods:' section: banned-mod blocking is OFF. Copy the 'mods:' block from the"
                    + " plugin's default config.yml (an old config is not updated automatically).");
            return;
        }
        enabled = c.getBoolean("enabled", true);
        alerted.clear();
        mergeMillis = Math.max(0, c.getLong("alert-merge-seconds", 60)) * 1000L;
        String action = c.getString("action", "kick").trim().toLowerCase(Locale.ROOT);
        if (!action.equals("kick") && !action.equals("alert")) {
            plugin.getLogger().warning("mods.action must be kick or alert (was '" + action + "'); using kick.");
            action = "kick";
        }
        kick = action.equals("kick");
        addSus = c.getBoolean("add-sus", true);
        delayTicks = Math.max(1, Math.min(200, c.getInt("join-check-delay-ticks", 20)));
        policy = new ModPolicy(c.getStringList("blacklisted-channels"), c.getStringList("blacklisted-namespaces"),
                c.getStringList("blacklisted-brands"),
                bad -> plugin.getLogger().warning("mods: ignored invalid entry '" + bad + "' (use namespace or namespace:path, lower case)"));
        Map<String, String> n = new HashMap<>();
        ConfigurationSection dn = c.getConfigurationSection("display-names");
        if (dn != null) for (String k : dn.getKeys(false)) {
            String v = dn.getString(k);
            if (v != null && !v.isBlank()) n.put(k.toLowerCase(Locale.ROOT), v.trim());
        }
        names = Map.copyOf(n);
        handled.clear();
        // A reload must not kick everyone online at once (staff included): players already in the game are only
        // reported to staff and /sus now, and are checked again, with a kick, the next time they join.
        reloading = true;
        try { if (enabled) for (Player p : Bukkit.getOnlinePlayers()) inspectAll(p); }
        finally { reloading = false; }
    }

    public void close() {
        rechecks.values().forEach(uz.sentinel.common.Sched.Task::cancel);
        rechecks.clear();
        handled.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        handled.remove(p.getUniqueId());
        inspectAll(p);
        uz.sentinel.common.Sched.Task old = rechecks.put(p.getUniqueId(), uz.sentinel.common.Sched.entityLater(plugin, p, () -> {
            rechecks.remove(p.getUniqueId());
            if (p.isOnline()) inspectAll(p);
        }, delayTicks));
        if (old != null) old.cancel();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent e) {
        uz.sentinel.common.Sched.Task t = rechecks.remove(e.getPlayer().getUniqueId());
        if (t != null) t.cancel();
        handled.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void register(PlayerRegisterChannelEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        String channel = e.getChannel();
        // may arrive off the main thread; judge on it, after the registration has finished
        Player who = e.getPlayer();
        uz.sentinel.common.Sched.entity(plugin, who, () -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) inspect(p, channel, policy.channel(channel));
        });
    }

    private void inspectAll(Player p) {
        if (!enabled || p == null || !p.isOnline()) return;
        ModPolicy pol = policy;
        String brand = brand(p);
        Optional<String> byBrand = pol.brand(brand);
        if (byBrand.isPresent()) { inspect(p, "brand " + brand, byBrand); return; }
        for (String ch : p.getListeningPluginChannels()) {
            Optional<String> rule = pol.channel(ch);
            if (rule.isPresent()) { inspect(p, ch, rule); return; }
        }
    }

    private static String brand(Player p) {
        try { return p.getClientBrandName(); } catch (Throwable t) { return null; }
    }

    private void inspect(Player p, String what, Optional<String> rule) {
        if (!enabled || rule.isEmpty() || !p.isOnline() || p.hasPermission(BYPASS) || !handled.add(p.getUniqueId())) return;
        detections.incrementAndGet();
        String ruleText = rule.get();
        String mod = displayName(ruleText);
        String clean = what.replaceAll("[^A-Za-z0-9:/._ -]", "?");
        plugin.getLogger().info("Banned mod: " + p.getName() + " " + clean + " (rule " + ruleText + ", action " + (kick ? "kick" : "alert") + ")");
        var cfg = plugin.getConfigManager();
        String alert = cfg.colorize(plugin.getConfig().getString("mods.alert-format",
                        "&8[&cMOD&8] &e{player} &7taqiqlangan mod: &c{mod} &8({action})")
                .replace("{player}", p.getName()).replace("{mod}", mod).replace("{rule}", ruleText).replace("{channel}", clean)
                .replace("{action}", kick ? "kick" : "alert"));
        // the first alert goes out at once; a player who keeps rejoining with the same mod is folded into one later line
        long now = System.currentTimeMillis();
        long[] seen = alerted.computeIfAbsent(p.getUniqueId() + "|" + ruleText, k -> new long[] { 0, 0 });
        long folded = -1; // -1: too soon, folded into the next alert
        synchronized (seen) {
            if (seen[0] == 0 || now - seen[0] >= mergeMillis) { folded = seen[1]; seen[0] = now; seen[1] = 0; }
            else seen[1]++;
        }
        if (folded >= 0) {
            if (folded > 0) alert += cfg.colorize(" &8(+" + folded + " marta)");
            for (Player staff : Bukkit.getOnlinePlayers()) {
                if (staff != p && (staff.hasPermission(ALERTS) || staff.hasPermission("sentinel.guard.staff") || staff.hasPermission("sentinel.guard.admin"))) staff.sendMessage(alert);
            }
        }
        if (addSus && plugin.getSusManager() != null) {
            plugin.getSusManager().addSus(p.getUniqueId(), p.getName(), "Taqiqlangan mod: " + mod, "SentinelGuard", n -> { });
        }
        if (kick && !reloading) {
            kicks.incrementAndGet();
            String msg = cfg.colorize(plugin.getConfig().getString("mods.kick-message",
                    "&cTaqiqlangan mod aniqlandi: &e{mod}\n&7Uni o'chirib, qaytadan kiring.").replace("{mod}", mod).replace("{rule}", ruleText));
            // not from inside the join or registration callback that found it
            uz.sentinel.common.Sched.entity(plugin, p, () -> { if (p.isOnline() && !p.hasPermission(BYPASS)) p.kickPlayer(msg); });
        }
    }

    /** The readable name for a rule ("servux:*" -> "Litematica"), or the rule itself when none is configured. */
    String displayName(String rule) {
        Map<String, String> n = names;
        String key = rule.toLowerCase(Locale.ROOT);
        String found = n.get(key);
        if (found == null && key.endsWith(":*")) found = n.get(key.substring(0, key.length() - 2));
        if (found == null) {
            int colon = key.indexOf(':');
            if (colon > 0 && !key.startsWith("brand:")) found = n.get(key.substring(0, colon));
        }
        return found == null ? rule : found;
    }

    /** For /sg mods <player>: what the client declared, with the rule each entry breaks. */
    public List<String> describe(Player p) {
        ModPolicy pol = policy;
        List<String> out = new java.util.ArrayList<>();
        String brand = brand(p);
        out.add("brand: " + (brand == null ? "?" : brand) + pol.brand(brand).map(r -> "  [TAQIQLANGAN]").orElse(""));
        p.getListeningPluginChannels().stream().sorted().limit(40)
                .forEach(ch -> out.add(ch + pol.channel(ch).map(r -> "  [TAQIQLANGAN: " + r + "]").orElse("")));
        return out;
    }

    public String status() {
        return !enabled ? "o'chiq" : "yoqilgan, amal=" + (kick ? "kick" : "alert") + ", aniqlangan=" + detections + ", kick=" + kicks;
    }
}
