package uz.sentinel.guard.paper.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TargetsTest {
    @Test
    void aFloodgateNameIsRecognised() {
        assertTrue(Targets.bedrockName(".Lab_Player", null), "default prefix, Floodgate only on the proxy");
        assertTrue(Targets.bedrockName("*Lab_Player", "*"));
    }

    @Test
    void aJavaNameIsNeverTakenForBedrock() {
        assertFalse(Targets.bedrockName("Steve", null));
        assertFalse(Targets.bedrockName("Steve", "."));
        assertFalse(Targets.bedrockName("Steve", ""));
        assertFalse(Targets.bedrockName("BE_Steve", "BE_"), "a Java player may have this name too");
    }
}
