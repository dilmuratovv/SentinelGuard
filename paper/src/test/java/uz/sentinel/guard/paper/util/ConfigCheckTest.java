package uz.sentinel.guard.paper.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConfigCheckTest {
    private static YamlConfiguration yaml(String text) {
        YamlConfiguration y = new YamlConfiguration();
        try { y.loadFromString(text); } catch (Exception e) { throw new AssertionError(e); }
        return y;
    }

    @Test
    void reportsMissingSectionsAndKeys() {
        YamlConfiguration defaults = yaml("prefix: a\nmods:\n  enabled: true\n  action: kick\nfreeze:\n  title: x\n");
        YamlConfiguration live = yaml("prefix: b\nmods:\n  enabled: false\n");
        assertEquals(List.of("freeze", "mods.action"), ConfigCheck.missing(defaults, live));
    }

    @Test
    void completeConfigReportsNothing() {
        YamlConfiguration same = yaml("a: 1\nb:\n  c: 2\n");
        assertEquals(List.of(), ConfigCheck.missing(same, yaml("a: 5\nb:\n  c: 9\n  extra: 1\n")));
    }
}
