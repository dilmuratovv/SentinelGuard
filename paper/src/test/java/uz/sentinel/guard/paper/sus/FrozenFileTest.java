package uz.sentinel.guard.paper.sus;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Standalone mode: who is frozen is kept in frozen.yml over a restart. */
class FrozenFileTest {
    private static final Logger LOG = Logger.getLogger("test");
    @TempDir Path dir;

    @Test
    void frozenPlayersAreReadBack() throws Exception {
        File file = dir.resolve("frozen.yml").toFile();
        assertEquals(Set.of(), FreezeManager.read(file, LOG));
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        FreezeManager.write(file, List.of(a, b));
        assertEquals(Set.of(a, b), FreezeManager.read(file, LOG));
        FreezeManager.write(file, List.of());
        assertEquals(Set.of(), FreezeManager.read(file, LOG));
        assertFalse(dir.toFile().list((d, n) -> n.contains("broken")).length > 0, "an empty list is not a damaged file");
    }
}
