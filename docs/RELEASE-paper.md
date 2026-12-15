SentinelGuard 2.6.1 for Paper: code clean-up, no change in behaviour.

**2.6.1:**
- Unused methods removed and the config-update code now comes from the shared [SentinelCommon](https://github.com/dilmuratovv/SentinelCommon) repository (a git submodule compiled into the jar). The build no longer prints shade warnings.
- Configs, commands, permissions and stored data are unchanged.

**2.6.0:** an old config.yml is brought up to date automatically.

**2.6.0:**
- **The config updates itself.** Before 2.6.0 a missing section (for example `mods:`) was not added by an update, and banned-mod blocking stayed silently off. On start Guard now copies every section and key the default config has and yours lacks into `config.yml`, with its comments, at the end of its section. Nothing you wrote is changed or removed, the old file is kept once as `config.yml.bak-<version>`, and the log lists what was added. (2.5.0 only warned and wrote `config.new.yml`.)

**2.5.0:**
- **Readable names.** The kick screen and the staff alert say "Litematica (servux)" or "Xaero's Minimap" instead of `servux:*` or `xaerominimap:*`; the technical rule stays in brackets and in the console. Names come from `mods.display-names` (a rule without a name is shown as it is). New placeholder `{rule}` in `mods.kick-message` and `mods.alert-format`.
- **`/sg reload` no longer kicks.** Reloading re-checks every online player; before, a player with a banned mod (staff too) was kicked on the spot. Now they are only reported to staff and put on `/sus`, and the kick comes the next time they join.
- **Repeated alerts are folded.** The first alert for a player and mod goes to staff at once; the same player rejoining within `mods.alert-merge-seconds` (default 60, `0` = every time) is counted and shown as `(+N marta)` on the next alert.
- **Outdated config is reported.** A plugin update never adds sections to an existing `config.yml`, so a missing `mods:` section silently switched banned-mod blocking off. At start the log now lists every section or key the default config has and yours lacks (`mods`, `mods.action`...), says so, and writes the default config next to it as `config.new.yml`. `config.yml` is never changed. A missing `mods:` section also logs its own warning.
- More default banned namespaces: cheat clients (lambda, phobos, konas, gamesense, osiris, ...), automation mods (clickcrystals, autofish, autototem, killaura, ...) and x-ray/ESP mods (oreesp, xraymod, orexray, ...). Only used when your config has no `mods:` list of its own.
- `settings.sound-effects` is not read by any code; it stays in the file so old configs remain valid and is marked "not used".


**2.4.1:**
- `/kick` and `/freeze` took the first online player whose name *starts* with what was typed, so `/kick Al` could kick
  `Alex` when no `Al` was online. Both now match the whole name only (on a network the player can still be on another
  server, and `/unfreeze` still works on an offline player).
- A kick from the GUI (player menu and quick punish) and the automatic kick after too many warnings counted as "left
  while frozen", so a frozen player kicked that way was banned if they did not come back in time. They now work like
  `/kick`: the freeze is kept and they are frozen again when they return, with no ban.
- A reason typed in chat for the `/sus` menu is now handled on the main thread. Before, the sus list was changed
  and permissions were checked on the chat thread, at the same time as the server was using them.
- Dates on ban screens, mute messages and history were formatted with a shared formatter that is not thread-safe; with
  logins and chat at the same moment a date could come out wrong. Fixed.

**2.4.0:** clients that announce a banned mod are handled by Guard (before, SentinelAC kicked them on its own, without
telling staff or `/sus`). New `mods:` section in `config.yml` (an existing config without it uses the defaults below; copy the section from the default config to change them):
- `blacklisted-namespaces` / `blacklisted-channels`: plugin channels a client announces (on join, a moment later and on
  every later registration), matched as a whole namespace or an exact channel, never as part of a word
  (`baritone` does not match `innocent:baritone`). Defaults: baritone, meteor-client, meteor, wurst, liquidbounce,
  aristois, impact, futureclient, rusherhack, thunderhack, freecam, bleachhack, salhack, kamiblue, inertia, xray,
  advancedxray. Minimaps (xaerominimap, journeymap) and tweak mods are allowed unless you add them.
- `blacklisted-brands`: client brands (exact, case-insensitive), empty by default.
- `action: kick` (the player can join again without the mod; it is not a ban) or `alert` (staff only).
- staff with `guard.staff`, `guard.admin` or `guard.mods.alerts` get an alert; `add-sus: true` puts the player on `/sus`;
  `guard.mods.bypass` exempts trusted clients.
- `/sg mods <player>` lists the brand and channels a client announced and the rule each one breaks; `/sg status` shows
  the count. Cheat clients can hide their channels: this stops the mods that announce themselves.

Use it with SentinelAC 2.9.0, which no longer kicks for plugin channels.

**Earlier in 2.3:** the moderation hub of the Sentinel suite. This release closes the escape routes and
loopholes a determined player or a careless command could use.

**2.3.2:** vanilla's ban commands can no longer go around Guard: `/minecraft:ban`, `/minecraft:ban-ip`, `/minecraft:pardon`, `/minecraft:pardon-ip` and the unprefixed `/pardon-ip` are Guard commands now, from the console and command blocks too (before, only players typing them were redirected, and `/pardon-ip`, `/minecraft:ban-ip` were not), so every ban gets Guard's record, staff immunity and network sync. `/minecraft:kick` deliberately stays vanilla: plugins such as anticheats use it, and a frozen player kicked that way must still come back or be banned. Checking whether an offline player is staff with LuckPerms no longer stalls the server: the user is loaded from LuckPerms storage off the main thread and the command continues when the answer is there (before, the main thread waited up to 400 ms and then fell back to the local registry, so staff known only to LuckPerms storage could be banned when the storage was slower).

**2.3.1:** database connections are probed every 20 s and replaced after 240 s (`network.database.keepalive-seconds`, `max-lifetime-seconds`), so hosts that close idle connections no longer cause `4031 ... inactivity` warnings. Nothing else changed from 2.3.0.

**Freeze (screenshare checks)**
- A frozen player who **quits** is banned at once. One who **loses connection, crashes or is kicked by an anticheat**
  (all of which a cheat client can provoke on purpose: stop answering keep-alives, send a bad packet) must come back
  within `freeze.return-grace-seconds` (default 180), where they are frozen again, or is banned
  (`freeze.auto-ban-reason-no-return`). A kick through Guard's own `/kick` and a server restart never ban. Before,
  any kick or lost connection banned, and a freeze ended silently when the player came back.
- No way out while frozen: boats, horses and minecarts, ender pearls (throw and teleport), chorus fruit, portals,
  spectator teleports and elytra gliding are all blocked; a watchdog pulls the player back if anything else moves them.
  Staff and plugin teleports still work.
- Frozen in mid-air: held with temporary flight instead of being kicked for flying; the flight is taken back on
  unfreeze and before the player's data is saved on leaving.
- `/unfreeze` works on a player who is offline (it also cancels the return deadline).

**Mute**
- Signs are placed blank, books cannot be written or signed, and anvil renames are blocked while muted.
- The built-in command list now covers party, clan, guild, faction, town, island and channel chats of common plugins
  (`/party chat`, `/pc`, `/clan chat`, `/f c`, `/gc`, `/tc`, `/ch`, `/qm` ...), `/afk <message>`, `/nick` and item
  renames, with subcommand matching (`/party invite` is still allowed). `mute-blocked-commands` now adds to the built-in
  list, `mute-allowed-commands` removes entries from it.

**Commands**
- A mistyped duration (`/ban Steve 1dd cheating`, `7`, `1.5h`, `0d`) is rejected with a message instead of becoming a
  permanent ban with the typo in its reason. `1mo1d` and other combinations parse correctly; overflowing values are refused.
- Player names are resolved without blocking the server: known names at once, unknown ones off the main thread. On
  online-mode (or proxy online-mode) servers a name Mojang does not know is reported as not found instead of being
  punished under an offline UUID the real account would never match.
- Offline staff are protected: everyone seen with a staff permission is remembered (`staff.txt`, and the shared
  database in network mode), and LuckPerms is asked directly when installed. Before, only operators were protected
  while offline.

**IP bans and alts**
- IPv6 IP bans cover the player's whole /64 network (one home connection can pick any address in it); alt detection
  groups IPv6 the same way. Existing exact-address bans keep working.
- Shared addresses (mobile carrier NAT, schools, cafes, VPN exits: `alts.shared-ip-accounts`, default 6 accounts) no
  longer link unrelated players in `/alts` or raise alt alerts, and `/ipban` on one asks for `-f` because it would ban
  everyone behind it.

**SentinelAC flags**
- Each check has its own threshold and window. Rare, high-confidence combat checks (KillAura, Tracking, Backtrack,
  AutoTotem, CrystalAura...) reach `/sus` from the first flag; Reach and AutoClicker from a few; movement checks, which
  lag also trips, need a burst. Before, every check needed 10 flags in 60 seconds, which the rare checks never reach.
  Override with `integrations.sentinelac.checks.<check or prefix*>: "<flags>/<seconds>"`.

Tested on Paper 26.3, 1.21.11 and 1.21.1 with real protocol clients (freeze, mute, commands, IP and SentinelAC
scenarios, each with an unmuted or unfrozen control), and on a Velocity network with MariaDB.

One JAR for Paper 1.21 through 26.3 (Java 21; Java 25 on 26.x). Upgrade the Velocity plugin to 2.3.0 too: it now
enforces freeze across the network.

The attached JAR is signed with the Sentinel suite certificate (`CN=Sentinel Suite`, SHA-256 `64:10:FE:2E:43:F2:23:F6:BD:55:94:BA:20:26:F2:54:0B:36:D7:26:F1:2D:69:4E:4C:B5:BF:22:03:C3:82:91`, self-signed). Check with `jarsigner -verify -certs SentinelGuard-2.4.1-paper.jar`. Checksums are in `SHA256SUMS.txt`.
