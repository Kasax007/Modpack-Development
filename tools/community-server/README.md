# Dreamcraft Community Server: extra files

Files for the Dreamcraft Community Server on Bisect Hosting. They are not part of the server pack.
`tools/bisecthosting.py` talks to the panel: `log` reads the console and `push` uploads a folder.

## `dreamcraft-server-ads/` (data pack)

Every 45 minutes the server writes one chat line:

> Want your own server? Use my code KASAX007 for 25% off your first month

The link opens Bisect Hosting's order page with Dreamcraft 26.3 already selected. It also carries the partner id, so
the order counts for us.

- `load.mcfunction` schedules the first message.
- `announce.mcfunction` prints the message and schedules the next one, 54000 ticks later.

**Location:** `/world/datapacks/dreamcraft-server-ads`. A restart or `/reload` turns it on. Afterwards
`datapack list enabled` must show `file/dreamcraft-server-ads`.

**Test:** `tools/dctest/dcrun.sh chatad -Pscene=chatad -Pdatapack=tools/community-server/dreamcraft-server-ads`
(`ChatAd.java`). A new singleplayer world gets the data pack, and `/reload` must enable it and start the timer.
Then the test checks:

- the message's text and code;
- the link, through Minecraft's "open this link?" screen;
- the hover text.

For the repetition, the test brings the timer forward to 40 ticks. When it runs out, the message must come again on
its own and start the next 45-minute timer. The test does not fast-forward with `/tick sprint`: with the whole pack
loaded the game ran at only about 6 ticks per second, so 54000 ticks would take two and a half hours.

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
