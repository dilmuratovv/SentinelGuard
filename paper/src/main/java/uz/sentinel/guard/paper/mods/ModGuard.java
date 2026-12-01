package uz.sentinel.guard.paper.mods;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.scheduler.BukkitTask;
import uz.sentinel.guard.paper.GuardPlugin;

/**
 * Banned mods: checks the plugin channels a client declares (on join, a moment later, and whenever it registers more)
 * and its client brand. A match kicks the player (action kick) or only tells staff (action alert). Clients that hide
 * their channels are not seen: this stops mods that announce themselves, it is not a full mod inventory.
 */
public final class ModGuard implements Listener {
    public static final String BYPASS = "guard.mods.bypass";
    public static final String ALERTS = "guard.mods.alerts";

    private final GuardPlugin plugin;
    private volatile ModPolicy policy = new ModPolicy(List.of(), List.of(), List.of(), s -> { });
    private volatile boolean enabled, kick, addSus;
    private volatile int delayTicks;
    private final Map<UUID, BukkitTask> rechecks = new HashMap<>();
    /** Players already handled this session (one alert / kick per player, not one per channel). */
    private final Set<UUID> handled = new HashSet<>();
    private long detections, kicks;

    public ModGuard(GuardPlugin plugin) { this.plugin = plugin; }

    public void reload() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("mods");
        if (c == null) { enabled = false; return; }
        enabled = c.getBoolean("enabled", true);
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
        handled.clear();
        if (enabled) for (Player p : Bukkit.getOnlinePlayers()) inspectAll(p);
    }

    public void close() {
        rechecks.values().forEach(BukkitTask::cancel);
        rechecks.clear();
        handled.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        handled.remove(p.getUniqueId());
        inspectAll(p);
        BukkitTask old = rechecks.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(plugin, () -> {
            rechecks.remove(p.getUniqueId());
            if (p.isOnline()) inspectAll(p);
        }, delayTicks));
        if (old != null) old.cancel();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent e) {
        BukkitTask t = rechecks.remove(e.getPlayer().getUniqueId());
        if (t != null) t.cancel();
        handled.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void register(PlayerRegisterChannelEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        String channel = e.getChannel();
        // may arrive off the main thread; judge on it, after the registration has finished
        Bukkit.getScheduler().runTask(plugin, () -> {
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
        detections++;
        String mod = rule.get();
        String clean = what.replaceAll("[^A-Za-z0-9:/._ -]", "?");
        plugin.getLogger().info("Banned mod: " + p.getName() + " " + clean + " (rule " + mod + ", action " + (kick ? "kick" : "alert") + ")");
        var cfg = plugin.getConfigManager();
        String alert = cfg.colorize(plugin.getConfig().getString("mods.alert-format",
                        "&8[&cMOD&8] &e{player} &7taqiqlangan mod: &c{mod} &8({action})")
                .replace("{player}", p.getName()).replace("{mod}", mod).replace("{channel}", clean)
                .replace("{action}", kick ? "kick" : "alert"));
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff != p && (staff.hasPermission(ALERTS) || staff.hasPermission("guard.staff") || staff.hasPermission("guard.admin"))) staff.sendMessage(alert);
        }
        if (addSus && plugin.getSusManager() != null) {
            plugin.getSusManager().addSus(p.getUniqueId(), p.getName(), "Taqiqlangan mod: " + mod, "SentinelGuard", n -> { });
        }
        if (kick) {
            kicks++;
            String msg = cfg.colorize(plugin.getConfig().getString("mods.kick-message",
                    "&cTaqiqlangan mod aniqlandi: &e{mod}\n&7Uni o'chirib, qaytadan kiring.").replace("{mod}", mod));
            // not from inside the join or registration callback that found it
            Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline() && !p.hasPermission(BYPASS)) p.kickPlayer(msg); });
        }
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
