package uz.sentinel.guard.paper.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class DataFilesTest {
    private static final Logger LOG = Logger.getLogger("test");
    private static final String BAD = "players:\n  a: [unclosed\n";
    @TempDir Path dir;

    private List<Path> broken() throws Exception {
        try (var files = Files.list(dir)) { return files.filter(f -> f.getFileName().toString().contains(".broken-")).toList(); }
    }

    @Test
    void goodFileIsLoadedAndCopied() throws Exception {
        Path file = dir.resolve("d.yml");
        Files.writeString(file, "players:\n  a: 1\n");
        assertEquals(1, DataFiles.load(file.toFile(), "players", LOG).getInt("a"));
        assertEquals(Files.readString(file), Files.readString(dir.resolve("d.yml.bak")));
        assertTrue(broken().isEmpty());
    }

    @Test
    void handEditThatBreaksTheFileFallsBackToTheLastSave() throws Exception {
        File file = dir.resolve("d.yml").toFile();
        DataFiles.save(file, "players:\n  a: 2\n");
        Files.writeString(file.toPath(), BAD);
        assertEquals(2, DataFiles.load(file, "players", LOG).getInt("a"));
        assertEquals("players:\n  a: 2\n", Files.readString(file.toPath()));
        assertEquals(BAD, Files.readString(broken().get(0)));
    }

    @Test
    void damagedFileWithoutAGoodCopyIsKept() throws Exception {
        File file = dir.resolve("d.yml").toFile();
        Files.writeString(file.toPath(), BAD);
        assertNull(DataFiles.load(file, "players", LOG));
        DataFiles.save(file, "players: {}\n");
        assertEquals(BAD, Files.readString(broken().get(0)));
    }

    @Test
    void emptyDataIsNotDamage() throws Exception {
        File file = dir.resolve("d.yml").toFile();
        Files.writeString(file.toPath(), "");
        assertNull(DataFiles.load(file, "players", LOG));
        DataFiles.save(file, "players: {}\n");
        assertTrue(DataFiles.load(file, "players", LOG).getKeys(false).isEmpty());
        assertTrue(broken().isEmpty());
    }
}
