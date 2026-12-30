# dctest – client test and film harness for Dreamcraft 26.3

A tiny Fabric mod that runs the whole pack in a client game test (`./gradlew runPack`).
`tools/dc_prepare.py` copies the pack's mods and configs into `build/run/client` first.

## Release check – before every upload (mandatory since V1.6.11)

A player could not craft planks from wood (16.12.2026), and nothing tested crafting before a release. Since then
every Dreamcraft version goes out only after `release_check.py` has passed on the finished zips. Since V1.6.12 it also
covers what the author asked for on 16.12.: crafting, chunk generation, server, singleplayer, a new world, the quest
book, and continuity between versions (nothing a player has may get lost in an update).

1. Upload the new own mods (a plan with `"packs": []`, same state file), then
   `tools/weekly/weekly_upload.py PLAN STATE --dry-run` builds the client zip and the server pack with their real file
   ids: the zips that go out (see `tools/weekly/README.md`).
2. Collect the client jars that go out in one folder (the jars of the last test client plus the new own jars; the
   author's own mods are found by mod id, exactly one jar each).
3. `SP=... python3 tools/dctest/release_check.py --client-zip "<work>/Dreamcraft 26.3 Vx.zip"
   --server-zip "<work>/Dreamcraft 26.3 Vx Server Pack.zip" --jars <folder> --out <dir>` (about 50 minutes, holds the
   build lock). Report: `<dir>/report.md`, exit code 1 on any FAIL. `--only static,world,crafting,cooking,crates,keys,rejoin,server`
   picks parts (a server-only run reuses `<dir>/regdump.json` of an earlier world run).
   The server runs on a Java 25 (`JAVA_HOME` only if it is a 25, else `/opt/jdk25`).
   If the update steps for server owners or the layout of the server pack changed: `update_steps.py OLD_SERVER_PACK.zip
   NEW_SERVER_PACK.zip --out DIR [--warm SERVER_DIR] [--lock FILE]` follows them on a real server, in a new folder and in the
   same folder (about 5 minutes; since V1.8.1).
   If an own mod changed the properties of a block that already exists: `old_server.py --old-server-zip OLD_SERVER_PACK.zip
   --client-zip NEW.zip --jars DIR --registry BASELINE/registry.json.gz --out DIR` (about 10 minutes; since V1.9.0). Many
   players update before their server does. Blocks travel as numbers that count the states of all blocks, and Fabric does
   not compare how many states a block has on both sides: one more property in one block, and every block behind it looks
   like another one, without a message. The test places up to 12 blocks of every mod on the server pack of the last release
   and the new client must see each of them as it is; `--own PLAN.json` adds steps in a new world after leaving the server.
   The other way round (a player with the previous version on the new server) it is the same test with the new server pack,
   the previous client zip and its jars, plus `--mods-json FILE`: the `pack/mods.json` of that version, from
   `git show COMMIT:pack/mods.json`. Needed as soon as mods of other authors changed (since V1.9.2).
4. Only with every check PASS: `weekly_upload.py PLAN STATE --built`, which sends exactly the zips that were checked.
5. After the upload: `release_check.py --promote <dir>` makes this release the one the next check compares with
   (copies `<dir>/baseline` to `$DC_BASELINES/<version>`, default `/home/user/Archive/research/dreamcraft-releases`;
   commit it in the Archive).

### The last release (baseline)

Each check compares against the newest earlier version in `$DC_BASELINES` (or `--baseline DIR`; `--no-baseline` for a
first run). A baseline folder holds what the check of that release wrote:
- `release.json` (`continuity.py facts`): mods of both packs, quest book ids (chapters, quests, tasks, rewards) and
  every id the quests name, hashes of all override and server files;
- `registry.json.gz`: the registry dump of that release's game (`RegDump`, with `-Pnodev` like a player's game);
- `canary.tar.gz`: a small world made by that release's server pack (only the canary region and the world data): one
  of every block of the game at y 300 near x 20000, z 20000 and every item in chests above it (27 a chest), built with
  `setblock … strict` while ticks are frozen, plus the first quest of every chapter marked done for `DcTester`
  (`plant_quest_progress`, the format of `quest_progress.dat`). Its data pack `dc_canary` has a check function made of
  air and NBT tests only, so it loads in any later version.
- `keys.json` and `options.txt`: every key binding of a new installation of that release (`KeyDump`) and the
  `options.txt` it wrote, plus `applied_key_migrations.txt` when Quest Icons moved keys. The next check starts a game
  with this `options.txt` (an update of a player who kept the defaults).

