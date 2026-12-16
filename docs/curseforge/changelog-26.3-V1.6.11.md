## Dreamcraft 26.3 V1.6.11 - Crafting fixes

- **Burnt wood makes planks (Beach Craft 3.4.13).** The charred and scorched logs and wood of The Graveyard (burnt
  trees, ruined houses, gallows) had no recipe, so the crafting grid stayed empty when you put them in. Now one log or
  wood gives 4 planks, and these planks work like all other planks: sticks, crafting table, chests and tools.
- **Bone staffs can be crafted.** The Graveyard unlocks its five bone staff recipes once you own a staff, and only
  lets you craft a staff whose recipe is unlocked. In this pack these recipes never unlocked, so no staff could be
  crafted. Now they unlock as The Graveyard intends.
- Crafting is now tested before every release, in singleplayer and on a server: the 2x2 grid in the inventory and the
  crafting table (logs to planks, sticks, crafting table, tools, shift-click), and every one of the more than 10,000
  crafting recipes in the pack.
- Mod update: Beach Craft 3.4.13 (was 3.4.12).

Your worlds and quest progress are kept.

### Server
- Both fixes work on the server side, so a server must update too. Server and players should use V1.6.11.
- To update an existing server, take these from the server pack, then restart the server:
  - replace mods/raft-*.jar with the new one;
  - copy config/nerb-server.json5 into the server's config folder (it replaces the old file).
