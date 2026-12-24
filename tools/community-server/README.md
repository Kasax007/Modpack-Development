# Dreamcraft Community Server: extra files

Files for the Dreamcraft Community Server on Bisect Hosting. They are not part of the server pack.
`tools/bisecthosting.py` talks to the panel: `log` reads the console and `push` uploads a folder.

## `server_update.py` (the server to a new pack version)

Bisect builds its catalog entry "Dreamcraft 26.3 Fabric" (jar 3770) from the server pack that is marked on CurseForge,
usually 25 to 30 minutes after the marking (V1.6.12: almost 2 hours). Then:

```
Z="Dreamcraft 26.3 V1.6.13 Server Pack.zip"
python3 tools/community-server/server_update.py cea4ac7f 1.6.13 "$Z" check      # catalog, players, start jar, backups
python3 tools/community-server/server_update.py cea4ac7f 1.6.13 "$Z" snapshot   # before the update
python3 tools/community-server/server_update.py cea4ac7f 1.6.13 "$Z" all        # backup, install, align, start
```

`all` stops the server only when nobody is online and the catalog shows the version. It zips the world into
`/sicherung-vor-<version>`, installs with `{"type": "update"}` and waits until Bisect is done (`is_installing` false,
start jar present, mods unchanged for a minute; about 30 s). Then it aligns the mods to the server pack by URL-decoded
name (extra files go to `/alte-mods-vor-<version>`), writes `server.properties` from the snapshot and the community
settings again (the install overwrites configs: Chunk Loaders 100 / 4320, voice chat port 25566, the OPAC server-claim
config, ServerCore), and starts the server. `align --dry` shows what it would do.

When the catalog is late (it has taken up to 5 hours) or the server pack is not marked yet, and the release changes only
a few mods and text files, `byhand` does the same without the catalog:

```
python3 tools/community-server/server_update.py cea4ac7f 1.8.1 "$Z" byhand --from "Dreamcraft 26.3 V1.8.0 Server Pack.zip" --dry
```

It compares the new server pack with the one that runs now (`--from`), needs a download address for every new jar before
it disconnects anybody, then stops, backs up the world, writes the text files that differ and swaps the jars (`align`).
Without `--dry` it does the update; `--announce`, `--snap` and `--put` work as with `all`. The panel goes on showing the old
pack version until the next update through the catalog. `--dry` also says whether a file was changed on the server.

`python3 tools/community-server/test_server_update.py` runs both ways against a make-believe panel in memory. Run it after
every change to the script.

With players online, `--announce 30` counts down in the chat first. `--put LOCAL=/config/file` (repeatable) writes a
config that must be right at the first start and that the install removes, at the end of the align, so before the start.
After a day the live `latest.log` is too large for the panel to read; then the player count comes from the player files
(`/world/players/data`, saved every 5 minutes for everybody who is on). A snapshot without a usable `server.properties`
is refused (22.12.2026: Bisect answered with an error page and the old script would have kept an empty file).

What went wrong on 17.12.2026 (V1.6.12) and is handled now: the first script waited on `status` instead of
`is_installing`, aligned while Bisect was still installing, compared undecoded names (`%2b`) and moved the new start jar
`CF_Dreamcraft263_<version>.jar` away. The server did not start until a second install and a correct align (about
10 minutes offline).

What went wrong on 18.12.2026 (V1.7.1) and is handled now: Bisect's catalog showed 1.7.1 before the server pack was
marked on CurseForge and installed the client pack (283 jars instead of 261: client mods in, server-only mods out).
CurseForge stores `QuestIcons-1.3.9+26.3.jar` as `QuestIcons-1.3.9-26.3.jar`, so the exact name match moved Quest Icons
and Beach Craft out of `mods/` too, and `all` started the server anyway (no player joined; the server was stopped
without saving after a minute, the two jars moved back, the 7 missing server mods downloaded, restarted at 19:56 UTC;
the log and the entity files show nothing was lost). Now:
- names match with `+` and `-` treated alike (`mod_key`), besides URL escapes and `.disabled`;
- a jar of the server pack that is still missing is downloaded by the server itself (`files/pull`): the exact file,
  found on Modrinth by its SHA-1, on CurseForge by `pack/mods.json`, or (own mods) by the client pack's manifest, and
  checked by its size;
- if a mod of the pack is still missing, `all` stops with the server OFFLINE: blocks, items and mobs of a missing mod are
  gone for good once a chunk or a player is saved;
- after the install a NOTE says when Bisect installed the client pack (more jars than the server pack).
Mark the server pack on CurseForge right after its approval, before the catalog updates.

