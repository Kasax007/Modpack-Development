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


nameless_trinkets (22.12.2026): the Shattered Hourglass and the three Awakened Hourglasses of Nameless Trinkets change the
tick rate of the whole server (/tick rate) - the awakened ones for as long as somebody wears them. On a server one player
would speed up, slow down or freeze the game for everybody, so these four trinkets are switched off:
config/nameless_trinkets/<name>.json has isEnable false, the loot chance of the shattered one is 0
(config/nameless_trinkets/trinket_loot_configs/shattered_hourglass.json), and this pack removes their recipes, their
advancements and their place in the tag nameless_trinkets_tag. To bring them back: isEnable true, chance 0.0025 and delete
data/nameless_trinkets here. (26.3 keeps recipes in a registry: a recipe that is switched off needs its "recipe unlocked"
advancement switched off, too, or the world load reports "Unbound values in registry".)


dreamcraft/link_button_module (22.12.2026): RFTools Utility 10.0.5 for Fabric cannot link its Button Module. The mod links it on
sneak + right-click on a Redstone Receiver, but asks the game for that click with doesSneakBypassUse, which only NeoForge knows;
a plain right-click says "Channel set to N!" and writes N into rftoolsutility:redstonechannel_data, where the button never looks.
The advancement (hidden, given and taken back on every such click) runs a function that copies N to the button's own data
(rftoolsutility:module_button_data) and keeps its label and colours. When the mod links the module itself, delete
data/dreamcraft.

c/tags/block/relocation_not_supported (22.12.2026): sneak + right-click with empty hands opens the settings of an RFTools screen,
but the same click makes Carry On pick the screen up. Carry On leaves blocks with this tag alone (its own block list still has
the old id rftools:screen).

moreculling/tags/block/dont_cull (23.12.2026): the mod More Culling hides the side of a block when the block beside it covers that
side. It takes the outline of the neighbour for that. Some blocks have an outline that is larger than their model (trapdoors with
holes, large mushrooms, a baluster, a fireplace): the ground or wall beside them became see-through. With this tag More Culling
always draws the side that touches them. (Our own mods had the same fault and are fixed themselves: Tamacraft 1.3.7, Beach Craft
3.4.16.)

When this pack counts: WorldWeaver loads it on a server from the first start on, in singleplayer from the second time a new world
is opened (tested 22.12.2026).
