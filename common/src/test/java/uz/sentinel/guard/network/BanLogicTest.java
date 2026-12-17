package uz.sentinel.guard.network;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Ban rules: activity, replacement, validation and the address forms an IP ban applies to. */
class BanLogicTest {
  static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
  static NetworkPunishment row(NetworkPunishment.Type type, String ip, Instant expires, NetworkPunishment.Revocation rev) {
    UUID player = type == NetworkPunishment.Type.IP_BAN ? null : UUID.randomUUID();
    return new NetworkPunishment(UUID.randomUUID(), player, player == null ? null : "Steve", ip, type, "cheat",
        null, "Console", "lobby", T0, expires, false, rev);
  }

  @Test void temporaryBanIsActiveUntilExpiryOnly() {
    var ban = row(NetworkPunishment.Type.BAN, null, T0.plusSeconds(3600), null);
    assertTrue(ban.activeAt(T0.plusSeconds(10)));
    assertTrue(ban.activeAt(T0.minusSeconds(5)), "a clock behind the issuer still enforces the ban");
    assertFalse(ban.activeAt(T0.plusSeconds(3600)));
  }

  @Test void permanentBanStaysActiveUntilRevoked() {
    assertTrue(row(NetworkPunishment.Type.BAN, null, null, null).activeAt(T0.plusSeconds(10L * 365 * 86400)));
    var revoked = row(NetworkPunishment.Type.BAN, null, null, new NetworkPunishment.Revocation("Admin", "appeal", T0.plusSeconds(1)));
    assertTrue(revoked.revoked());
    assertFalse(revoked.activeAt(T0.plusSeconds(2)));
  }

  @Test void kicksAreNeverActive() {
    assertFalse(row(NetworkPunishment.Type.KICK, null, null, null).activeAt(T0));
  }

  @Test void banAndIpBanReplaceEachOtherButNotMutes() {
    assertEquals(EnumSet.of(NetworkPunishment.Type.BAN, NetworkPunishment.Type.IP_BAN), NetworkPunishment.Type.BAN.replaces());
    assertEquals(NetworkPunishment.Type.BAN.replaces(), NetworkPunishment.Type.IP_BAN.replaces());
    assertFalse(NetworkPunishment.Type.MUTE.replaces().contains(NetworkPunishment.Type.BAN));
    assertTrue(NetworkPunishment.Type.WARN.replaces().isEmpty());
  }

  @Test void invalidRowsAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> row(NetworkPunishment.Type.IP_BAN, null, null, null), "ip ban without ip");
    assertThrows(IllegalArgumentException.class, () -> row(NetworkPunishment.Type.IP_BAN, "/1.2.3.4:25565", null, null), "ip not normalized");
    assertThrows(IllegalArgumentException.class, () -> row(NetworkPunishment.Type.BAN, null, T0, null), "expiry not after creation");
    assertThrows(IllegalArgumentException.class, () -> row(NetworkPunishment.Type.KICK, null, T0.plusSeconds(5), null), "kick cannot expire");
    assertDoesNotThrow(() -> row(NetworkPunishment.Type.IP_BAN, IpAddresses.normalize("/1.2.3.4:25565"), null, null));
  }

  @Test void ipBanFormsCoverTheExactAddressAndTheIpv6Network() {
    assertEquals(List.of("1.2.3.4"), IpAddresses.banForms("/1.2.3.4:5000"));
    List<String> v6 = IpAddresses.banForms("2001:db8:1:2::10");
    assertEquals(2, v6.size());
    assertEquals("2001:db8:1:2::/64", v6.get(1));
    assertTrue(IpAddresses.sameNetwork("2001:db8:1:2::10", "2001:db8:1:2:ffff::1"));
    assertFalse(IpAddresses.sameNetwork("1.2.3.4", "1.2.3.5"));
    assertTrue(IpAddresses.banForms("not-an-ip").isEmpty());
  }
}
