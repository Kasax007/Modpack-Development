Dreamcraft fixes (loaded by WorldWeaver from the wover-packs folder as a data pack for every world).

betterend:surface_vent (Sulphur Springs): BetterEnd's feature already picks a random spot in the chunk
(origin + 0..15 blocks) and spreads 15-30 vents about two blocks around it. Its placed feature added
minecraft:in_square on top, so the vents could reach two chunks away, outside the area a feature may
touch. Minecraft 26.3 logs every such read as an error: "Detected unsafe terrain read during worldgen
... currently generating: betterend:surface_vent". Without in_square the vents stay within one chunk
of their origin and the errors are gone. The vents are as frequent as before.

(The End chunks that stopped loading had another cause: Smooth Chunk Save did not save partly generated
chunks, and a BetterEnd tree generated again next to finished chunks never finished. Fixed by
config/smoothchunk.json, disableProtoSave false, and Beach Craft 3.4.7.)

Note: WorldWeaver adds the packs of this folder when a world is loaded from disk, as on every server start. A newly
created singleplayer world runs its first session without them (tested with V1.6.8). Content that must work at once
belongs in a mod: the Naturalist fur and teeth recipes of Dreamcraft V1.6.8 are in Beach Craft 3.4.11.

minecraft:dimension_type/the_nether (21.12.2026): Incendium (since Dreamcraft V1.7.0) makes the Nether 192 blocks high,
with its roof at y 186-191, and sets logical_height 192, so a new portal may be placed up to y 187. Worlds started
before V1.7.0 still have the vanilla Nether in the chunks explored then, with the roof at y 123-127: there the space
on top of that old roof counted as a place for a new portal, and players came out on the Nether roof (community
server, 20.12.2026). This file is Incendium 5.5.4's dimension type with logical_height 128: new portals are built
below y 128 again (tools/dctest/nether_portal_check.py: without it the portal stood on the old roof, with it below).
Incendium's terrain above y 128 stays as it is. When Incendium changes its dimension type, update this copy.

