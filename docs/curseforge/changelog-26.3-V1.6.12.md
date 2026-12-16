## Dreamcraft 26.3 V1.6.12 - Spell keys, claims and homes

- **Spells have their own keys.** Spell Hotbar 1 to 4 are now on **X**, **Z**, **Caps Lock** and **Mouse 4** (the
  side button). Before, these slots had no key, so the number keys 1 to 4 cast spells while you held a spell weapon,
  and you could not switch to your other hotbar items. Now the number keys always select hotbar slots.
  - To make room, four keys moved: Toolbar activator X → **.** (period), Effortless Building undo Z → **-** (minus),
    Traveler's Backpack tool cycle Z → **`** (the key left of 1), Xaero's enlarge minimap Z → **[**.
  - Your own key settings are kept. A key only moves if it is still on the old default of the pack and if the new
    key is free. You can change all of them in Options → Controls → Key Binds.
  - On macOS, Caps Lock works like a switch in games: it stays "pressed" until you press it again. Mac players can
    put Spell Hotbar 3 on another key.
- **Claims and parties: Open Parties and Claims.** Claim chunks to protect your builds and chests from other
  players, and found a party with your friends to share them. Press **'** (apostrophe) for the menu; your claims
  show on Xaero's maps. The party screen has no key of its own (G belongs to Woodwalkers): open it from the menu or
  give it a key in Controls.
- **Server: homes and teleports (Essential Commands, server pack only).** /home (3 homes per player), /tpa,
  /tpaccept, /back, /spawn and /warp. A teleport waits 3 seconds and stops if you move or take damage. Shortcuts that
  change survival play stay off (portable crafting table and ender chest, /fly, /heal, /feed, /repair, /suicide, ...).
- "Need a server?" in the multiplayer screen (BisectHosting) now sets up a server with this pack, Dreamcraft 26.3.
  Before, it set up the 1.20.1 pack.
- Mod updates: Quest Icons 1.3.8 (was 1.3.7). New: Open Parties and Claims 0.34.1, Essential Commands 0.42.0 (server
  pack).

Your worlds and quest progress are kept.

### Server
- Server and players should use V1.6.12.
- To update an existing server, take these from the server pack, then restart the server:
  - replace mods/QuestIcons-*.jar with the new one;
  - add mods/open-parties-and-claims-*.jar and mods/essential_commands-*.jar;
  - copy config/EssentialCommands.properties into the server's config folder.
- Ops set the spawn and the warps: /spawn set, /warp set NAME.
