# SentinelGuard 3.0.0

Previous release: 2.7.0. Part of the Sentinel Suite 3.0.0 release (all five plugins are 3.0.0).

## Changes

- **One Sentinel Suite layout.** All five plugins are 3.0.0 with the same main-command shape (`help`, `version`, `reload`), the same `/… version` reply (name, version, author, server, live numbers), the same prefix/colours/messages and `sentinel.<plugin>.<action>` permissions. Old permission names stay as parents of the new ones, so existing LuckPerms grants keep working.
- **Folia.** `folia-supported: true`; every task runs on the matching global, region, entity or async scheduler (the same code runs on Paper).
- **Compatibility.** Paper 1.21 – 26.4.1, Leaf, Folia; Java 21 bytecode (runs on Java 25).
- **Config.** `config.yml` gets `config-version: 3`, `debug` and a `messages:` section (`prefix`, `no-permission`, `reloaded`, …). An older file is migrated automatically on start: values you changed are kept, untouched old defaults take the new defaults, and the previous file is saved once as `config.old.yml`.
  The old top-level `prefix:` moves to `messages.prefix`.
- **IP limit kept.** The 2.7.0 per-IP account limit (`IpLimit`, table `sg_ip_slots`, `/sg iplimit`) works as before. New tests cover overrides by network (IPv6 /64), exempt names/UUIDs, forgotten slots and holder re-entry, and ban rules (expiry, revocation, kick never active, ban/IP-ban replacement, IP-ban address forms).
- **Folia.** Kicks and teleports run on the player's own thread; freeze watchdog uses `teleportAsync`.
- **Data.** Bans, mutes, warnings, IP history, the `sg_*` tables and YAML files are read unchanged; no migration is needed.
- **Velocity.** Accepts `sentinel.guard.iplimit.bypass` / `sentinel.guard.proxy` as well as the old names.

## Commands: old → new

| Old | New |
|---|---|
| `/sg status`, `stats`, `mods`, `iplimit`, `import-legacy`, `reload`, `version` | unchanged |
| `/sg info`, `/sg ver` | aliases of `/sg version` |
| — | `/sg help` |

## Permissions: old → new

Old names keep working: each is a parent of its new name.

| Old | New |
|---|---|
| `guard.admin` | `sentinel.guard.admin` |
| `guard.staff` | `sentinel.guard.staff` |
| `guard.ban` | `sentinel.guard.ban` |
| `guard.unban` | `sentinel.guard.unban` |
| `guard.ipban` | `sentinel.guard.ipban` |
| `guard.unbanip` | `sentinel.guard.unbanip` |
| `guard.mute` | `sentinel.guard.mute` |
| `guard.unmute` | `sentinel.guard.unmute` |
| `guard.kick` | `sentinel.guard.kick` |
| `guard.warn` | `sentinel.guard.warn` |
| `guard.unwarn` | `sentinel.guard.unwarn` |
| `guard.history` | `sentinel.guard.history` |
| `guard.alts` | `sentinel.guard.alts` |
| `guard.staffchat` | `sentinel.guard.staffchat` |
| `guard.staffhistory` | `sentinel.guard.staffhistory` |
| `guard.freeze` | `sentinel.guard.freeze` |
| `guard.mods.alerts` | `sentinel.guard.mods.alerts` |
| `guard.mods.bypass` | `sentinel.guard.mods.bypass` |
| `guard.admin.bypass` | `sentinel.guard.bypass` |
| `sus.admin` | `sentinel.guard.sus` + `sentinel.guard.freeze` |
| `sentinelguard.iplimit.bypass` | `sentinel.guard.iplimit.bypass` |
| `sentinelguard.proxy.admin` (Velocity) | `sentinel.guard.proxy` |
| — | `sentinel.guard.status`, `.stats`, `.mods`, `.iplimit`, `.iplimit.release`, `.import-legacy`, `.reload`, `.version`, `.help` |

## Testing

`mvn clean verify` passes (unit tests, plugin.yml/config layout test, config migration tests in SentinelCommon). Folia and Paper 26.4.x were not run on a real server for this release; on Folia please watch the console after the first start and report any `IllegalStateException` about threads.
