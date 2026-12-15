package uz.sentinel.guard.network;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class IpLimitTest {
  static final long DAY = 86_400_000L;
  static IpLimit.Settings limit(int max) { return new IpLimit.Settings(max, 0, Map.of(), Set.of()); }

  JdbcPunishmentStore store() throws Exception {
    var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
    var s = new JdbcPunishmentStore(ds); s.initialize(); return s;
  }
  static Instant at(long ms) { return Instant.ofEpochMilli(ms); }

  @Test void threeAccountsFitTheFourthIsRefusedAndAHolderAlwaysReturns() throws Exception {
    var store = store(); var s = limit(3);
    UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
    assertTrue(store.claimIpSlot(a, "A", "1.2.3.4", s, at(1)).isEmpty());
    assertTrue(store.claimIpSlot(b, "B", "1.2.3.4", s, at(2)).isEmpty());
    assertTrue(store.claimIpSlot(c, "C", "/1.2.3.4:5000", s, at(3)).isEmpty());
    assertEquals(3, store.claimIpSlot(d, "D", "1.2.3.4", s, at(4)).size());
    assertTrue(store.claimIpSlot(a, "A", "1.2.3.4", s, at(5)).isEmpty(), "a holder is let back in");
    assertTrue(store.ipSlotOf(d).isEmpty(), "a refused join takes no slot");
  }

  @Test void movingToANewAddressFreesTheOldOne() throws Exception {
    var store = store(); var s = limit(3);
    UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
    for (UUID u : List.of(a, b, c)) assertTrue(store.claimIpSlot(u, null, "1.2.3.4", s, at(1)).isEmpty());
    assertTrue(store.claimIpSlot(a, null, "5.6.7.8", s, at(2)).isEmpty());
    assertEquals("5.6.7.8", store.ipSlotOf(a).orElseThrow().network());
    assertEquals(2, store.ipSlots("1.2.3.4").size());
    assertTrue(store.claimIpSlot(d, null, "1.2.3.4", s, at(3)).isEmpty(), "the slot a left is free");
    assertFalse(store.claimIpSlot(a, null, "1.2.3.4", s, at(4)).isEmpty(), "a cannot come back to a full address");
  }

  @Test void ipv6SubscriberCountsAsOneAddress() throws Exception {
    var store = store(); var s = limit(1);
    assertTrue(store.claimIpSlot(UUID.randomUUID(), null, "2001:db8:1:2::10", s, at(1)).isEmpty());
    assertFalse(store.claimIpSlot(UUID.randomUUID(), null, "2001:db8:1:2:ffff::1", s, at(2)).isEmpty());
    assertTrue(store.claimIpSlot(UUID.randomUUID(), null, "2001:db8:1:3::1", s, at(3)).isEmpty());
  }

  @Test void forgottenSlotsExemptAccountsOverridesAndOff() throws Exception {
    var store = store();
    UUID a = UUID.randomUUID(), b = UUID.randomUUID(), staff = UUID.randomUUID();
    var forget = new IpLimit.Settings(1, 30 * DAY, Map.of(), Set.of());
    assertTrue(store.claimIpSlot(a, null, "9.9.9.9", forget, at(0)).isEmpty());
    assertFalse(store.claimIpSlot(b, null, "9.9.9.9", forget, at(DAY)).isEmpty());
    assertTrue(store.claimIpSlot(b, null, "9.9.9.9", forget, at(31 * DAY)).isEmpty(), "an unused slot is forgotten");

    var exempt = new IpLimit.Settings(1, 0, Map.of(), Set.of("Admin", staff.toString()));
    assertTrue(store.claimIpSlot(UUID.randomUUID(), "admin", "8.8.8.8", exempt, at(1)).isEmpty());
    assertTrue(store.claimIpSlot(staff, null, "8.8.8.8", exempt, at(2)).isEmpty());
    assertTrue(store.ipSlots("8.8.8.8").isEmpty(), "exempt accounts hold no slot");

    var cafe = new IpLimit.Settings(1, 0, Map.of("7.7.7.7", 3), Set.of());
    for (int i = 0; i < 3; i++) assertTrue(store.claimIpSlot(UUID.randomUUID(), null, "7.7.7.7", cafe, at(i)).isEmpty());
    assertFalse(store.claimIpSlot(UUID.randomUUID(), null, "7.7.7.7", cafe, at(9)).isEmpty());

    for (int i = 0; i < 5; i++) assertTrue(store.claimIpSlot(UUID.randomUUID(), null, "6.6.6.6", IpLimit.Settings.OFF, at(i)).isEmpty());
    assertTrue(store.ipSlots("6.6.6.6").isEmpty(), "off writes nothing");
  }

  @Test void releaseFreesASlot() throws Exception {
    var store = store(); var s = limit(1); UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    store.claimIpSlot(a, null, "4.4.4.4", s, at(1));
    assertFalse(store.claimIpSlot(b, null, "4.4.4.4", s, at(2)).isEmpty());
    assertTrue(store.releaseIpSlot(a));
    assertTrue(store.claimIpSlot(b, null, "4.4.4.4", s, at(3)).isEmpty());
  }
}
