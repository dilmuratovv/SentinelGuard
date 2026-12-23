package uz.sentinel.guard.paper.punishment;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.sentinel.guard.paper.GuardPlugin;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/** Local mode (punishments.yml): which bans a new ban replaces, and what a damaged file does. */
class LocalBansTest {
    private static final String IP = "203.0.113.7";
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    @TempDir Path dir;
    private PunishmentManager bans;

    @BeforeEach
    void start() throws Exception { bans = manager(); }

    /** A plugin object without a server: only its data folder and logger are used, and saves run at once. */
    private PunishmentManager manager() throws Exception {
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        GuardPlugin plugin = (GuardPlugin) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(GuardPlugin.class);
        set(plugin, "dataFolder", dir.toFile());
        Field logger = JavaPlugin.class.getDeclaredField("logger");
        logger.setAccessible(true);
        if (logger.getType().isInstance(Logger.getLogger("test"))) logger.set(plugin, Logger.getLogger("test"));
        return new PunishmentManager(plugin);
    }

    private static void set(GuardPlugin plugin, String field, Object value) throws Exception {
        Field f = JavaPlugin.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(plugin, value);
    }

    private void punish(PunishmentType type, UUID who, String ip) {
        bans.createPunishment(type, who, "x", ip, null, "test", -1, false, r -> {});
    }

    @Test
    void banKeepsTheIpBanOfSomebodyElseOnTheSameAddress() {
        punish(PunishmentType.IP_BAN, b, IP);
        punish(PunishmentType.BAN, a, IP);
        assertNotNull(bans.getActiveBan(a, null));
        assertNotNull(bans.getActiveBan(b, null));
        assertNotNull(bans.getActiveBan(null, IP));
    }

    @Test
    void banReplacesTheTargetsOwnBans() {
        punish(PunishmentType.IP_BAN, a, IP);
        punish(PunishmentType.BAN, a, IP);
        assertEquals(PunishmentType.BAN, bans.getActiveBan(a, null).getType());
        assertNull(bans.getActiveBan(null, IP));
    }

    @Test
    void ipBanReplacesTheIpBanOnThatAddressButNoAccountBan() {
        punish(PunishmentType.BAN, b, IP);
        punish(PunishmentType.IP_BAN, null, IP);
        punish(PunishmentType.IP_BAN, a, IP);
        assertEquals(PunishmentType.BAN, bans.getActiveBan(b, null).getType());
        assertEquals(1, bans.getAllRecords().stream().filter(r -> r.isActive() && r.getType() == PunishmentType.IP_BAN).count());
        assertEquals(a, bans.getActiveBan(null, IP).getTargetUuid());
    }

    @Test
    void damagedFileKeepsTheBans() throws Exception {
        punish(PunishmentType.BAN, b, null);
        Path file = dir.resolve("punishments.yml");
        for (String damaged : new String[]{Files.readString(file) + "\n  bad: [unclosed\n", "", "\0\0\0\0"}) {
            Files.writeString(file, damaged);
            bans = manager();
            assertNotNull(bans.getActiveBan(b, null));
            punish(PunishmentType.BAN, UUID.randomUUID(), null); // the next save must not lose B either
            assertTrue(Files.readString(file).contains(b.toString()));
        }
        try (var files = Files.list(dir)) {
            assertTrue(files.anyMatch(f -> f.getFileName().toString().startsWith("punishments.yml.broken-")));
        }
    }
}
