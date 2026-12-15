package uz.sentinel.guard.network;
import java.util.*;
/**
 * Accounts per address. Every account holds one slot: the address (IPv4, or IPv6 /64) it last joined from.
 * A join from an address whose slots are full is refused; a join that is allowed moves the account's slot to that
 * address, so the old address frees up and stays only in the IP history.
 */
public final class IpLimit {
    /** One account's slot. {@code name} may be null when the account was never seen with a name. */
    public record Slot(UUID player, String name, String network, long lastSeenMs) {}

    /**
     * @param maxAccounts   slots per address; 0 or less turns the limit off
     * @param forgetAfterMs a slot not used for this long no longer counts; 0 keeps slots forever
     * @param overrides     address (any form, see {@link IpAddresses#network}) -> its own limit
     * @param exempt        player names (any case) and UUIDs that are never limited and hold no slot
     */
    public record Settings(int maxAccounts, long forgetAfterMs, Map<String, Integer> overrides, Set<String> exempt) {
        public Settings {
            Map<String, Integer> byNetwork = new HashMap<>();
            overrides.forEach((ip, limit) -> { String n = IpAddresses.network(ip); if (n != null && limit != null) byNetwork.put(n, limit); });
            overrides = Map.copyOf(byNetwork);
            Set<String> keys = new HashSet<>();
            for (String e : exempt) if (e != null && !e.isBlank()) keys.add(e.trim().toLowerCase(Locale.ROOT));
            exempt = Set.copyOf(keys);
        }
        public static final Settings OFF = new Settings(0, 0, Map.of(), Set.of());
        public boolean enabled() { return maxAccounts > 0 || overrides.values().stream().anyMatch(v -> v > 0); }
        public int limitFor(String network) { return overrides.getOrDefault(network, maxAccounts); }
        public boolean exempt(UUID player, String name) {
            return (player != null && exempt.contains(player.toString())) || (name != null && exempt.contains(name.toLowerCase(Locale.ROOT)));
        }
        boolean counts(Slot slot, long now) {
            return !exempt(slot.player(), slot.name()) && (forgetAfterMs <= 0 || now - slot.lastSeenMs() < forgetAfterMs);
        }
    }

    private IpLimit() {}

    /** The slots on {@code network} that count, oldest first. */
    public static List<Slot> holders(String network, Collection<Slot> slots, Settings settings, long now) {
        List<Slot> out = new ArrayList<>();
        for (Slot s : slots) if (network.equals(s.network()) && settings.counts(s, now)) out.add(s);
        out.sort(Comparator.comparingLong(Slot::lastSeenMs));
        return out;
    }

    /**
     * The accounts that fill the address when {@code player} wants to join from it; an empty list means the join is
     * allowed. An account that already holds a slot on the address is always let back in.
     */
    public static List<Slot> blockers(UUID player, String name, String network, Collection<Slot> slots, Settings settings, long now) {
        if (network == null || settings.exempt(player, name)) return List.of();
        int limit = settings.limitFor(network);
        if (limit <= 0) return List.of();
        List<Slot> holders = holders(network, slots, settings, now);
        for (Slot s : holders) if (s.player().equals(player)) return List.of();
        return holders.size() >= limit ? List.copyOf(holders) : List.of();
    }
}
