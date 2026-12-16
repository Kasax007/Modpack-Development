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
- **The chisel has a key: , (comma).** Rechiseled 1.3 opens a chisel from anywhere in your inventory or from a
  trinket slot with a key of its own (right click with the chisel in hand still works). Rechiseled puts it on N, where
  voice chat and Tech Reborn's night vision already are, so the pack moves it to **,** (comma). If you change it
  yourself, your key stays.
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
- **Mod updates: 105 mods are up to date**, among them Fabric API, Sodium, Iris, JEI, Farmer's Delight, Traveler's
  Backpack, Waystones, Xaero's maps and all of Moog's structure mods (full list below). Quest Icons 1.3.8 (was 1.3.7).
  New: Open Parties and Claims 0.34.1 and MezzConfig 0.7.4 (the new JEI needs it); on the server only: Essential
  Commands 0.42.0 and ServerCore 1.5.21.

Your worlds and quest progress are kept.

### Server
- Server and players should use V1.6.12.
- To update an existing server, take these from the server pack, then restart the server:
  - replace the whole mods folder with the one from the server pack (105 mods were updated);
  - copy config/EssentialCommands.properties and the folder config/servercore into the server's config folder.
- Ops set the spawn and the warps: /spawn set, /warp set NAME.

### All mod updates
- Accelerated Decay 26.3.0.1 → 26.3.0.2
- Additional Enchanted Miner 26.30.166 → 26.30.176
- Architectury API 22.0.5 → 22.1.7
- Athena 4.7.4 → 4.8.0
- BadOptimizations 2.4.1 → 3.0.2
- Balm 26.3.0.3 → 26.3.0.4
- BCLib 26.302.1 → 26.302.2
- Beautify: Refabricated 3.6.0 → 3.7.5
- BetterEnd 26.302.1 → 26.302.2
- BetterNether 26.302.1 → 26.302.2
- Bobby 5.2.16 → 5.2.17
- BSL Shaders 10.1.8 → 10.1.9
- Carry On 2.12.0 → 2.12.2
- Chat Heads 1.3.2 → 1.3.3
- Chunky 1.5.3 → 1.5.116
- Cloth Config API 26.3.158 → 26.3.172
- Collective 8.73 → 9.1
- Complementary Shaders - Reimagined 5.9.3 → 5.10.1
- Crafting Tweaks 26.3.0.1 → 26.3.0.2
- CreativeCore 2.14.24 → 2.14.25
- Cupboard 4.2 → 4.4.1
- Death Backup 3.7 → 4.0
- Drippy Loading Screen 3.1.6 → 3.2.1
- Dungeons and Taverns 6.1.0 → 6.2.0
- Dynamic FPS 3.11.10 → 3.11.11
- Easy Magic 26.3.0 → 26.3.1
- Easy Shulker Boxes 26.3.3 → 26.3.4
- Ecologics 2.7.2 → 2.7.5
- Enchanting Infuser 26.3.0 → 26.3.1
- Entity Culling 1.11.3 → 1.12.3
- Entity Model Features 3.3.12 → 3.3.16
- Entity Texture Features 7.2.6 → 7.2.10
- Fabric API 0.165.0 → 0.169.4
- Fabric Language Kotlin 1.14.2 → 1.14.4
- Falling Leaves 2.0.8 → 2.0.9
- FallingTree 25 (new build)
- FancyMenu 3.9.14 → 3.11.2
- Farmer's Delight 3.6.30 → 3.6.31
- Farming for Blockheads 26.3.0.1 → 26.3.0.2
- Friends&Foes 5.0.4 → 5.0.8
- Fusion 1.3.16 → 1.3.17
- Healing Campfire 7.1 → 7.2
- ImmediatelyFast 1.17.1 → 1.17.2
- Inventory Profiles Next 2.3.8 → 2.3.9
- Iris Shaders 1.11.7 → 1.12.3
- JamLib 2.3.1 → 2.3.3
- Just Enough Items 31.14.0.72 → 31.25.0.136
- Just Enough Professions 130.0 → 13.0.0
- LambDynamicLights 4.13.0 → 4.13.1
- libIPN 6.9.0 → 6.10.0
- Lithium 0.26.3 → 0.26.6
- Lithostitched 2.0.6 → 2.0.8
- Macaw's Windows 2.4.2 → 2.4.3
- MES - Moog's End Structures 2.1.1 → 2.2.1
- MidnightLib 1.10.0 → 1.10.1
- MMV - Moog's Missing Villages 2.2.0 → 2.3.1
- MNS - Moog's Nether Structures 3.1.1 → 3.2.1
- Mod Menu 21.0.0 → 21.0.3
- Moog's Structure Lib 3.4.2 → 4.1.1
- MoreCulling 1.9.1 → 1.9.2
- Moving Elevators 1.4.12 → 1.4.14
- MSS - Moog's Soaring Structures 2.2.0 → 2.3.1
- Mutant Monsters 26.3.1 → 26.3.3
- MVS - Moog's Voyager Structures 5.1.3 → 5.2.1
- Not Enough Animations 1.12.7 → 1.12.8
- Particle Rain 4.0.2 → 4.0.5
- Player Animation Library 1.2.8 → 1.3.1
- Polymorph+ 1.5.0 → 1.6.0
- Presence Footsteps 1.14.2 → 1.15.0
- Puzzles Lib 26.3.17 → 26.3.19
- Quarry Reborn 1.2.2 → 1.2.3
- Reborn Core 6.2.1 → 6.2.2
- Rechiseled 1.2.6 → 1.3.0
- Reconnectible Chains 2.4.4 → 2.7.0
- Reese's Sodium Options 2.2.5 → 2.2.9
- Repurposed Structures 7.8.4 → 7.8.6
- RightClickHarvest 4.6.2 → 4.7.2
- Scalable Cat's Force 6.0.0 → 7.0.0
- ScalableLux 0.3.0-alpha.0.6 → 0.3.0-alpha.0.7
- Shoulder Surfing Reloaded 5.3.0 → 5.4.0
- Simple Magnets 1.1.12 → 1.1.13
- Simple Voice Chat 2.6.27 → 2.6.28
- Skin Layers 3D 1.11.4 → 1.12.0
- Sodium 0.9.2 → 0.9.4
- Sodium Extra 0.9.5 → 0.9.7
- Sound Physics Remastered 1.5.2 → 1.5.5
- spark 1.10.187 → 1.10.199
- Starter Kit 9.0 → 9.2
- Stoneworks 26.3.1 → 26.3.4
- StrawberryLib r1 → r2
- Structure Essentials 5.1 → 5.2
- Structure Layout Optimizer 1.1.4 → 1.1.5
- Subtle Effects 1.15.1-hotfix.1 → 1.15.3
- SuperMartijn642's Core Lib 1.1.26 → 1.1.28
- Tech Reborn 6.2.1 → 6.2.2
- Tesseract 1.0.39 → 1.0.40
- Traveler's Backpack 11.4.2 → 11.4.8
- Variants&Ventures 1.0.29 → 1.0.31
- Visuality 0.7.15 → 0.8.0
- Waystones 26.3.0.1 → 26.3.0.4
- WorldWeaver 26.302.1 → 26.302.2
- Xaero's Minimap 26.6.2 → 26.6.3
- Xaero's World Map 1.47.2 → 1.47.3
- YetAnotherConfigLib 3.9.7 → 3.9.12
- Zoomify 2.16.3 → 2.17.2