19.12.2026 (V1.7.2): after a day of running, `logs/latest.log` was too large for the panel to open
(FileSizeTooLargeException), so the player count failed right after "Updating now" and the chain stopped with the
server still on the old version. The player count is now "unknown" in that case (the countdown has run, so the update
goes on), and `all --warned` continues after such a stop without a second countdown. With the server pack marked,
Bisect installed it directly: 261 of 261 mods.

## `dreamcraft-server-ads/` (data pack)

Every 45 minutes the server writes one chat line:

> Want your own server? Use my code KASAX007 for 25% off your first month

The link opens Bisect Hosting's order page with Dreamcraft 26.3 already selected. It also carries the partner id, so
the order counts for us.

- `load.mcfunction` schedules the first message and creates the scoreboard objective `dreamcraft_ads`.
- `announce.mcfunction` prints the message, schedules the next one 54000 ticks later and adds 1 to `#sent`.
- `discord.mcfunction` (since 20.12.2026, the user's wish): half way between two ads, also every 45 minutes,

  > [Dreamcraft] Join our Discord for news, help and other players! [Join the Discord]

  A click opens `https://discord.com/invite/zuZVtVvJaY` (Kasax Lounge, the invite never expires). `load` starts it
  27000 ticks after the ad's timer; it counts in `#discord`.

**Location:** `/world/datapacks/dreamcraft-server-ads`. A restart or `/reload` turns it on. Afterwards
`datapack list enabled` must show `file/dreamcraft-server-ads`.

**Check on the server:** `scoreboard players get #sent dreamcraft_ads` (and `#discord`) in the console shows how many
messages went out. The timer counts game ticks. An empty server pauses after 60 seconds (`pause-when-empty-seconds`), so the count
only grows while players are online: one message per 45 minutes of play. Before the first message the console
answers "none is set".

While the empty server is paused, `/reload` loads the files but runs `load.mcfunction` only when the first player
joins. To see the objective right away, restart the server instead (nobody online) or run
`function dreamcraft_ads:load`.

**Test:** `tools/dctest/dcrun.sh chatad -Pscene=chatad -Pdatapack=tools/community-server/dreamcraft-server-ads`
(`ChatAd.java`). A new singleplayer world gets the data pack, and `/reload` must enable it and start the timer.
Then the test checks:

- the message's text and code;
- the link, through Minecraft's "open this link?" screen;
- the hover text;
- the counter `#sent` after two messages;
- the same for the Discord invitation: its own timer half way (27000 ticks), text, link, hover, click, next timer,
  `#discord` (20.12.2026: 23/23 PASS).

For the repetition, the test brings the timer forward to 40 ticks. When it runs out, the message must come again on
its own and start the next 45-minute timer. The test does not fast-forward with `/tick sprint`: with the whole pack
loaded the game ran at only about 6 ticks per second, so 54000 ticks would take two and a half hours.

## `spawn_claim.py` (the spawn as a server claim, from V1.6.12)

The spawn becomes a server claim of Open Parties and Claims: the world spawn (464 110 256) and 48 blocks to each side,
blocks 416..511 x 208..303 = chunks 26..31 x 13..18 (36 chunks). In a server claim players cannot break or place
blocks, open containers or blow anything up. Ops who want to build there switch on `/oclaims server-claim-mode` or
`/oclaims admin-mode`. The server-claim config (`world/serverconfig/openpartiesandclaims-server-claim-config.toml`)
also turns off PvP (`playersByPlayers = false`) and hostile mob spawns (`naturalSpawnHostile = false`) in server
claims; outside them PvP stays on.

`/oclaims` needs a player to run it, also from the console, and that player must be an op (level 2) or have OPAC's
permission node. The claim belongs to the server (id 00000000-0000-0000-0000-000000000000), not to that player.
`anyway` allows a claim far from the player.

- `python3 tools/community-server/spawn_claim.py cea4ac7f claim [OP]` (OP defaults to iwaL, who must be online) sends
  `execute as OP run oclaims server claim 416 208 511 303 anyway` and then checks the protection.
- `... check`: only the check. A 3x3x3 stone cube at y 299..301 above the spawn, TNT in the middle; all 26 stone
  blocks must be left. The cube is only built where all 27 blocks are air (they become `structure_void` first), and it
  is gone again afterwards. The chunk is force-loaded only for the check.
- `... watch`: reads the console log every two minutes until OP joins, then does `claim` (at most 12 hours).
- By hand, from the console: `execute as <op> run oclaims server claim 416 208 511 303 anyway`; OPAC answers in the
  console ("Finished claiming the chunks from (26, 13) to (31, 18) as Server Claim ... Successfully claimed the
  chunk(s)!"). `server unclaim` with the same coordinates frees it again.

A data pack cannot do the claim (tried in V1.6.12 before the release): Minecraft parses functions on a worker thread,
where OPAC's `server` literal does not load ("Failed to load function ... Incorrect argument for command"), and a
function has no op player. Files cannot be put into the world either: the panel's file API writes text only (UTF-8),
and OPAC's claim files are binary NBT.

**Test:** `tools/dctest/dcrun.sh sccon -Pscene=spawnclaim -Pconsole` (`SpawnClaim.java`). It runs exactly these
commands with the server's own command source, as the console does: the 36 chunks are free before and claimed by the
server afterwards while the player is far away, the chunks next to the area stay free, TNT above the spawn leaves 26
of 26 stone blocks, the same blast outside the claim leaves 2 (control), the cubes are gone again, and the unclaim
frees the area.

## `servercore-config.yml` (ServerCore)

ServerCore lowers some settings one step at a time while the server lags, and raises them again when it has room.
Lag means a tick takes more than 40 ms; room means less than 30 ms.

| Setting | Server pack (`config/servercore/config.yml`) | Community server (this file) |
| --- | --- | --- |
| View distance | 6 to 12 | 6 to 16 |
| Simulation distance | 4 to 8 | 4 to 10 |
| Chunk-tick distance | 3 to 8 | 3 to 10 |
| Mob cap | 50 to 100 % | 50 to 100 % |

**Order:** When the server lags, ServerCore first lowers the chunk-tick distance and the mob cap, which players
notice least. Next comes the simulation distance, and the view distance comes last. When the server has room, it
raises them in reverse order.

**Why two files:** The community server has 22 GB and 8 cores. The server pack also has to run on small servers
with 4 to 6 GB.

**Location:** `/config/servercore/config.yml`.

**Important:** Every server pack update overwrites this file with the pack's version. After each update, upload this
file again and restart the server. ServerCore adds every key that is missing, with its comments, when the server
starts.

**Check:** `/servercore status` shows the current values.

## Settings on the server (outside the pack)

These go into `server.properties` and the Chunk Loaders config. Before each change, keep a `.bak-<date>` copy.

- **Spawn protection:** `spawn-protection=16`. Only ops can build in the 33 × 33 blocks around spawn.
- **Chunk Loaders:** in `config/chunkloaders-common.toml`:
  - `maxLoadedChunksPerPlayer=100` per player and world;
  - `inactivityTimeout=4320`: a loader stops after 3 days offline.
- **Random teleport:** `/rtp` up to 10,000 blocks away (`"radius": 10000` in `config/fast-rtp.json`, the pack has 2000;
  `minRadius` 300 stays). Wish of the author, 20.12.2026; `server_update.py` writes it again after every update
  (`SETTINGS`).
- **Ledger keeps 30 days** (`autoPurgeDays = 30` in `config/ledger.toml`; the default -1 never deletes anything and the
  database only grows). Wish of the author, 23.12.2026; also in `SETTINGS`.

## 20.12.2026: Ledger saved nothing, Quest Icons 1.3.11 by hand

- Since 19.12.2026 22:22 UTC Ledger saved nothing (`/lg i` found nothing new): a machine's fake player broke or placed
  a block, Ledger 1.3.25 added it without a name, the database refused the row and Ledger retried that batch for good.
  `ledger status` showed 184,979 actions waiting in memory at 09:38 UTC; they are lost with the restart.
- Fix: Quest Icons 1.3.11 (pack fix `ledger_fake_players`, tested with `tools/dctest/ledger_check.py`: on 9/9, off 5/5).
  The author wanted it on the server at once and no new modpack version yet, with **one** restart: the server fetched
  the jar from the Archive (`dreamcraft/server-hotfix/`, `files/pull`), the switch is on in the server's
  `config/questsicons/pack_options.json`, 1.3.10 went to `/alte-mods-vor-ledger-fix`, the new `/rtp` radius came with
  the same restart (`$SP/p1/deploy_ledger_fix.py`, 30-minute countdown).
- Next modpack update: Quest Icons 1.3.11 goes to CurseForge with it; the pack's `pack_options.json` already has the
  switch on, so the update keeps the fix.
- Result: restart at 10:26:54 UTC (`Database Queue: 196038` before), up after 97 s with Quest Icons 1.3.11. Seven
  seconds after the start the fix named the trigger: the fake player `[QuarryPlus]` of the QuarryPlus quarry, added so
  its actions are saved under that name. Queue 0, no NOT NULL line. The actions from 19.12. 22:22 to 20.12. 10:26 UTC
  are lost (`/lg search after:3h before:2h`: no results); everything before is there.

