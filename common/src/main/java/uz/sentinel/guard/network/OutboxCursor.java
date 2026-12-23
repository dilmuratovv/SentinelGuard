package uz.sentinel.guard.network;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Reads the outbox so that no change is lost and none is applied twice. The database hands out sequence numbers when a
 * row is inserted, not when its transaction commits: a lower number can appear after a higher one was already read. So
 * every read goes back over the last {@link #OVERLAP_MS} and skips what was already applied.
 */
public final class OutboxCursor {
    @FunctionalInterface
    public interface Reader { List<OutboxEvent> after(long sequence, int limit) throws SQLException; }

    /** Longer than any Guard transaction can stay open (the drivers give up after 5 s without an answer). */
    static final long OVERLAP_MS = 30_000;
    private static final int PAGE = 500;
    private static final int START_OVERLAP = 200;

    private final Reader reader;
    private final LongSupplier millis;
    /** Applied sequence numbers above {@link #floor}, with the time they were applied. */
    private final Map<Long, Long> applied = new HashMap<>();
    /** Everything up to here is settled and not read again. */
    private long floor;
    private long last;

    /** Starts behind everything visible now (the caller loads the current state from SQL itself). */
    public static OutboxCursor atEnd(JdbcPunishmentStore store) throws SQLException {
        return new OutboxCursor(store::outboxAfter, store.latestSequence(), () -> System.nanoTime() / 1_000_000);
    }

    OutboxCursor(Reader reader, long latest, LongSupplier millis) throws SQLException {
        this.reader = reader;
        this.millis = millis;
        this.floor = Math.max(0, latest - START_OVERLAP);
        this.last = latest;
        for (OutboxEvent e : unread()) if (e.sequence() <= latest) done(e);
    }

    /** The highest sequence number applied so far. */
    public synchronized long last() { return last; }

    /** Committed events not applied yet, lowest first; they are returned again until {@link #done}. */
    public synchronized List<OutboxEvent> unread() throws SQLException {
        long old = millis.getAsLong() - OVERLAP_MS;
        for (Map.Entry<Long, Long> e : applied.entrySet()) if (e.getValue() < old) floor = Math.max(floor, e.getKey());
        applied.keySet().removeIf(s -> s <= floor);
        List<OutboxEvent> out = new ArrayList<>();
        long from = floor;
        while (true) {
            List<OutboxEvent> page = reader.after(from, PAGE);
            for (OutboxEvent e : page) {
                from = e.sequence();
                if (!applied.containsKey(from)) out.add(e);
            }
            if (page.size() < PAGE) return out;
        }
    }

    public synchronized void done(OutboxEvent event) {
        applied.put(event.sequence(), millis.getAsLong());
        last = Math.max(last, event.sequence());
    }
}
