package uz.sentinel.guard.paper.commands;

import uz.sentinel.guard.paper.GuardPlugin;
import uz.sentinel.guard.paper.config.ConfigManager;
import uz.sentinel.guard.paper.network.NetworkService;
import uz.sentinel.guard.paper.punishment.PunishmentManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class GuardCommand implements CommandExecutor, TabCompleter {
    private final GuardPlugin plugin;

    public GuardCommand(GuardPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        ConfigManager config = plugin.getConfigManager();

        if (args.length > 0) {
            String sub = args[0].toLowerCase();

            if (sub.equals("reload")) {
                if (!sender.hasPermission("guard.admin") && !sender.isOp()) {
                    sender.sendMessage(config.getMessage("no-permission"));
                    return true;
                }
                long start = System.currentTimeMillis();
                plugin.reloadPlugin();
                new CommandOverrideManager(plugin).overrideCommands();
                long took = System.currentTimeMillis() - start;

                sender.sendMessage(config.colorize("&8============================================="));
                sender.sendMessage(config.colorize("&a&l✔ SentinelGuard &fplagini muvaffaqiyatli qayta yuklandi! &7(" + took + "ms)"));
                sender.sendMessage(config.colorize("&7▎ &fKonfiguratsiya: &aYuklandi"));
                sender.sendMessage(config.colorize("&7▎ &fJazolar bazasi: &a" + plugin.getPunishmentManager().getGlobalTotalBans() + " banlar, " + plugin.getPunishmentManager().getGlobalTotalMutes() + " mutelar"));
                sender.sendMessage(config.colorize("&7▎ &fShubhali monitoring: &a" + plugin.getSusManager().getTotalSusCount() + " o'yinchi"));
                sender.sendMessage(config.colorize("&7▎ &fBuyruqlar ustunligi: &aFaollashtirildi"));
                sender.sendMessage(config.colorize("&8============================================="));
                return true;
            }

            if (sub.equals("mods")) {
                if (!sender.hasPermission("guard.staff") && !sender.hasPermission("guard.admin") && !sender.isOp()) {
                    sender.sendMessage(config.getMessage("no-permission"));
                    return true;
                }
                if (args.length != 2) {
                    sender.sendMessage(config.colorize("&cFoydalanish: &f/sg mods <o'yinchi>"));
                    return true;
                }
                org.bukkit.entity.Player target = org.bukkit.Bukkit.getPlayerExact(args[1]);
                if (target == null || plugin.getModGuard() == null) {
                    sender.sendMessage(config.getMessage("player-not-found"));
                    return true;
                }
                sender.sendMessage(config.colorize("&8============================================="));
                sender.sendMessage(config.colorize("&e" + target.getName() + " &7e'lon qilgan klient va kanallar &8(to'liq mod ro'yxati emas)"));
                for (String line : plugin.getModGuard().describe(target)) sender.sendMessage(config.colorize("&7▎ &f") + line);
                sender.sendMessage(config.colorize("&8============================================="));
                return true;
            }

            if (sub.equals("status")) {
                if (!sender.hasPermission("guard.admin") && !sender.isOp()) {
                    sender.sendMessage(config.getMessage("no-permission"));
                    return true;
                }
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
                return true;
            }

            if (sub.equals("import-legacy")) {
                if (!sender.hasPermission("guard.admin") && !sender.isOp()) {
                    sender.sendMessage(config.getMessage("no-permission"));
                    return true;
                }
                plugin.importLegacy(sender);
                return true;
            }

            if (sub.equals("version") || sub.equals("ver") || sub.equals("info")) {
                sender.sendMessage(config.colorize("&8============================================="));
                sender.sendMessage(config.colorize("&c&lSentinelGuard Moderation & Punishments"));
                sender.sendMessage(config.colorize("&7▎ &fVersiya: &a" + plugin.getDescription().getVersion()));
                sender.sendMessage(config.colorize("&7▎ &fMuallif: &e" + String.join(", ", plugin.getDescription().getAuthors())));
                sender.sendMessage(config.colorize("&7▎ &fServer: &b" + Bukkit.getName() + " " + Bukkit.getMinecraftVersion()));
                sender.sendMessage(config.colorize("&7▎ &fFaol Banlar: &c" + plugin.getPunishmentManager().getGlobalActiveBans() + " ta"));
                sender.sendMessage(config.colorize("&7▎ &fFaol Mutelar: &e" + plugin.getPunishmentManager().getGlobalActiveMutes() + " ta"));
                sender.sendMessage(config.colorize("&7▎ &fMuzlatilganlar: &3" + plugin.getFreezeManager().getFrozenPlayers().size() + " ta"));
                sender.sendMessage(config.colorize("&8============================================="));
                return true;
            }

            if (sub.equals("iplimit")) {
                ipLimit(sender, args);
                return true;
            }

            if (sub.equals("stats")) {
                if (!sender.hasPermission("guard.admin") && !sender.isOp()) {
                    sender.sendMessage(config.getMessage("no-permission"));
                    return true;
                }
                PunishmentManager pm = plugin.getPunishmentManager();
                sender.sendMessage(config.colorize("&8============================================="));
                sender.sendMessage(config.colorize("&6&lSentinelGuard Server Moderatsiya Statistikasi"));
                sender.sendMessage(config.colorize("&7▎ &cFaol Banlar: &e" + pm.getGlobalActiveBans() + " &7(Jami berilgan: &c" + pm.getGlobalTotalBans() + "&7)"));
                sender.sendMessage(config.colorize("&7▎ &eFaol Mutelar: &e" + pm.getGlobalActiveMutes() + " &7(Jami berilgan: &e" + pm.getGlobalTotalMutes() + "&7)"));
                sender.sendMessage(config.colorize("&7▎ &dBerilgan Ogohlantirishlar (Warn): &e" + pm.getGlobalTotalWarns() + " ta"));
                sender.sendMessage(config.colorize("&7▎ &6Serverdan Chiqarishlar (Kick): &e" + pm.getGlobalTotalKicks() + " ta"));
                sender.sendMessage(config.colorize("&7▎ &3Shubhali O'yinchilar: &e" + plugin.getSusManager().getTotalSusCount() + " ta &7(Flaglar: &c" + plugin.getSusManager().getTotalFlagsCount() + "x&7)"));
                sender.sendMessage(config.colorize("&8============================================="));
                return true;
            }
        }

        // Help menu
        sender.sendMessage(config.colorize("&8============================================="));
        sender.sendMessage(config.colorize("&c&lSentinelGuard Moderation & Ban Plugin &7v" + plugin.getDescription().getVersion()));
        sender.sendMessage(config.colorize("&7▎ &e/ban <nik> [vaqt] [sabab] &8- &fBan berish (Doimiy/Vaqtincha)"));
        sender.sendMessage(config.colorize("&7▎ &e/unban <nik> [sabab] &8- &fBanni bekor qilish"));
        sender.sendMessage(config.colorize("&7▎ &e/ipban <nik|IP> [vaqt] [sabab] &8- &fIP ban berish"));
        sender.sendMessage(config.colorize("&7▎ &e/unbanip <IP> [sabab] &8- &fIP banni bekor qilish"));
        sender.sendMessage(config.colorize("&7▎ &e/mute <nik> [vaqt] [sabab] &8- &fChatni yopish (Doimiy/Vaqtincha)"));
        sender.sendMessage(config.colorize("&7▎ &e/unmute <nik> [sabab] &8- &fChatni ochish"));
        sender.sendMessage(config.colorize("&7▎ &e/kick <nik> [sabab] &8- &fServerdan chiqarish"));
        sender.sendMessage(config.colorize("&7▎ &e/warn <nik> [sabab] &8- &fOgohlantirish berish"));
        sender.sendMessage(config.colorize("&7▎ &e/unwarn <nik> <id|all> &8- &fOgohlantirishni o'chirish"));
        sender.sendMessage(config.colorize("&7▎ &e/history <nik> &8- &fJazo va shubha tarixi GUI"));
        sender.sendMessage(config.colorize("&7▎ &e/alts <nik|IP> &8- &fMulti-akkauntlarni tekshirish"));
        sender.sendMessage(config.colorize("&7▎ &e/freeze <nik> &8- &fO'yinchini muzlatish"));
        sender.sendMessage(config.colorize("&7▎ &e/unfreeze <nik> &8- &fMuzdan chiqarish"));
        sender.sendMessage(config.colorize("&7▎ &e/sus &8- &fShubhali monitoring GUI"));
        sender.sendMessage(config.colorize("&7▎ &e/sc <xabar> &8- &fStaff chat"));
        sender.sendMessage(config.colorize("&7▎ &e/sg reload &8- &fPlaginni qayta yuklash"));
        sender.sendMessage(config.colorize("&7▎ &e/sg stats &8- &fServer statistikasi"));
        sender.sendMessage(config.colorize("&7▎ &e/sg status &8- &fBaza / tarmoq holati"));
        sender.sendMessage(config.colorize("&7▎ &e/sg mods <nik> &8- &fKlient brendi va mod kanallari"));
        sender.sendMessage(config.colorize("&7▎ &e/sg iplimit <nik|IP> &8- &fIP dagi akkaunt joylari"));
        sender.sendMessage(config.colorize("&7▎ &e/sg iplimit release <nik> &8- &fAkkauntni IP joyidan bo'shatish"));
        sender.sendMessage(config.colorize("&7▎ &e/sg import-legacy &8- &fpunishments.yml ni bazaga ko'chirish"));
        sender.sendMessage(config.colorize("&7▎ &e/sg version &8- &fPlagin versiyasi"));
        sender.sendMessage(config.colorize("&8============================================="));
        return true;
    }

    /** /sg iplimit <player|ip> shows the slots on the address; /sg iplimit release <player> frees a player's slot. */
    private void ipLimit(CommandSender sender, String[] args) {
        ConfigManager config = plugin.getConfigManager();
        boolean release = args.length == 3 && args[1].equalsIgnoreCase("release");
        String permission = release ? "guard.admin" : "guard.alts";
        if (!sender.hasPermission(permission) && !sender.isOp()) {
            sender.sendMessage(config.getMessage("no-permission"));
            return;
        }
        if (args.length != 2 && !release) {
            sender.sendMessage(config.colorize("&cFoydalanish: &f/sg iplimit <nik|IP> &7yoki &f/sg iplimit release <nik>"));
            return;
        }
        String target = args[args.length - 1];
        var limits = plugin.getIpLimitManager();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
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
            Bukkit.getScheduler().runTask(plugin, () -> lines.forEach(sender::sendMessage));
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("reload", "version", "stats", "status", "mods", "iplimit", "import-legacy", "help", "info").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("iplimit")) {
            List<String> out = new java.util.ArrayList<>(List.of("release"));
            org.bukkit.Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
            return out.stream().filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("mods")) {
            return org.bukkit.Bukkit.getOnlinePlayers().stream().map(org.bukkit.entity.Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        }
        return Collections.emptyList();
    }
}
