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
- **The Dreamcraft Community Server is in your server list.** Open Multiplayer: it is at the top. It is added once;
  your own servers stay as they are, and if you delete it, it does not come back.
- "Need a server?" in the multiplayer screen (BisectHosting) now sets up a server with this pack, Dreamcraft 26.3.
  Before, it set up the 1.20.1 pack.
- **Server: smoother with many players (ServerCore, server pack only).** When the server gets busy, it lowers the view
  and simulation distance for a while and raises them again when it runs smoothly: view distance 6 to 12,
  simulation distance 4 to 8. Server owners can change these ranges in config/servercore/config.yml.
- Mod updates: Quest Icons 1.3.8 (was 1.3.7). New: Open Parties and Claims 0.34.1; on the server only: Essential
  Commands 0.42.0 and ServerCore 1.5.21.

Your worlds and quest progress are kept.

### Server
- Server and players should use V1.6.12.
- To update an existing server, take these from the server pack, then restart the server:
  - replace mods/QuestIcons-*.jar with the new one;
  - add mods/open-parties-and-claims-*.jar, mods/essential_commands-*.jar and mods/servercore-*.jar;
  - copy config/EssentialCommands.properties and the folder config/servercore into the server's config folder.
- Ops set the spawn and the warps: /spawn set, /warp set NAME.
