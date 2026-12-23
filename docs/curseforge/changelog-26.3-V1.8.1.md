# Dreamcraft 26.3 V1.8.1

**Bounce, sling and never go hungry: three new items from Beach Craft, plus fixes for servers, pets and jukeboxes. Your
worlds, your progress and your own settings stay.**

**Everyone on a server needs this version**, because Beach Craft adds new items.

### Beach Craft 3.4.16
- **Slime Boots:** no fall damage. You bounce instead, a little lower every time. Sneak to land softly.
- **Slime Slingshot:** aim at the ground, pull it like a bow, let go, and off you fly. The boots take care of the landing.
- **Infinite Steak:** eat it, and 20 seconds later it has grown back. It is made for the late game: it takes scales and a
  heart from the Leviathan.
- Three new quests show how to get them (Island Life and The Endless Sea).

### Fixes
- **Tamacraft 1.3.7:** the block under a Dragon Nest, Pet House or Bouncy Mushroom and the wall behind a Pet Portrait no
  longer lose their texture. The same goes for the wall behind a Ship Wheel from Beach Craft.
- The same fault is gone for 26 blocks from other mods, most of them trapdoors from BetterNether and Macaw's Trapdoors.
- Dying and respawning near a jukebox that stands close to a chest no longer throws you out with "Network Protocol
  Error".
- The Dreamcraft Community Server no longer shows up twice in the server list if you had already added it under its other
  address.
- On servers, flying in the field of an RFTools Environmental Controller no longer stops every few seconds.

### For servers
- **A quarry that gets its power from Tech Reborn cables through a Tesseract could stop the whole server, again and
  again.** Fixed.
- Running Tech Reborn machines cost far less server time: 1.7 to 2.8 ms less per machine in our tests.
- The log no longer fills up with "Player ability minecraft:mayfly was updated externally".

### How to update your server
1. Stop the server and copy its whole folder somewhere safe. That copy is your way back.
2. Unzip the new server pack into a new, empty folder.
3. Copy these from the old folder into the new one: `world`, `server.properties`, `eula.txt`, `ops.json`,
   `whitelist.json`, `banned-players.json` and `banned-ips.json`.
4. Leave the old `mods`, `config` and `wover-packs` behind. If you changed a setting, make the same change in the new file.
5. Start the server. Worlds, claims, homes, inventories and quest progress are all in `world`, so nothing is lost.
6. All players update the modpack to the same version.

The README in the server pack has the long version, also for servers with only one folder and for rented servers with a
modpack menu.
