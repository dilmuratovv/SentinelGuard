package uz.sentinel.guard.paper.mods;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Which client channels and brands mean a banned mod. Channels a client declares are what its mods announce; they are
 * matched exactly (a whole channel or a whole namespace), never as substrings, so "innocent:baritone" does not match
 * "baritone". Invalid entries are skipped and reported, never turned into a rule that matches more than written.
 */
public final class ModPolicy {
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]{1,64}");
    private static final Pattern CHANNEL = Pattern.compile("[a-z0-9_.-]{1,64}:[a-z0-9/._-]{1,128}");
    private final Set<String> channels, namespaces, brands;

    public ModPolicy(Collection<String> channels, Collection<String> namespaces, Collection<String> brands, Consumer<String> invalid) {
        this.channels = clean(channels, CHANNEL, invalid);
        this.namespaces = clean(namespaces, NAMESPACE, invalid);
        this.brands = brands.stream().map(b -> b == null ? "" : b.trim().toLowerCase(Locale.ROOT))
                .filter(b -> !b.isEmpty() && b.length() <= 128).collect(Collectors.toUnmodifiableSet());
    }

    private static Set<String> clean(Collection<String> entries, Pattern pattern, Consumer<String> invalid) {
        List<String> ok = new ArrayList<>();
        for (String raw : entries) {
            String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            if (pattern.matcher(s).matches()) ok.add(s); else invalid.accept(raw);
        }
        return Set.copyOf(ok);
    }

    /** The rule a declared channel breaks ("baritone:*" or the exact channel), if any. */
    public Optional<String> channel(String channel) {
        if (channel == null || channel.length() > 193) return Optional.empty();
        String c = channel.toLowerCase(Locale.ROOT);
        if (!CHANNEL.matcher(c).matches()) return Optional.empty();
        if (channels.contains(c)) return Optional.of(c);
        String ns = c.substring(0, c.indexOf(':'));
        return namespaces.contains(ns) ? Optional.of(ns + ":*") : Optional.empty();
    }

    /** The rule a client brand breaks ("brand:<name>"), if any. Whole brand, case-insensitive. */
    public Optional<String> brand(String brand) {
        if (brand == null) return Optional.empty();
        String b = brand.trim().toLowerCase(Locale.ROOT);
        return brands.contains(b) ? Optional.of("brand:" + b) : Optional.empty();
    }

    public boolean isEmpty() { return channels.isEmpty() && namespaces.isEmpty() && brands.isEmpty(); }
}
