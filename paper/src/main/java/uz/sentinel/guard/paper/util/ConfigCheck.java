package uz.sentinel.guard.paper.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * A plugin update never adds new sections to an existing config.yml. On start this finds the sections that the jar's
 * default config has and the server's file lacks, logs them once and writes the default file as config.new.yml next to
 * it. config.yml itself is never changed.
 */
public final class ConfigCheck {
    private ConfigCheck() { }

    /** Top-level and second-level keys present in {@code defaults} but not in {@code live}. */
    public static List<String> missing(YamlConfiguration defaults, YamlConfiguration live) {
        Set<String> out = new TreeSet<>();
        for (String top : defaults.getKeys(false)) {
            if (!live.contains(top, true)) { out.add(top); continue; }
            var d = defaults.getConfigurationSection(top);
            var l = live.getConfigurationSection(top);
            // lists of free-form entries (maps keyed by player or rule names) are not compared below the first level
            if (d == null || l == null) continue;
            for (String sub : d.getKeys(false)) if (!l.contains(sub, true)) out.add(top + "." + sub);
        }
        return new ArrayList<>(out);
    }

    public static void run(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (!file.isFile()) return;
        try (InputStream in = plugin.getResource("config.yml")) {
            if (in == null) return;
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            List<String> missing = missing(defaults, YamlConfiguration.loadConfiguration(file));
            if (missing.isEmpty()) return;
            File fresh = new File(plugin.getDataFolder(), "config.new.yml");
            try (InputStream again = plugin.getResource("config.yml")) {
                Files.copy(again, fresh.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            plugin.getLogger().warning("config.yml has no " + String.join(", ", missing) + " (new in this version; defaults are used)."
                    + " The full default config is in config.new.yml, copy what you need into config.yml.");
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("Config check skipped: " + e.getMessage());
        }
    }
}
