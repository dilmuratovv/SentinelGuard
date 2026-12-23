package uz.sentinel.guard.paper.util;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import uz.sentinel.guard.network.IpAddresses;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.net.InetSocketAddress;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Logger;

public final class DataFiles {
    /** Damaged files that could not be copied aside; they are not overwritten. Guarded by the class lock. */
    private static final Set<File> LOCKED = new HashSet<>();

    private DataFiles() {}

    /**
     * Reads the {@code root} section of a data file. A good file is also kept as "name.bak". A damaged one (not valid
     * YAML, or without its root section) is copied to "name.broken-time" and replaced by that last good copy, so a typo
     * or a truncated file never silently empties the data. Returns null when there is nothing to load.
     */
    public static synchronized ConfigurationSection load(File file, String root, Logger logger) {
        File backup = backupOf(file);
        String problem;
        try {
            String text = read(file);
            if (text.isBlank() && !backup.exists()) return null;
            ConfigurationSection section = parse(text, root);
            LOCKED.remove(file);
            try {
                if (!backup.exists() || !read(backup).equals(text)) writeAtomically(backup, text);
            } catch (IOException e) {
                logger.warning("Could not write " + backup.getName() + ": " + e);
            }
            return section;
        } catch (IOException | InvalidConfigurationException e) {
            problem = e.getMessage();
        }
        logger.severe(file.getName() + " is damaged and cannot be read: " + problem);
        boolean copied = false;
        File broken = new File(file.getParentFile(), file.getName() + ".broken-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        try {
            Files.copy(file.toPath(), broken.toPath(), StandardCopyOption.REPLACE_EXISTING);
            LOCKED.remove(file);
            copied = true;
            logger.severe("The damaged file was kept as " + broken.getName() + ".");
        } catch (IOException e) {
            LOCKED.add(file);
            logger.severe("The damaged file could not be copied (" + e + "), so " + file.getName() + " will not be saved until it is repaired and reloaded.");
        }
        try {
            String text = read(backup);
            ConfigurationSection section = parse(text, root);
            if (copied) writeAtomically(file, text);
            logger.severe("Loaded the last good copy " + backup.getName() + " instead (" + section.getKeys(false).size() + " entries).");
            return section;
        } catch (IOException | InvalidConfigurationException e) {
            logger.severe("There is no good " + backup.getName() + " either: " + file.getName()
                    + " starts EMPTY. Stop the server, repair the damaged file and put it back.");
            return null;
        }
    }

    /** Saves a data file and its last good copy. Refuses while an uncopied damaged file would be lost. */
    public static synchronized void save(File file, String content) throws IOException {
        if (LOCKED.contains(file)) throw new IOException(file.getName() + " is damaged and could not be copied; not overwriting it");
        writeAtomically(file, content);
        writeAtomically(backupOf(file), content);
    }

    private static File backupOf(File file) {
        return new File(file.getParentFile(), file.getName() + ".bak");
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static ConfigurationSection parse(String text, String root) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigurationSection section = yaml.getConfigurationSection(root);
        if (section == null) throw new InvalidConfigurationException("the \"" + root + "\" section is missing");
        return section;
    }

    /** Writes via a temporary file so a crash mid-save never leaves a truncated data file. */
    public static void writeAtomically(File file, String content) throws IOException {
        Path target = file.toPath();
        Files.createDirectories(target.getParent());
        Path temp = target.resolveSibling(file.getName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Normalized IPv4/IPv6 address of an online player, or null when unknown. */
    public static String ip(Player player) {
        if (player == null) return null;
        InetSocketAddress address = player.getAddress();
        if (address == null || address.getAddress() == null) return null;
        return IpAddresses.normalize(address.getAddress().getHostAddress());
    }
}
