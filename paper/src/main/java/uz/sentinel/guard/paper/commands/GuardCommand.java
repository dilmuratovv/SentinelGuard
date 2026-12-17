package uz.sentinel.guard.paper.commands;

import uz.sentinel.common.Msg;
import uz.sentinel.common.SentinelCommand;
import uz.sentinel.guard.paper.GuardPlugin;
import uz.sentinel.guard.paper.config.ConfigManager;
import uz.sentinel.guard.paper.network.NetworkService;
import uz.sentinel.guard.paper.punishment.PunishmentManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@code /sg}: help, version, reload (shared by every Sentinel plugin) plus status, stats, mods, iplimit, import-legacy. */
public final class GuardCommand {
    private final GuardPlugin plugin;

    private GuardCommand(GuardPlugin plugin) {
        this.plugin = plugin;
    }

    public static SentinelCommand create(GuardPlugin plugin, Msg msg) {
        GuardCommand c = new GuardCommand(plugin);
        return new SentinelCommand(plugin, "guard", msg, c::reload, c::stats)
                .sub("status", "status", "status", "baza / tarmoq va integratsiyalar holati", (s, l, a) -> c.status(s))
                .sub("stats", "stats", "stats", "moderatsiya statistikasi", (s, l, a) -> c.statsCommand(s))
                .sub("mods", "mods", "mods <o'yinchi>", "klient brendi va mod kanallari", (s, l, a) -> c.mods(s, a),
                        SentinelCommand.firstPlayer())
                .sub("iplimit", "iplimit", "iplimit <o'yinchi|IP> | release <o'yinchi>", "IP dagi akkaunt joylari", (s, l, a) -> c.ipLimit(s, a),
                        (s, a) -> {
                            if (a.length != 1) return List.of();
                            List<String> out = new java.util.ArrayList<>(List.of("release"));
                            out.addAll(SentinelCommand.players(s, a[0]));
                            return out.stream().filter(n -> n.startsWith(a[0].toLowerCase())).toList();
                        })
                .sub("import-legacy", "import-legacy", "import-legacy", "punishments.yml ni bazaga ko'chirish", (s, l, a) -> plugin.importLegacy(s))
                .alias("info", "version").alias("ver", "version");
    }

    private void reload() {
        plugin.reloadPlugin();
        new CommandOverrideManager(plugin).overrideCommands();
    }

    private Map<String, Object> stats() {
        Map<String, Object> out = new LinkedHashMap<>();
        PunishmentManager pm = plugin.getPunishmentManager();
        out.put("Faol banlar", pm.getGlobalActiveBans() + " ta");
        out.put("Faol mutelar", pm.getGlobalActiveMutes() + " ta");
        out.put("Muzlatilganlar", plugin.getFreezeManager().getFrozenPlayers().size() + " ta");
        return out;
    }

    private void mods(CommandSender sender, String[] args) {
        ConfigManager config = plugin.getConfigManager();
        if (args.length != 1) {
            sender.sendMessage(config.colorize("&cFoydalanish: &f/sg mods <o'yinchi>"));
            return;
        }
        org.bukkit.entity.Player target = org.bukkit.Bukkit.getPlayerExact(args[0]);
        if (target == null || plugin.getModGuard() == null) {
            sender.sendMessage(config.getMessage("player-not-found"));
            return;
        }
        sender.sendMessage(config.colorize("&8============================================="));
        sender.sendMessage(config.colorize("&e" + target.getName() + " &7e'lon qilgan klient va kanallar &8(to'liq mod ro'yxati emas)"));
        for (String line : plugin.getModGuard().describe(target)) sender.sendMessage(config.colorize("&7▎ &f") + line);
        sender.sendMessage(config.colorize("&8============================================="));
    }

    private void status(CommandSender sender) {
        ConfigManager config = plugin.getConfigManager();
        NetworkService network = plugin.getNetwork();
        sender.sendMessage(config.colorize("&8============================================="));
        if (network != null) {
            sender.sendMessage(config.colorize("&7▎ &fRejim: &aTarmoq (MariaDB) &7| Server: &b" + network.serverId()));
            sender.sendMessage(config.colorize("&7▎ &fOutbox ketma-ketligi: &e" + network.lastSequence()));
            sender.sendMessage(config.colorize("&7▎ &fRedis: " + (network.redisConnected() ? "&aulangan" : "&7o'chiq / ulanmagan (SQL polling ishlaydi)")));
        } else if (plugin.getPunishmentManager().isNetworkUnavailable()) {
            sender.sendMessage(config.colorize("&7▎ &fRejim: &cTarmoq — baza ulanmagan! &7Kirishlar rad etilmoqda, qayta urinilmoqda."));
        } else {
            sender.sendMessage(config.colorize("&7▎ &fRejim: &eLokal (punishments.yml)"));
        }
        sender.sendMessage(config.colorize("&7▎ &fSentinelAC: " + (plugin.isAcConnected() ? "&aulangan" : "&7ulanmagan")));
        sender.sendMessage(config.colorize("&7▎ &fSentinelAD: " + (plugin.isAdConnected() ? "&aulangan" : "&7ulanmagan")));
        sender.sendMessage(config.colorize("&7▎ &fSentinelAX-ray flaglari: " + (plugin.isXrayConnected() ? "&aulangan" : "&7ulanmagan")));
        sender.sendMessage(config.colorize("&7▎ &fTaqiqlangan modlar: &b" + (plugin.getModGuard() == null ? "-" : plugin.getModGuard().status())));
        for (String name : List.of("SentinelAX-ray", "SentinelAE")) {
            sender.sendMessage(config.colorize("&7▎ &f" + name + ": &b" + plugin.protectionStatus(name)));
        }
        sender.sendMessage(config.colorize("&8============================================="));
    }

