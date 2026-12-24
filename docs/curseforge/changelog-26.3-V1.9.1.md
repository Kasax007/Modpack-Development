# Dreamcraft 26.3 V1.9.1

**A small update for servers: it fixes a crash on dedicated servers. Your worlds, your progress and your own settings stay.**

**Players can take their time.** V1.9.0 and V1.9.1 play together on the same server. The fix works on the server, so it is
the server that needs this version.

### Fixes
- **A dedicated server could stop because it was not able to load one class of Nameless Trinkets.** With Quest Icons 1.3.17
  the server loads it just like a single player world does. Single player was never affected.
- **Quest "Bottled Souls":** the text now says how many full Soul Jars the seeds of a creature need. It is four jars of the
  same creature, one Soulium Seed Base and four essences.

### How to update your server
**Your server already runs V1.9.0? Then two files are enough.** Stop the server and take them from the new server pack:
- `mods/QuestIcons-1.3.17+26.3.jar` goes into your `mods` folder. Delete the old `QuestIcons-1.3.16+26.3.jar` there.
- `config/questsicons/pack_options.json` replaces your file with that name. If you changed something in yours, keep it and
  put this line at the top of its list `"pack_fixes"`: `"nameless_trinkets_server": true,`

The corrected quest text is in `config/questsicons/quests/chapters/mystic.snbt`. Copy this file as well if you like, the
fix works without it.

Start the server. In the log, the line `Pack fixes switched on` now also names `nameless_trinkets_server`.

**From an older version:**
1. Stop the server and copy its whole folder somewhere safe. That copy is your way back.
2. Unzip the new server pack into a new, empty folder.
3. Copy these from the old folder into the new one: `world`, `server.properties`, `eula.txt`, `ops.json`,
   `whitelist.json`, `banned-players.json` and `banned-ips.json`.
4. Leave the old `mods`, `config` and `wover-packs` behind. **With only the new `mods` the server does not start: all three
   folders belong together.** If you changed a setting, make the same change in the new file.
5. Start the server. Worlds, claims, homes, inventories and quest progress are all in `world`, so nothing is lost.
6. All players update the modpack to V1.9.0 or V1.9.1. Older versions cannot join.

The README in the server pack has the long version, also for servers with only one folder and for rented servers with a
modpack menu.