Ids that may disappear on purpose (a removed mod, a reworked quest) go into `continuity_allow.json` with the reason;
ERROR lines that are understood and harmless go into `known_errors.json` with the reason.

### What it checks

- **Release files** (`continuity.py`, seconds): the same version in both zips; client and server pack carry the same
  quest book and the same shared config files; no player files in the client overrides (`options.txt`,
  `servers.dat`, saves, Xaero waypoints, JEI bookmarks, pinned quests, ...: an update would overwrite them) and no
  world or player files in the server pack; client and server pack have the same version of every shared mod;
  the test client runs the Fabric API of the pack (`fabric_version` in `gradle.properties`; a new one needs one build online).
- **Continuity** against the last release: no chapter, quest or task id gone (progress and completion are stored under
  them), no reward id gone (claimed rewards), no mod gone from either pack, no item, block, mob, block entity,
  enchantment, effect, potion, profession, biome, structure or dimension gone. INFO: mods added or updated, changed
  configs, new quests.
- **New world, singleplayer** (`-Pscene=world`, `WorldCheck.java`, `[world]` lines): a world created like from the
  menu (survival, seed `dreamcraft`, the pack's default world type) is created and drawn; the biome sources of the
  overworld, the Nether and the End hold the biomes of Terralith, BetterNether and BetterEnd (`-Pworldgen`), the
  Endless Sea dimension exists; J opens the quest book and the client has every chapter and quest of the release
  files (`-Pqexpect`); a quest completed on the server shows as done; the player is sent to new land in all four
  dimensions (spectator) and the 7×7 chunks around him must be generated and drawn (a screenshot each); the registry
  dump (`-Pdump`) feeds the registry diff and the check that every item, mob, place and advancement the quest book
  names exists; no unknown ERROR in the log.
- **Crafting, singleplayer and on the server pack** (`-Pscene=crafting`, `Crafting.java`, `[craft]` lines): with real
  mouse clicks in the 2×2 inventory grid oak log → 4 planks, 2 planks → 4 sticks, 4 planks → crafting table, shift-click
  crafting; the crafting table opens (Visual Workbench) and makes planks and a wooden pickaxe; a Graveyard bone staff
  after owning a staff (needs the NERB whitelist in `config/nerb-server.json5`); Graveyard charred log → planks →
  sticks and scorched wood → planks (Beach Craft 3.4.13). Singleplayer adds a server-side sweep: every
  `#minecraft:logs` item and every pair of planks must give a result, and every one of the ~10,100 crafting recipes is
  laid into a grid from its own ingredients (shaped recipes by reflection, also non-vanilla classes, or by the layout of
  the recipe book) and must be found and give something.
  "Another recipe wins" (same input) is listed, not failed. An INFO line shows that `/gamerule limited_crafting true`
  makes nothing craftable in this pack (NERB `DISABLED` unlocks no recipe): tell server owners to keep it false.
- **Cooking table** (Cooking for Blockheads) and **loot crates** (Quest Icons, no opening may give nothing).
- **Leave and join again** (`-Pscene=rejoin`, `RejoinCheck.java`, `[rejoin]` lines; since 18.12.2026, after a player
  report: "went to the main menu, joined again and fell through the world"): singleplayer, a new world, save and quit to
  the title screen and open the same world again in the same game (twice), a trip to new land (checked that the player
  really got there), quit there and join again; with `-Pserver=host:port` the same on the server pack (join, disconnect,
  join again), in the release check on the last release's world. After every join the player stands 10 s after the
  world is drawn: on the ground, not more than 2 blocks lower, in a real chunk on the client (not a cached stand-in such
  as Bobby's) and, in singleplayer, a loaded and entity-ticking chunk on the server.
- **Old axolotls** (server, `axolotl_checks` in `release_check.py`): axolotls with the old colour field (`Variant`, a
  number) keep their colour (More Axolotl Variants turned them pink in V1.7.0; the Quest Icons pack fix `axolotl_legacy_variant` keeps it).
- **Languages** (static, `language_checks` in `release_check.py`, since 19.12.2026): every `lang/*.json` of every client
  jar is read the way Minecraft 26.3 reads it (Gson lenient, an object of texts). One broken file of one mod stops the
  whole language: the game then shows raw keys such as `gui.done`, also for vanilla (player report: Korean, Chalk 3.2.0's
  `ko_kr.json` lacks a comma; Debugify 26.3.0.0 breaks Vietnamese). FAIL unless the Quest Icons pack fix
  `lang_skip_broken_files` is on (then the skipped files are listed). In the game: `-Pscene=lang -Plangs=ko_kr,vi_vn`
  (`LangCheck.java`) starts in the language of `options.txt`, switches like the language menu and checks 8 vanilla keys;
  `$SP/maj/tools/lang_scan.py CODE DIR` lists the broken files of one language.
- **Pack fixes** (since V1.7.1): fixes for other mods live in Quest Icons 1.3.9+ and are switched on in
  `config/questsicons/pack_options.json` (`"pack_fixes"`); the server log names the fixes switched on ("Pack fixes
  switched on in ...") and every applied mixin ("Pack fix X is active"). When a switch changes, test it on and off:
  `switch_check.py SERVER_DIR on|off` (log lines, old axolotls, End generation with BetterEnd) and
  `deco_test.py SERVER_DIR realistic` (Decocraft sinks: crash with the switch off, none with it on). Result on
  18.12.2026: on 4/4 active, axolotls keep their colour, no crash; off nothing applied, axolotls lucy, StackOverflowError.
  `farming_market_displays` has nothing to do with NERB 0.6.2 (it keeps the recipe displays itself), so no
  "kept N Market offers" line is expected.
- **Ledger** (server, since 20.12.2026): Ledger 1.3.25 adds a player it does not know without a name, the database
  refuses the row (`NOT NULL constraint failed: players.player_name`), and Ledger retries the same batch for good: it
  saves nothing any more and `/lg i` finds nothing new. The fake players of machines never join, so one block they break
  is enough (community server 19.12.2026, 22:22 UTC). Quest Icons 1.3.11's pack fix `ledger_fake_players` adds such a
  player with its name first. `ledger_check.py SERVER-PACK.zip QUESTICONS.jar DCTEST-SERVER.jar OUT [on|off]` runs the
  server pack with the test-only mod `tools/dctest-server` (`/dctestfake break <pos> <uuid> <name>`, a Fabric fake
  player breaks the block): four fake players (the default `[Minecraft]`, a name longer than the 16-character column, a
  new profile and the same UUID under another name), then `ledger status`, stop, and `ledger.sqlite` is read. Result
  20.12.2026: on 9/9 (all four saved under their names, the known UUID keeps its name, queue 0), off 5/5 (the NOT NULL
  failure, none saved). Ledger also logs `setblock` from the console (source `command`): only `player` rows count.
- **Server crash on closing a container, worldgen log, team choice** (server, since 21.12.2026, Quest Icons 1.3.13):
  `crash1221_check.py BASE_ROOT QUESTICONS.jar DCTEST-SERVER.jar OUT [teams|on|off]` (BASE_ROOT: an unpacked server
  pack; the pack's quests and pack_options.json are copied in). on/off switch `ledger_container_close` and
  `worldgen_read_warnings`: `/dctestfake ledgerclose` closes a chest after Ledger noted 3 paper (plain, data changed in
  place, an unreadable entry), then an overrun village of The Graveyard is located and the chunks around it generated
  (counts the "Detected unsafe terrain read" lines per kind). teams: a server with only Fabric API, Quest Icons and the
  test mod, test players join a quest team with each choice (combine, team, mine, fresh; the owner declines and accepts).
- **Nether portals** (server, since 21.12.2026): Incendium (V1.7.0) makes the Nether 192 high with logical_height 192;
  in worlds from before V1.7.0 the chunks explored then keep the vanilla roof at y 123-127, and a new portal could be
  built on top of it (a player came out on the Nether roof). `wover-packs/dreamcraft-fixes` sets logical_height 128
  (Incendium's dimension type otherwise unchanged). `nether_portal_check.py SERVER-PACK.zip OUT [default|fix]` builds
  such an old roof around Nether 0/0, an Overworld portal and sends a pig through, then counts the portal blocks above
  and below the roof; it also checks Essential Commands' `/repair` (only with `enable_repair=true`) and the vanilla
  repair `item modify ... {type:"minecraft:set_damage",damage:1.0}` (26.3 names modifiers by `type`). Result 21.12.:
  default: the portal on the roof; fix: below it; `/repair [<target_player>]` registered only with the switch.
- **Key bindings** (`-Pscene=keys`, `KeyDump.java`, two short games on the title screen): a new installation (no
  `options.txt`, no journal) and an update (the last release's `options.txt` and journal). The pack's key migrations
  (Quest Icons 1.3.8+, `key_migrations` in `config/questsicons/pack_options.json`) must all have run, the keys they move
  must be where the pack wants them, in the game and in `options.txt`; on the update every other binding keeps its key;
  and no key may get a second binding (outside the F3 combinations) that it did not have in the last release. A new mod
  whose default key collides with an existing one fails here (Open Parties and Claims put "party screen" on G, where
  Woodwalkers transforms: V1.6.12 moves it to "not bound"). A collision that is fine goes into
  `continuity_allow.json` (`"keys": {"key.keyboard.g": "reason"}`). INFO lists all keys with more than one binding.
- **Server pack** (offline mode, port 25598, `pause-when-empty-seconds=0`):
  - start 1 creates its world; start 2 on that world: the pack's data pack `wover-packs/dreamcraft-fixes` is active
    (`/datapack list enabled`), the server loads the whole quest book (its log line against the release files), Chunky
    generates new land (radius 160–192) in the overworld, the Nether, the End and `raft:raftdim` without unknown
    errors, the commands of `server_commands.json` answer `help` (by mod, only mods in the server pack: Essential
    Commands' homes, teleport requests, /back, /spawn and warps are there, its survival shortcuts like /workbench,
    /enderchest, /fly, /heal are off; Open Parties and Claims' /opac, /oparties, /oclaims), and this release's canary
    is built and saved;
  - start 3 on the last release's canary world: it loads, no block of the canary became air and no item left its
    chest, and the test client joins it (`-Pserver`, offline user `DcTester`, op): the join checks that client and
    server have the same WorldWeaver blocks and items (`mixin/NoDebugItemsMixin` turns off the dev-only debug items),
    the server sends the whole quest book, J opens it, the quests marked done in the old world are still done
    (`-Pqkept`), and the crafting scene runs there. Without a last release the client joins start 2's world.
  - No unknown ERROR in any boot log.

Add a check here whenever a bug reaches players: the release check is the list of things that must never break again.

## Options

- `-Pscene=newmods -Pplan=FILE` (`NewMods.java`): steps per mod from a JSON plan: `c` console command with `expect`,
  `p` player command, `tp`, `use`, `attack`, `sneak`, `sneakuse`, `sneakattack` (sneak while breaking, for vein miners),
  `keyname` (a key by its InputConstants name, e.g. `KEY_M`), `screen`, `shot`, `esc`, `w` (wait).
- `-Pscene=boot|smoke|quests|film`: boot only, create a world and look around, open the quest book, or film shots.
- `-Pshots=a,b,c -Pout=DIR`: film shots. Each shot gives portrait frames at 30 fps of game time plus a landscape still.
  See `Film.java`.
- `-Prd=12`: render distance (simulation distance at most 12). Before every shot, `settle()` waits until all chunks
  around the player are loaded and drawn, so nothing loads in on screen.
- `-Pnostills=1`: no landscape stills. With shaders, every window resize costs native memory.
- Film player (TikTok v3): `-Puser=NAME` logs in as NAME (offline profile, also for `-Pscene` other than film;
  `-Puser=DcTester` of the release check stays the game user name), `-Pskin=PNG` (64×64, wide arms) and `-Pcape=PNG`
  dress the player in a local skin and cape.
- Film runs: `-Pposes=FILE` (places DcShots found, see below), `-Pjpg=false` keeps PNG frames, `-Pjpgq=95` JPEG
  quality, `-Pstep=N` draws only every N-th frame (scouts without shaders), `-Psuffix=_b` films a second take next to
  the first, `-Psettlemax=S` caps the settle wait, `-Pcalframes=N` frames of a calibration take.
- `-Pxmx=5G`: heap of the test client. More than 6 GB once got the process killed in the container.
- Quest scene (`-Pscene=quests`):
  - `-Pchapters=all` (or chapter file names): one screenshot per chapter of the quest book, as a click in the chapter
    list shows it. `-Pwin=1920x1080 -Pgui=4,2` sets the window and the GUI scales, one round of screenshots per scale
    (4 is what 1920×1080 gets on "Auto").
  - `-Pquests=<hex ids>`: opens these quests one by one.
  - `-Pvisit=raft:raftdim -Plocate=raft:old_lighthouse,...`: teleports into a dimension, waits for the chunks, takes
    a screenshot and runs `/locate structure` there (the answers are in the log).
  - `-Pdump=FILE`: writes the ids the running pack has (items, mobs, advancements, structures, biomes, dimensions,
    tags) as JSON, logs whether the Dream Star recipes loaded and whether an item with components (a bookmarked
    almanac) parses. `-Precipes=a,b` adds more recipe ids to that check (e.g. the recipes of
    `wover-packs/dreamcraft-fixes`). `tools/qcheck.py --game FILE` checks the quests against the dump.

## Shots

- `Film.java`: the Dreamcraft TikTok (castle, village, magic, mutant, kitchen, tech, raft, shark, nether, end, menu,
  questbook).
- `DcShots.java`: the Dreamcraft TikTok v3 ("The Dream", 41 shots from the first tree to the Dream Star, with the
  player in every picture). `name@rd` in the shot list sets a shot's render distance. Places are searched once on the
  fixed seed `dreamcraft-film` and remembered in the poses file, so the runs with shaders go straight there (failed
  searches are not remembered). `FilmCam` + `mixin/FreeCamMixin`: a free camera on a smoothed path, in world
  coordinates or relative to the player.
- Filming with shaders on the software renderer (`FilmState`, mostly ported from the Beach Craft harness): the world
  and the player stand still while a frame is read back (`HoldWorldMixin`, `HoldPlayerMixin`), per-tick frames are
  not drawn (`NoRenderMixin`), the shader time runs on the film clock (`IrisClockMixin`, no jitter), and Sodium
  builds every pending section of the main and the shadow pass first (`SodiumBuildAllMixin`).
- `BcShots.java`: the Beach Craft review, every feature of the mod. These shots are named `bc_*`, and most of them
  play on a 13×13 raft stage in the raft dimension. `sea()` moves a stage to open sea, because the raft dimension has
  big stone islands.
- `FilmSound` + `mixin/SoundLogMixin`: write `sounds.jsonl` / `shot.json` per shot. Every sound the game starts is
  logged with its position, so the video can be mixed from the real game sounds.

## Pitfalls (26.3)

- A fresh container has no EGL: install `libegl1 libegl-mesa0` (apt). Without EGL the game finds no GLX visual on
  Xvfb ("Couldn't find matching GLX visual") and the test hangs until its timeout. `dcrun.sh` forces EGL.
- Without the build cache of `tools/dc_prepare.py` (`$SP/packdb.json`): install the pack with
  `tools/prodtest/cf_install.py <client file id>` and fill the run dir with
  `python3 prepare_from_instance.py ../prodtest/instance [own jars...]`.

- `mixin/ScreenshotLeakMixin` fixes a native memory leak. The Fabric game test API (6.0.11) never closes the
  screenshot `NativeImage`, which costs 8 MB per frame, so a long run got OOM-killed.
- 26.3 uses SDL, where mouse button 1 is the left button. Clicks therefore go through the key mappings, e.g.
  `pressKey(o -> o.keyUse)`, never `pressMouse(1)`.
- The integrated server ticks in real time while a frame takes 0.5–2 s to render. Server-side processes run ahead of
  the film clock.
- `KeyFix` fills key bindings that are registered late, so the game test's option reset does not crash.
- The game test snapshots the options when they load and resets the game to them before the test. Keys a mod moves
  while the client starts (Quest Icons' key migrations) would be moved back in the game while `options.txt` keeps
  them, so `KeyFix` takes the keys into the snapshot after every `CLIENT_STARTED` listener.
- Key codes in a mod's bytecode are SDL scancodes, not GLFW codes (`new KeyMapping(name, 8, …)` is E, the vanilla
  inventory key). Read default keys from the game (`KeyMapping.getDefaultKey()`, the key dump).
- Film shots (TikTok v3): actions in a take run at game ticks (20 per s), frames at 30 per s, so an action meant for
  frame 90 belongs at tick 60. In portrait with FOV 80 the half width of the picture is only about 25°: a camera more
  than about 0.35 × its distance to the side loses the player. Right after a teleport the server has not loaded the
  chunks around yet and `level.getHeight` reads the bottom of the world there: search after `ready()` or load the
  chunks first. `vantage()` ignores leaves, not logs, and can put the player on a trunk inside a crown (`clearing()`
  finds open ground). Mobs for a shot are summoned after `ready()` with `NoAI`, else they wander off while it settles.

## Quest check and checklist tests (added 4.11.2026, first full run still to do)

- `-Pscene=qrun -Pplan=FILE -Pout=DIR [-Pqonly=chapter,chapter:key] [-Pdata=FILE]`: `QuestRun` works through all
  quests of `tools/qrun_plan.py` in dependency order and fulfils every task like a player (items, kills by the player,
  located structures/biomes/dimensions visited, creatures looked at, checkmarks and hand-ins through the book's own
  network action), waits for Quest Icons to complete the quest and claims the rewards. Report `DIR/qrun_report.json`,
  `[qrun]` lines in the log. `-Pdata` (`DataDump`) writes the final loot tables (with what mods add in code) and the
  natural spawns per biome.
- `-Pscene=market`: places a Farming for Blockheads market, opens it with the use key and logs what the client
  menu received (recipes, filtered recipes, categories) and how many market recipes and displays the server has.
- `-Pscene=spellkeys [-Pchecks=survey|cast|book]`: `SpellKeys` checks Spell Engine against the hotbar keys (Discord
  question 15.12.2026: the number keys cast weapon abilities instead of switching slots). A dagger with a shield or
  bread in the off hand and a fire staff with a spell book of three spells, each with the defaults, with own keys for
  "Spell Hotbar Slot 1-9", with the fallback set to NONE and with "Bypass Spell Hotbar" (Left Alt) held. Screenshots
  of Controls > Key Binds searched for "spell hotbar". `survey` lists the spell hotbar of every item. `cast` holds the
  keys for 4 ticks like a player's tap (pressKey releases in the same tick, Spell Engine never sees it) and counts
  `spell_engine:spell_projectile` entities: right click, key 1, X, Mouse 4, the mouse wheel and Left Alt (opens the
  Effortless Building radial menu), plus who else uses Left Alt, X, Z, Caps Lock, Mouse 4/5. `book`: spell book in the
  off hand vs. the Trinkets slot `spell/book`, with an inventory screenshot. Cooldowns are cleared with
  `SpellCooldownManager.reset(null)` (removing the spell ids leaves the group cooldown `group:weapon`). `[spellkeys]`
  lines.
- `-Pscene=spawnclaim`: `SpawnClaim` checks the spawn claim for the community server with Open Parties and Claims.
  Since V1.6.12 the pack has OPAC; for an older run dir, copy the OPAC jar into `mods/` for the run.
  - It logs every `/oclaims` form an op can use (186 in OPAC 0.34.1).
  - Like an op in the game it runs `/oclaims server claim ~-40 ~-40 ~40 ~40` and `/oclaims server unclaim …`, then
    `/oclaims server-claim-mode`, `/oclaims claim …` and `/oclaims server-claim-mode` again.
  - It reads the claims back through OPAC's API: 36 chunks, owner `00000000-…` (the server).
  - TNT inside the claim must break nothing, while the same blast outside does.
  - `[spawnclaim]` lines. Inside the claim an op in the default mode gets "You are not allowed to interact with this
    block"; that line is only logged.
  - `-Pconsole`: instead the commands the community server's console sends
    (`tools/community-server/spawn_claim.py`), with the server's own command source: the spawn area claim for the
    server while the player is far away, the TNT check above the spawn (inside the claim and, as a control, outside),
    the unclaim. The console's answers are logged as `console>` lines.
- `-Pscene=bccheck -Pout=DIR [-Pchecks=deck,hammock,compressor,sounds,boss,structures,trench,pets,dreamstar]`:
  `BcCheck` runs the Beach Craft / Dreamcraft checklist tests (raft deck carrying in turns, hammock, compressor crank,
  Leviathan fight in survival, trench mobs, natural structures, Tamagotchi pet homes, Dream Star, sounds).
  Report `DIR/bccheck_report.json`.
- `dcrun.sh NAME [-P...]`: one run (Xvfb `:${DC_DISPLAY:-96}`, output in `$DC_OUT` or `$SP/dcrun`);
  `DC_TIMEOUT=5400` for the long quest run. `-Puser=NAME` sets the player name, `-Pserver=HOST:PORT` makes the scene
  join that server instead of creating a world (scenes that support it: `crafting`).
- Static part: `tools/qsource.py` (survival source of every quest item from all pack jars).
- Upgrade test: `tools/prodtest/mk121.py` makes a V1.2.1 copy of the installed V1.3 instance (hard links).
