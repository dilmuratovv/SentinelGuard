package uz.sentinel.guard.network;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class OutboxCursorTest {
    private final TreeMap<Long, OutboxEvent> committed = new TreeMap<>();
    private final AtomicLong now = new AtomicLong(1_000_000);

    private void commit(long... sequences) {
        for (long s : sequences) committed.put(s, new OutboxEvent(s, UUID.randomUUID(), null, UUID.randomUUID(), null, OutboxEvent.Action.PLAYER, Instant.EPOCH));
    }

    private OutboxCursor cursor() throws Exception {
        return new OutboxCursor((after, limit) -> committed.tailMap(after, false).values().stream().limit(limit).toList(),
                committed.isEmpty() ? 0 : committed.lastKey(), now::get);
    }

    private static List<Long> apply(OutboxCursor c) throws Exception {
        List<OutboxEvent> events = c.unread();
        events.forEach(c::done);
        return events.stream().map(OutboxEvent::sequence).toList();
    }

    /** Server A got number 5 first but committed after server B's number 6. */
    @Test
    void aLateCommitWithALowerNumberIsNotLost() throws Exception {
        commit(1, 2, 3, 4);
        OutboxCursor c = cursor();
        assertEquals(List.of(), apply(c), "what was there at the start is part of the loaded state");
        commit(6);
        assertEquals(List.of(6L), apply(c));
        now.addAndGet(2_000);
        commit(5);
        assertEquals(List.of(5L), apply(c));
        assertEquals(List.of(), apply(c), "nothing is applied twice");
        assertEquals(6, c.last());
    }

    @Test
    void aCommitThatWasOpenDuringTheStartIsNotLost() throws Exception {
        commit(1, 3);
        OutboxCursor c = cursor();
        commit(2);
        assertEquals(List.of(2L), apply(c));
    }

    @Test
    void failedEventsComeBack() throws Exception {
        OutboxCursor c = cursor();
        commit(1, 2);
        assertEquals(2, c.unread().size());
        c.done(committed.get(1L));
        assertEquals(List.of(2L), apply(c));
    }

    @Test
    void oldNumbersAreSettledAndManyPagesAreRead() throws Exception {
        OutboxCursor c = cursor();
        for (long s = 1; s <= 1234; s++) commit(s);
        assertEquals(1234, apply(c).size());
        now.addAndGet(OutboxCursor.OVERLAP_MS + 1);
        assertEquals(List.of(), apply(c));
        commit(1235);
        assertEquals(List.of(1235L), apply(c));
    }
}
