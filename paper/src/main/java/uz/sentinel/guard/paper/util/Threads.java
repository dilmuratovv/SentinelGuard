package uz.sentinel.guard.paper.util;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import uz.sentinel.common.Sched;
import uz.sentinel.guard.paper.GuardPlugin;

/**
 * Actions on a player that may live on another region thread (Folia): they run on the player's own thread, right away
 * when the caller already owns it (always on Paper's main thread).
 */
public final class Threads {
    private Threads() { }

    private static JavaPlugin plugin() { return JavaPlugin.getPlugin(GuardPlugin.class); }

    @SuppressWarnings("deprecation") // kickPlayer(String): the messages are legacy-coloured strings
    public static void kick(Player p, String message) {
        Sched.onEntity(plugin(), p, () -> { if (p.isOnline()) p.kickPlayer(message); });
    }

    public static void teleport(Player p, Location to) {
        Sched.onEntity(plugin(), p, () -> p.teleportAsync(to));
    }
}
