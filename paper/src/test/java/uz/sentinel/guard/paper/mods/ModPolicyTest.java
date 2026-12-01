package uz.sentinel.guard.paper.mods;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModPolicyTest {
    @Test
    void exactNamespacesAndChannelsNeverSubstrings() {
        var p = new ModPolicy(List.of("baritone:channel"), List.of("meteor-client", "wurst"), List.of(), s -> fail(s));
        assertEquals("baritone:channel", p.channel("baritone:channel").orElseThrow());
        assertEquals("meteor-client:*", p.channel("Meteor-Client:sync").orElseThrow());
        assertEquals("wurst:*", p.channel("wurst:anything/else").orElseThrow());
        assertTrue(p.channel("baritone:other").isEmpty());
        assertTrue(p.channel("innocent:wurst").isEmpty());
        assertTrue(p.channel("wurstplus:x").isEmpty());
        assertTrue(p.channel("xaerominimap:main").isEmpty());
        assertTrue(p.channel(null).isEmpty());
        assertTrue(p.channel("no-colon").isEmpty());
    }

    @Test
    void invalidEntriesAreSkippedAndReported() {
        List<String> bad = new ArrayList<>();
        var p = new ModPolicy(List.of("freecam", "ok:x"), List.of("*", "fine"), List.of(), bad::add);
        assertEquals(List.of("freecam", "*"), bad);
        assertTrue(p.channel("ok:x").isPresent());
        assertTrue(p.channel("fine:y").isPresent());
        assertTrue(p.channel("anything:else").isEmpty());
    }

    @Test
    void brandsWholeAndCaseInsensitive() {
        var p = new ModPolicy(List.of(), List.of(), List.of("Lunarclient", " badlion "), s -> { });
        assertEquals("brand:lunarclient", p.brand("LunarClient").orElseThrow());
        assertTrue(p.brand("badlion").isPresent());
        assertTrue(p.brand("fabric").isEmpty());
        assertTrue(p.brand("lunarclient-extra").isEmpty());
        assertTrue(p.brand(null).isEmpty());
    }

    @Test
    void emptyPolicy() {
        assertTrue(new ModPolicy(List.of(), List.of(), List.of(), s -> { }).isEmpty());
    }
}
