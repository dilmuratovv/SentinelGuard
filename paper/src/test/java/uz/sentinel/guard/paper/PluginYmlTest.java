package uz.sentinel.guard.paper;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 3.0.0 layout: Folia flag, /sg, sentinel.guard.* permissions with the old names as parents, config header. */
class PluginYmlTest {
    private static YamlConfiguration load(String file, char separator) {
        YamlConfiguration y = new YamlConfiguration();
        y.options().pathSeparator(separator);
        try (var in = new InputStreamReader(Objects.requireNonNull(PluginYmlTest.class.getResourceAsStream("/" + file)), StandardCharsets.UTF_8)) {
            y.load(in);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return y;
    }

    @Test
    void foliaCommandAndPermissions() {
        YamlConfiguration y = load("plugin.yml", '/');
        assertTrue(y.getBoolean("folia-supported"));
        assertTrue(y.isConfigurationSection("commands/sg"));
        for (String a : new String[] {"help", "version", "reload", "status", "stats", "mods", "iplimit", "iplimit.release", "staff", "ban", "unban", "ipban", "mute", "freeze", "sus"}) {
            assertTrue(y.isConfigurationSection("permissions/sentinel.guard." + a), a);
            assertTrue(y.getBoolean("permissions/sentinel.guard.admin/children/sentinel.guard." + a)
                    || "false".equals(String.valueOf(y.get("permissions/sentinel.guard." + a + "/default"))), a);
        }
        assertTrue(y.getBoolean("permissions/guard.admin/children/sentinel.guard.admin"), "guard.admin");
        assertTrue(y.getBoolean("permissions/guard.ban/children/sentinel.guard.ban"), "guard.ban");
        assertTrue(y.getBoolean("permissions/guard.mute/children/sentinel.guard.mute"), "guard.mute");
        assertTrue(y.getBoolean("permissions/sus.admin/children/sentinel.guard.sus"), "sus.admin");
        assertTrue(y.getBoolean("permissions/sus.admin/children/sentinel.guard.freeze"), "sus.admin");
        assertEquals("false", String.valueOf(y.get("permissions/sentinel.guard.bypass/default")));
        assertEquals("false", String.valueOf(y.get("permissions/sentinel.guard.iplimit.bypass/default")));
        assertEquals("false", String.valueOf(y.get("permissions/sentinel.guard.mods.bypass/default")));
    }

    @Test
    void configHeader() {
        YamlConfiguration c = load("config.yml", '.');
        assertEquals(3, c.getInt("config-version"));
        assertTrue(c.contains("debug"));
        assertTrue(c.getString("messages.prefix").contains("SentinelGuard"));
        assertTrue(c.contains("messages.no-permission"));
    }
}
