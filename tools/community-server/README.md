# Dreamcraft Community Server: extra files

Files for the Dreamcraft Community Server on Bisect Hosting. They are not part of the server pack.
`tools/bisecthosting.py` talks to the panel: `log` reads the console and `push` uploads a folder.

## `dreamcraft-server-ads/` (data pack)

Every 45 minutes the server writes one chat line:

> Want your own server? Use my code KASAX007 for 25% off your first month

The link opens Bisect Hosting's order page with Dreamcraft 26.3 already selected. It also carries the partner id, so
the order counts for us.

- `load.mcfunction` schedules the first message and creates the scoreboard objective `dreamcraft_ads`.
- `announce.mcfunction` prints the message, schedules the next one 54000 ticks later and adds 1 to `#sent`.

**Location:** `/world/datapacks/dreamcraft-server-ads`. A restart or `/reload` turns it on. Afterwards
`datapack list enabled` must show `file/dreamcraft-server-ads`.

**Check on the server:** `scoreboard players get #sent dreamcraft_ads` in the console shows how many messages went
out. The timer counts game ticks. An empty server pauses after 60 seconds (`pause-when-empty-seconds`), so the count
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
- the counter `#sent` after two messages.

For the repetition, the test brings the timer forward to 40 ticks. When it runs out, the message must come again on
its own and start the next 45-minute timer. The test does not fast-forward with `/tick sprint`: with the whole pack
loaded the game ran at only about 6 ticks per second, so 54000 ticks would take two and a half hours.

## `dreamcraft-spawn-claim/` (data pack, from V1.6.12)

The spawn becomes a server claim of Open Parties and Claims: the world spawn (464 110 256) and 48 blocks to each side,
blocks 416..511 x 208..303 = chunks 26..31 x 13..18 (36 chunks). In a server claim players cannot break or place
blocks, open containers or blow anything up. Ops who want to build there switch on `/oclaims server-claim-mode` or
`/oclaims admin-mode`.

- `/oclaims` needs a player to run it, also from the console ("A player is required"). So the data pack waits:
  `tick.mcfunction` calls `claim.mcfunction` as soon as a player is online. It runs
  `execute as @a[limit=1] run oclaims server claim 416 208 511 303 anyway` once. The claim belongs to the server
  (id 00000000-0000-0000-0000-000000000000), not to that player. `anyway` allows a claim far from the player.
- Functions run with op level 2 (`function-permission-level`), which is what `/oclaims server ...` needs.
- **Check on the server:** `scoreboard players get #claimed dreamcraft_spawn` is 1 once the claim was made. For a new
  claim (other spawn, bigger area) edit `claim.mcfunction`, run `/reload` and set
  `scoreboard players set #claimed dreamcraft_spawn 0`.
- **By hand (console, while any player is online):**
  `execute as <player> run oclaims server claim 416 208 511 303 anyway`; `server unclaim` frees it again.

**Location:** `/world/datapacks/dreamcraft-spawn-claim`. Only with OPAC on the server (V1.6.12 and later): without the
mod the functions do not load.

**Test:** `tools/dctest/dcrun.sh scpack -Pscene=spawnclaim -Pdatapack=$PWD/tools/community-server/dreamcraft-spawn-claim`
(`SpawnClaim.java`, the test client needs OPAC). A new world gets the data pack and `/reload`. Checks: the 36 chunks
are free before and claimed by the server afterwards, although the player is far away; the chunks next to the area
stay free; `#claimed` is 1; after an unclaim the data pack does not claim again (it runs once).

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
