package uz.sentinel.guard.paper.punishment;
import org.junit.jupiter.api.Test;
import uz.sentinel.guard.network.NetworkPunishment;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PunishmentRecordTest {
  static PunishmentRecord rec(PunishmentType type, long duration, long end, boolean active) {
    long now = System.currentTimeMillis();
    return new PunishmentRecord("x", type, UUID.randomUUID(), "Steve", null, null, null, " ", duration, now, end, active, false);
  }

  @Test void expiryRules() {
    long now = System.currentTimeMillis();
    assertFalse(rec(PunishmentType.BAN, -1, -1, true).isExpired(), "permanent");
    assertFalse(rec(PunishmentType.BAN, 60_000, now + 60_000, true).isExpired());
    assertTrue(rec(PunishmentType.BAN, 60_000, now - 1, true).isExpired());
    assertTrue(rec(PunishmentType.BAN, -1, -1, false).isExpired(), "lifted");
    assertTrue(rec(PunishmentType.KICK, 0, now + 60_000, true).isExpired(), "kicks never stay active");
  }

  @Test void defaultsForMissingNames() {
    var r = rec(PunishmentType.MUTE, -1, -1, true);
    assertEquals("Console", r.getPunisherName());
    assertEquals("Qoidabuzarlik", r.getReason());
  }

  @Test void networkRowMapsTimesRevocationAndSkipsFreeze() {
    Instant start = Instant.parse("2026-01-01T00:00:00Z");
    UUID player = UUID.randomUUID();
    var ban = new NetworkPunishment(UUID.randomUUID(), player, "Steve", null, NetworkPunishment.Type.BAN, "x-ray",
        null, "Admin", "lobby", start, start.plusSeconds(3600), false,
        new NetworkPunishment.Revocation("Mod", "appeal", start.plusSeconds(60)));
    var r = PunishmentRecord.fromNetwork(ban);
    assertEquals(PunishmentType.BAN, r.getType());
    assertEquals(3_600_000L, r.getDurationMs());
    assertFalse(r.isActive());
    assertEquals("Mod", r.getUnpunisherName());
    assertEquals(ban.id(), r.getNetworkId());

    var perm = new NetworkPunishment(UUID.randomUUID(), player, "Steve", null, NetworkPunishment.Type.BAN, "x-ray",
        null, "Admin", "lobby", start, null, false, null);
    assertTrue(PunishmentRecord.fromNetwork(perm).isPermanent());
    var freeze = new NetworkPunishment(UUID.randomUUID(), player, "Steve", null, NetworkPunishment.Type.FREEZE, "check",
        null, "Admin", "lobby", start, null, false, null);
    assertNull(PunishmentRecord.fromNetwork(freeze));
  }
}
