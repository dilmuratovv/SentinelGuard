package uz.sentinel.guard.paper.commands;

import uz.sentinel.guard.paper.GuardPlugin;
import uz.sentinel.guard.paper.util.DataFiles;
import uz.sentinel.guard.paper.config.ConfigManager;
import uz.sentinel.guard.paper.punishment.PunishmentRecord;
import uz.sentinel.guard.paper.punishment.PunishmentType;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

public class KickCommand implements CommandExecutor, TabCompleter {
    private final GuardPlugin plugin;

    public KickCommand(GuardPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        ConfigManager config = plugin.getConfigManager();
        if (!sender.hasPermission("sentinel.guard.kick") && !sender.hasPermission("sentinel.guard.admin") && !sender.isOp()) {
            sender.sendMessage(config.getMessage("no-permission"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(config.getPrefix() + config.colorize("&cSintaksis: &f/" + label + " <o'yinchi> [sabab] [-s]"));
            return true;
        }

        String targetName = args[0];
        boolean silent = false;
        List<String> reasonTokens = new ArrayList<>();

        for (int i = 1; i < args.length; i++) {
            if (args[i].equalsIgnoreCase("-s") || args[i].equalsIgnoreCase("--silent")) {
                silent = true;
            } else {
                reasonTokens.add(args[i]);
            }
        }

        String reason = reasonTokens.isEmpty() ? "Moderator tomonidan chiqarildingiz" : String.join(" ", reasonTokens).trim();
        // Exact name only: getPlayer(String) also matches a name prefix ("Al" -> "Alex") and would kick someone else.
        Player targetPlayer = Bukkit.getPlayerExact(targetName);

        if (targetPlayer == null || !targetPlayer.isOnline()) {
            // Network mode: the player may be on another server; the KICK row is carried out where they are.
            UUID remote = plugin.getNetwork() != null ? plugin.getAltManager().getUuidByName(targetName) : null;
            if (remote == null) {
                sender.sendMessage(config.getMessage("player-not-found"));
                return true;
            }
            if (sender instanceof Player && ((Player) sender).getUniqueId().equals(remote)) {
                sender.sendMessage(config.getPrefix() + config.colorize("&cSiz o'zingizni kick qila olmaysiz!"));
                return true;
            }
            boolean quiet = silent;
            plugin.getStaffRegistry().whenKnown(remote, () -> {
                if (plugin.isImmune(sender, remote)) {
                    sender.sendMessage(config.getMessage("cannot-target-staff"));
                    return;
                }
                plugin.getPunishmentManager().createPunishment(
                        PunishmentType.KICK, remote, targetName, plugin.getAltManager().getLatestIp(remote), sender, reason, 0, quiet,
                        record -> {
                            plugin.getPunishmentFormatter().broadcastPunishment(record);
                            sender.sendMessage(config.getPrefix() + config.colorize("&aKick signali yuborildi (o'yinchi boshqa serverda bo'lishi mumkin)."));
                        });
            });
            return true;
        }

        if (plugin.isImmune(sender, targetPlayer.getUniqueId())) {
            sender.sendMessage(config.getMessage("cannot-target-staff"));
            return true;
        }

        if (sender instanceof Player && ((Player) sender).getUniqueId().equals(targetPlayer.getUniqueId())) {
            sender.sendMessage(config.getPrefix() + config.colorize("&cSiz o'zingizni kick qila olmaysiz!"));
            return true;
        }

        // A kick is immediate; the history row is written alongside it.
        String ip = DataFiles.ip(targetPlayer);
        plugin.getPunishmentManager().createPunishment(
                PunishmentType.KICK, targetPlayer.getUniqueId(), targetPlayer.getName(), ip, sender, reason, 0, silent,
                record -> plugin.getPunishmentFormatter().broadcastPunishment(record));
        plugin.getFreezeManager().markStaffKick(targetPlayer.getUniqueId());
        uz.sentinel.guard.paper.util.Threads.kick(targetPlayer, config.colorize("&c" + reason));

        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("sentinel.guard.kick") && !sender.hasPermission("sentinel.guard.admin") && !sender.isOp()) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        } else if (args.length == 2) {
            return List.of("AFK", "Qoidabuzarlik", "Noxush xulq", "-s");
        }
        return Collections.emptyList();
    }
}
