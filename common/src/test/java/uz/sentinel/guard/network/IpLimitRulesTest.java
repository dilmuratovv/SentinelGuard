package uz.sentinel.guard.network;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Pure IpLimit rules, without a database. */
class IpLimitRulesTest {
  static final long DAY = 86_400_000L;
  static IpLimit.Slot slot(UUID u, String name, String net, long seen) { return new IpLimit.Slot(u, name, net, seen); }

  @Test void overridesAreKeyedByNetworkSoAnyIpv6FormMatches() {
    var s = new IpLimit.Settings(1, 0, Map.of("2001:db8:1:2::99", 4), Set.of());
    assertEquals(4, s.limitFor(IpAddresses.network("2001:db8:1:2:abcd::1")));
    assertEquals(1, s.limitFor(IpAddresses.network("2001:db8:1:3::1")));
  }

  @Test void overrideCanTurnOneAddressOffOrOnAlone() {
    var off = new IpLimit.Settings(2, 0, Map.of("1.1.1.1", 0), Set.of());
    List<IpLimit.Slot> full = List.of(slot(UUID.randomUUID(), null, "1.1.1.1", 1), slot(UUID.randomUUID(), null, "1.1.1.1", 2));
    assertTrue(IpLimit.blockers(UUID.randomUUID(), null, "1.1.1.1", full, off, 3).isEmpty(), "override 0 turns that address off");
    var onlyOne = new IpLimit.Settings(0, 0, Map.of("2.2.2.2", 1), Set.of());
    assertTrue(onlyOne.enabled());
    assertFalse(IpLimit.blockers(UUID.randomUUID(), null, "2.2.2.2", List.of(slot(UUID.randomUUID(), null, "2.2.2.2", 1)), onlyOne, 2).isEmpty());
    assertFalse(IpLimit.Settings.OFF.enabled());
  }

  @Test void blockersAreOldestFirstAndForgottenOrExemptSlotsDoNotCount() {
    UUID old = UUID.randomUUID(), fresh = UUID.randomUUID(), staff = UUID.randomUUID();
    var s = new IpLimit.Settings(2, 10 * DAY, Map.of(), Set.of(" Staff "));
    var slots = List.of(slot(fresh, null, "3.3.3.3", 9 * DAY), slot(old, null, "3.3.3.3", 5 * DAY),
        slot(staff, "staff", "3.3.3.3", 9 * DAY), slot(UUID.randomUUID(), null, "3.3.3.3", 0));
    var blockers = IpLimit.blockers(UUID.randomUUID(), "new", "3.3.3.3", slots, s, 11 * DAY);
    assertEquals(List.of(old, fresh), blockers.stream().map(IpLimit.Slot::player).toList());
  }

  @Test void holderReentersEvenWhenOverTheLimitAndNullNetworkIsAllowed() {
    UUID a = UUID.randomUUID();
    var s = new IpLimit.Settings(1, 0, Map.of(), Set.of());
    var slots = List.of(slot(UUID.randomUUID(), null, "4.4.4.4", 1), slot(a, null, "4.4.4.4", 2));
    assertTrue(IpLimit.blockers(a, null, "4.4.4.4", slots, s, 3).isEmpty());
    assertTrue(IpLimit.blockers(UUID.randomUUID(), null, null, slots, s, 3).isEmpty());
  }

  @Test void exemptMatchesNameAnyCaseAndUuid() {
    UUID u = UUID.randomUUID();
    var s = new IpLimit.Settings(1, 0, Map.of(), Set.of("Moderator", u.toString(), " "));
    assertTrue(s.exempt(null, "MODERATOR"));
    assertTrue(s.exempt(u, null));
    assertFalse(s.exempt(UUID.randomUUID(), "player"));
  }
}
