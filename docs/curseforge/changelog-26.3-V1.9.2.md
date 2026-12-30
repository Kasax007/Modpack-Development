# Dreamcraft 26.3 V1.9.2

**Diagonal glass looks right again, there is a recipe for an endless drawer, and servers get two fixes. Your worlds, your
progress and your own settings stay.**

**Players can take their time.** V1.9.0, V1.9.1 and V1.9.2 play together on the same server. The glass fix works in each
player's own game. The fixes for tanks and storages and the new recipe work on the server.

### Fixes
- **Connected glass in diagonal walls:** clear, borderless and scratched connected glass panes, plain or coloured, showed a
  frame around every single block as soon as a wall ran diagonally, and the straight panes next to it lost their connection
  too. Now the whole wall is one sheet of glass again, also around the corner, and coloured glass looks as even at diagonal
  corners and crossings as at straight ones.
- **Connected Glass 1.1.15** (with Fusion 1.3.20 and SuperMartijn642's Core Lib 1.1.30): panes have their side borders next to
  other blocks, rain and snow no longer fall through them, and coloured and tinted glass shows up on maps. **Please note:**
  connected glass now drops only with Silk Touch, just like the glass of the base game. Tinted glass always drops, as before.
- **Tech Reborn tanks keep their level:** what a pipe or a Tesseract put into a tank was not always saved and could be missing
  after a restart. Now it is always saved.
- **RFTools goes through storages with less work** and answers faster.
- **Quest "Let the Machines Dig":** the text now says that the quarry clears water and lava by itself, that it digs nothing
  inside claimed chunks, and what the Chunk Destroyer is good for.

### New
- **An endless drawer you can craft:** the Creative Storage Upgrade takes the limit off a drawer of Storage Drawers, and now it
  has a recipe. Put a Nether Star in the middle, an Ender Chest on each side of it and a Storage Upgrade (VII) in each corner.
  The new optional quest "A Drawer Without a Bottom" explains it.

### How to update your server
**Your server already runs V1.9.1? Then a few files are enough.** Stop the server and take them from the new server pack:
- Into your `mods` folder: `QuestIcons-1.3.18+26.3.jar`, `connectedglass-1.1.15-fabric-mc26.3.jar`,
  `fusion-1.3.20-fabric-mc26.3.jar` and `supermartijn642corelib-1.1.30-fabric-mc26.3.jar`. Delete the old files of the same
  four mods there: `QuestIcons-1.3.17+26.3.jar`, `connectedglass-1.1.14a-fabric-mc26.3.jar`,
  `fusion-1.3.18-fabric-mc26.3.jar` and `supermartijn642corelib-1.1.29-fabric-mc26.3.jar`.
- `config/questsicons/pack_options.json` replaces your file with that name. If you changed something in yours, keep it and
  put this line at the top of its list `"pack_fixes"`: `"techreborn_tank_saved": true, "mcjtylib_item_views": true,` and this
  line right above `"pack_fixes"`: `"pack_recipes": { "infinite_drawer_upgrade": true },`
- `qol.snbt` and `industry.snbt` in `config/questsicons/quests/chapters` replace your files with these names. They bring the new
  quest and the corrected text.
- `config/bcc-common.json` replaces your file with that name. It holds the version that players see in their server list.

Start the server. In the log, the line `Pack fixes switched on` now also names `techreborn_tank_saved` and
`mcjtylib_item_views`.

**From an older version:**
1. Stop the server and copy its whole folder somewhere safe. That copy is your way back.
2. Unzip the new server pack into a new, empty folder.
3. Copy these from the old folder into the new one: `world`, `server.properties`, `eula.txt`, `ops.json`,
   `whitelist.json`, `banned-players.json` and `banned-ips.json`.
4. Leave the old `mods`, `config` and `wover-packs` behind. **With only the new `mods` the server does not start: all three
   folders belong together.** If you changed a setting, make the same change in the new file.
5. Start the server. Worlds, claims, homes, inventories and quest progress are all in `world`, so nothing is lost.
6. All players update the modpack to V1.9.0, V1.9.1 or V1.9.2. Older versions cannot join.

The README in the server pack has the long version, also for servers with only one folder and for rented servers with a
modpack menu.
