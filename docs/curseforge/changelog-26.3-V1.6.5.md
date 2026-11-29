## Dreamcraft 26.3 V1.6.5 - The End loads again

- **Fixed: chunks in the End that stopped loading.** Smooth Chunk Save, a server performance mod in the pack, did not
  save chunks that were only partly generated. Such chunks were generated a second time next to finished chunks, and
  Minecraft does not let world generation change a finished chunk. A BetterEnd tree (Lucernia or Tenanea) then tried
  to remove the same loose fur block forever: the chunks around it never loaded, teleports into the End could hang,
  the game could crash and the server could not stop.
  - The pack now lets Smooth Chunk Save store partly generated chunks again (config/smoothchunk.json).
  - Beach Craft 3.4.7 keeps BetterEnd trees from getting stuck. This also covers worlds that already have such chunks.
- **Fixed: "Detected unsafe terrain read during worldgen ... betterend:surface_vent" errors in the log.** BetterEnd
  placed the hydrothermal vents of the Sulphur Springs up to two chunks away from where they were generated. A small
  data pack in the new wover-packs folder keeps them close. There are as many vents as before.
- Mod update: Quest Icons 1.3.4, Beach Craft 3.4.7 and Tamacraft 1.3.4 (bug fixes).

Your worlds and quest progress are kept.

### Server
- The server pack contains all fixes. Server and players should use V1.6.5.
- To update an existing server: replace mods/QuestIcons-*.jar, mods/raft-*.jar and mods/tamacraft-*.jar, and copy
  config/smoothchunk.json and the folder wover-packs (it goes next to the mods folder) from the server pack. Then
  restart the server.
