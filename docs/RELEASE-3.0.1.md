# SentinelGuard 3.0.1

Previous release: 3.0.0. SentinelAC has no changes and stays at 3.0.0.

## Changes

- **Network punishments are not missed.** Servers and the proxy read the shared table with an overlap, so a row that is committed late is still applied; a row that cannot be read is skipped instead of stopping the rest.
- **Freezes survive a restart or crash** on a standalone server (`frozen.yml`).
- **`/ipban` protects staff.** An address used by protected staff is refused, also with `-f`; the console can still ban it.
- **Damaged data files** are kept aside and the `.bak` copy is used, instead of starting empty.
- **Bedrock (Floodgate) names.** `/ban`, `/mute`, `/warn` and the other commands no longer report success for a Bedrock player who never joined: that punishment was stored under a made-up ID and never applied. They now say that the player has to join once first.
- **GUI "TP Here"** respects staff immunity.

## Upgrading

Install the Paper and Velocity jars together. No config or database change is needed.

## Testing

`mvn clean verify` passes. The signed Paper jars and SentinelAC 3.0.0 were run together on a real Paper 26.3 server (build 205) with protocol bots; the same code also ran on build 16. Bedrock was tested with a protocol client through Geyser and Floodgate on the same server. The network test (MariaDB, Redis, two Paper 1.21.11 servers behind Velocity 3.5.1 and 4.1.1 - 4.3.1) passes in CI on a build of this source. Folia and Geyser on a Velocity proxy were not run for this release.