    private void statsCommand(CommandSender sender) {
        ConfigManager config = plugin.getConfigManager();
        PunishmentManager pm = plugin.getPunishmentManager();
        sender.sendMessage(config.colorize("&8============================================="));
        sender.sendMessage(config.colorize("&6&lSentinelGuard Server Moderatsiya Statistikasi"));
        sender.sendMessage(config.colorize("&7▎ &cFaol Banlar: &e" + pm.getGlobalActiveBans() + " &7(Jami berilgan: &c" + pm.getGlobalTotalBans() + "&7)"));
        sender.sendMessage(config.colorize("&7▎ &eFaol Mutelar: &e" + pm.getGlobalActiveMutes() + " &7(Jami berilgan: &e" + pm.getGlobalTotalMutes() + "&7)"));
        sender.sendMessage(config.colorize("&7▎ &dBerilgan Ogohlantirishlar (Warn): &e" + pm.getGlobalTotalWarns() + " ta"));
        sender.sendMessage(config.colorize("&7▎ &6Serverdan Chiqarishlar (Kick): &e" + pm.getGlobalTotalKicks() + " ta"));
        sender.sendMessage(config.colorize("&7▎ &3Shubhali O'yinchilar: &e" + plugin.getSusManager().getTotalSusCount() + " ta &7(Flaglar: &c" + plugin.getSusManager().getTotalFlagsCount() + "x&7)"));
        sender.sendMessage(config.colorize("&8============================================="));
    }

    /** /sg iplimit <player|ip> shows the slots on the address; /sg iplimit release <player> frees a player's slot. */
    private void ipLimit(CommandSender sender, String[] args) {
        ConfigManager config = plugin.getConfigManager();
        boolean release = args.length == 2 && args[0].equalsIgnoreCase("release");
        if (release && !sender.hasPermission("sentinel.guard.iplimit.release")) {
            sender.sendMessage(config.getMessage("no-permission"));
            return;
        }
        if (args.length != 1 && !release) {
            sender.sendMessage(config.colorize("&cFoydalanish: &f/sg iplimit <nik|IP> &7yoki &f/sg iplimit release <nik>"));
            return;
        }
        String target = args[args.length - 1];
        var limits = plugin.getIpLimitManager();
        uz.sentinel.common.Sched.async(plugin, () -> {
            List<String> lines = new java.util.ArrayList<>();
            try {
                java.util.UUID uuid = uz.sentinel.guard.network.IpAddresses.isIp(target) ? null : plugin.getAltManager().getUuidByName(target);
                if (release) {
                    if (uuid == null) lines.add(config.getMessage("player-not-found"));
                    else lines.add(config.colorize(limits.release(uuid) ? "&a" + target + " IP joyidan bo'shatildi. &7Keyingi kirishda yana joy oladi."
                            : "&7" + target + " hech qaysi IP joyini egallamagan."));
                } else {
                    String ip = target;
                    if (uuid != null) {
                        var own = limits.slotOf(uuid);
                        ip = own.map(uz.sentinel.guard.network.IpLimit.Slot::network).orElse(plugin.getAltManager().getLatestIp(uuid));
                    }
                    if (ip == null || !uz.sentinel.guard.network.IpAddresses.isIp(ip.replace("/64", ""))) {
                        lines.add(config.getMessage("player-not-found"));
                    } else {
                        var settings = limits.settings();
                        String network = uz.sentinel.guard.network.IpAddresses.network(ip);
                        long now = System.currentTimeMillis();
                        var slots = limits.slotsOn(network);
                        var counting = uz.sentinel.guard.network.IpLimit.holders(network, slots, settings, now);
                        int limit = settings.limitFor(network);
                        lines.add(config.colorize("&8============================================="));
                        lines.add(config.colorize("&e" + network + " &7— " + counting.size() + "/" + (limit > 0 ? limit : "∞") + " akkaunt"
                                + (settings.enabled() ? "" : " &8(ip-limit o'chiq)")));
                        for (var s : slots) {
                            boolean counts = counting.contains(s);
                            long days = (now - s.lastSeenMs()) / 86_400_000L;
                            lines.add(config.colorize("&7▎ " + (counts ? "&f" : "&8") + (s.name() == null ? s.player().toString() : s.name())
                                    + " &7oxirgi kirish: " + (days == 0 ? "bugun" : days + " kun oldin") + (counts ? "" : " &8(hisoblanmaydi)")));
                        }
                        if (slots.isEmpty()) lines.add(config.colorize("&7▎ Bu IP da hech kim joy egallamagan."));
                        lines.add(config.colorize("&8============================================="));
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "/sg iplimit failed", e);
                lines.add(config.colorize("&cMa'lumotni o'qib bo'lmadi, logni ko'ring."));
            }
            uz.sentinel.common.Sched.global(plugin, () -> lines.forEach(sender::sendMessage));
        });
    }
}
