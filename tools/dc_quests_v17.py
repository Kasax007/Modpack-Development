# Dreamcraft 1.7 (major update, December 2026): the new side path Croptopia and new quests in the existing chapters.
# Executed inside dc_quests.py (shares its names). New quests sit in free rows below or above the old ones, so no
# old quest moves. Every quest key is new; the End chapter's first quest keeps its key (see dc_quests.py).
CH = {chapter.key: chapter for chapter in B.chapters}
_OLD = {k: {q['_key'] for q in c.quests} for k, c in CH.items()}  # quests before 1.7

# =====================================================================================================
# Side path - Croptopia (author 17.12.2026: "Croptopia, das braucht auch unbedingt eigenes Chapter")
cr = B.chapter('croptopia', '&aCroptopia', 'croptopia:tomato',
               ['&7Fifty crops, twenty-seven fruit trees and four hundred recipes.'], PATHS, 'circle')
cr.quest('start', '&aCroptopia', 0, 0, [
    TIP + '&eCroptopia&7 grows a whole market in your fields: tomatoes, rice, coffee, vanilla, olives, pineapples and many more.',
    TIP + 'Break tall grass to find its &eseeds&7. Every biome has its own crops - plains, forests, jungles, deserts, savannas and swamps.',
    '',
    TIP + 'Find any Croptopia seed.'],
    [item('#croptopia:advancements_seeds')], [rxp(30), give('minecraft:bone_meal', 16)],
    icon='croptopia:tomato', deps=['kitchen:start'], shape='star', size=1.3)
cr.quest('seeds', 'Seed Collector', 2, -2, [
    TIP + 'Collect seeds from different places. The more biomes you visit, the more crops you can plant.',
    TIP + 'Look up any seed in JEI (&eU&7) to see where it grows and what it makes.'],
    [item('#croptopia:advancements_seeds', 16)], [give('minecraft:bone_meal', 32)], deps=['start'])
cr.quest('harvest', 'First Harvest', 4, -2, [
    TIP + 'Plant your seeds on farmland and harvest the crops. &eRightClickHarvest&7 is installed: right-click a ripe crop to harvest it and replant it in one go.'],
    [item('#c:crops', 32)], [give('farmingforblockheads:green_fertilizer', 4)], deps=['seeds'])
cr.quest('trees', 'Fruit Trees', 2, 2, [
    TIP + 'Fruit trees grow wild in many biomes: apples, bananas, oranges, cherries, lemons, mangoes and more.',
    TIP + 'Their leaves drop &esaplings&7. Plant one and pick the fruit with a right-click when it is ripe - the tree keeps growing new fruit.'],
    [item('#croptopia:advancements_saplings')], [give('minecraft:bone_meal', 16)], deps=['start'])
cr.quest('fruit', 'A Basket of Fruit', 4, 2, [
    TIP + 'Pick fruit from your trees.'],
    [item('#c:fruits', 16)], [crate('common')], deps=['trees'])
cr.quest('knife', 'Kitchen Knife', 6, -3, [
    TIP + 'Most Croptopia recipes need a &eKnife&7. It stays in the crafting grid and loses a little durability each time.'],
    [item('croptopia:knife')], [give('croptopia:salt', 4)], deps=['harvest'])
cr.quest('pot', 'Pots and Pans', 6, -1, [
    TIP + 'The &eCooking Pot&7 and the &eFrying Pan&7 are crafting tools like the knife: put them into the grid together with the ingredients.'],
    [item('croptopia:cooking_pot'), item('croptopia:frying_pan')], [rxp(50)], deps=['harvest'])
cr.quest('press', 'The Food Press', 6, 1, [
    TIP + 'A &eFood Press&7 squeezes fruit into &ejuice&7 and makes jam, oil and more.',
    '',
    TIP + 'Press any juice.'],
    [item('croptopia:food_press'), item('#c:juices')], [give('minecraft:glass_bottle', 16)], deps=['fruit'])
cr.quest('mortar', 'Mortar and Pestle', 6, 3, [
    TIP + 'Grind grain into &eFlour&7 with the &eMortar and Pestle&7. Flour and water make dough.'],
    [item('croptopia:mortar_and_pestle'), item('croptopia:flour', 4)], [give('minecraft:wheat', 32)], deps=['fruit'])
cr.quest('jam', 'Spread It Thick', 8, 2, [
    TIP + 'Boil berries or fruit with sugar into &ejam&7. Toast with jam is one of the quickest breakfasts there is.'],
    [item('#c:jams')], [give('minecraft:sugar', 16)], deps=['press'], optional=True)
cr.quest('pizza', 'Pizza Night', 8, 4, [
    TIP + 'Dough, tomatoes and cheese: bake a &ePizza&7. JEI shows every topping.'],
    [item('croptopia:pizza')], [crate('common')], deps=['mortar'])
cr.quest('burger', 'The Cheeseburger', 8, -2, [
    TIP + 'Bread, beef, lettuce, tomato and cheese. The &eCheeseburger&7 is one of the most filling meals of the Dream.'],
    [item('croptopia:cheeseburger')], [crate('common')], deps=['knife', 'pot'])
cr.quest('sushi', 'Sushi Bar', 10, -3, [
    TIP + 'Rice, seaweed and raw fish make &eSushi&7. Rice grows in water.'],
    [item('croptopia:sushi')], [give('minecraft:cod', 8)], deps=['burger'], optional=True)
cr.quest('coffee', 'Coffee or Tea?', 10, -1, [
    TIP + 'Coffee beans grow in jungles, tea leaves in forests. Brew a &eCoffee&7 or a &eTea&7.'],
    [item('croptopia:coffee')], [give('minecraft:sugar', 8)], deps=['burger'], optional=True)
cr.quest('dessert', 'Ice Cream', 10, 3, [
    TIP + 'Vanilla grows in jungles. &eVanilla Ice Cream&7 is the sweetest reward for a long day in the fields.'],
    [item('croptopia:vanilla_ice_cream')], [rxp(80)], deps=['pizza', 'jam'], any_dep=True, optional=True)
cr.quest('collector', '&aMaster Farmer', 12, 0, [
    TIP + 'The big one: gather &eevery&7 Croptopia crop. Croptopia\'s own advancements show which ones are still missing.'],
    [adv('croptopia:gather_all', 'Gather every Croptopia crop', icon='croptopia:tomato')], [crate('epic'), rxp(500)],
    deps=['burger', 'pizza'], shape='star', size=1.4, icon='questsicons:quest_crown', optional=True)

# =====================================================================================================
# Chapter 7 - the End Remastered eyes (author 17.12.2026: End Remastered, "da kann es sein, dass wir eine Quest
# bräuchten"). The portal needs 12 *different* eyes ("The eye has already been placed" for a second one of a kind).
EYES = [  # key, where to find it (End Remastered 6.2.2 loot tables and recipes)
    ('old_eye', 'Old Eye', 'in &edesert pyramid&7 chests'),
    ('nether_eye', 'Nether Eye', 'in &eNether fortress&7 chests'),
    ('cold_eye', 'Cold Eye', 'in &eigloo&7 chests (the basement)'),
    ('rogue_eye', 'Rogue Eye', 'in &ejungle temple&7 chests'),
    ('black_eye', 'Black Eye', 'in &eburied treasure&7'),
    ('magical_eye', 'Magical Eye', 'from &eEvokers&7 (woodland mansions and raids)'),
    ('lost_eye', 'Lost Eye', 'in &eabandoned mineshaft&7 chests'),
    ('corrupted_eye', 'Corrupted Eye', 'in &epillager outpost&7 chests'),
    ('wither_eye', 'Wither Eye', 'from the &eWither&7'),
    ('guardian_eye', 'Guardian Eye', 'from an &eElder Guardian&7 (ocean monuments)'),
    ('witch_eye', 'Witch Eye', 'crafted from a &eWitch Pupil&7 that witches drop'),
    ('cursed_eye', 'Cursed Eye', 'in &ebastion treasure&7 chests'),
    ('exotic_eye', 'Exotic Eye', 'crafted from treasures of the sea (JEI shows the recipe)'),
    ('evil_eye', 'Evil Eye', 'bought from a &emaster Cleric&7'),
    ('undead_eye', 'Undead Eye', 'crafted from an &eUndead Soul&7 that skeleton horses drop'),
    ('cryptic_eye', 'Cryptic Eye', 'a rare surprise when you &eenchant&7 something'),
]
for i, (key, name, where) in enumerate(EYES):
    CH['end'].quest(key, name, i % 8 * 1.6, 5.6 + i // 8 * 1.6, [
        TIP + f'The {name} is found {where}.',
        TIP + 'Each frame of the portal takes a different kind of eye: twelve kinds open the End.'],
        [adv(f'endrem:main/{key}', f'Get a {name}', icon=f'endrem:{key}')], [rxp(60)],
        icon=f'endrem:{key}', deps=['eyes'], optional=True, hide_lines=True)

# =====================================================================================================
# Chapter 2 - a mining dimension (Minion's Mining Dimension; JAMD could not be used, see the release notes)
# 22.12.2026 (author: "erklaere bitte die Quests vom Mining Dimension besser, wie man das Portal macht / bekommt"): three
# steps with the recipe and the building plan as pictures ({grid:...}, Quest Icons 1.3.14), open from the start of the
# chapter. The key and the tasks of mining_world stay (progress).
MM = 'minionade_mining_dimension:'
CH['deep'].quest('mining_tool', 'The Portal Multitool', 2, 5.6, [
    TIP + 'Tired of holes in your landscape? A &eMining Portal&7 leads to a world of its own that is made for digging. These three quests show how to build one.',
    '',
    TIP + '&e1.&7 First you need the &ePortal Multitool&7:',
    '{grid:BPB/.F./.S. B=minecraft:stone_bricks P=minecraft:stone_pickaxe F=minecraft:flint_and_steel S=minecraft:stick result:' + MM + 'portal_multitool}',
    TIP + '&eStone Bricks&7 are the block: smelt cobblestone into stone, then craft four stone in a square. &eFlint and Steel&7 is an iron ingot and a flint (dig gravel).'],
    [item(MM + 'portal_multitool')], [give('minecraft:stone_bricks', 10)], deps=['start'], icon=MM + 'portal_multitool')
CH['deep'].quest('mining_frame', 'Ten Portal Frames', 4, 5.6, [
    TIP + '&e2.&7 Put the &ePortal Multitool&7 and one block of &eStone Bricks&7 into the crafting grid. You get one &eMining Portal Frame&7:',
    '{grid:MB M=' + MM + 'portal_multitool B=minecraft:stone_bricks result:' + MM + 'portal_frame}',
    TIP + 'The Multitool stays in the grid, so take the frames out until you have &eten&7. Mossy, cracked and chiseled Stone Bricks work as well.',
    TIP + 'Every frame costs the Multitool a little durability. It lasts for 24 uses.'],
    [item(MM + 'portal_frame', 10)], [give('minecraft:torch', 16)], deps=['mining_tool'], icon=MM + 'portal_frame')
CH['deep'].quest('mining_world', 'A World Made for Mining', 6, 5.6, [
    TIP + '&e3.&7 Build the ten frames upright, like a Nether portal: the opening is 2 wide and 3 high and stays empty. The corners are not needed.',
    '{grid:.FF./F..F/F..F/F..F/.FF. F=' + MM + 'portal_frame}',
    TIP + '&e4.&7 Right-click one of the frames with the &ePortal Multitool&7: the portal lights up.',
    TIP + '&e5.&7 Walk in. In the &eMining World&7 a second portal is waiting for you: it takes you back home. Jump into that one, its frame is one block high.',
    '',
    TIP + 'The Mining World is flat grass on top, and below it stone and deepslate full of every ore of the Overworld - modded ones too. No caves, no lakes, no trees in the way.',
    '',
    TIP + '&eIt does not light up?&7 All ten blocks have to be Mining Portal Frames (not Stone Bricks), the opening has to be completely empty, and it does not work in the Nether or the End.'],
    [item(MM + 'portal_multitool'), dim(MM + 'mining_world', 'Enter the Mining World')],
    [crate('rare'), give('minecraft:torch', 32)], icon=MM + 'portal_frame', deps=['mining_frame'], shape='hexagon', size=1.2)

# Vein mining (author 22.12.2026: "Veinminer in einer introduction quest bitte auch erklaeren"). The key is the one of
# Quest Icons' pack fix vein_miner_key; {"keybind": ...} shows the key the player really has.
CH['prologue'].quest('veinminer', 'The Whole Vein at Once', 6.5, 3.3, [
    '[{"text":"Hold ","color":"gray"},{"keybind":"key.questsicons.vein_miner","color":"yellow"},{"text":" (the key left of the 1) while you mine an ore: the whole vein comes out at once, up to 64 blocks. Sneaking does the same."}]',
    TIP + 'You need the right pickaxe for the ore. Every block costs durability as usual, but vein mining never breaks your tool: it stops before that.',
    '',
    TIP + 'Another key? &eOptions > Controls > Key Binds > Vein Miner&7.',
    TIP + 'No vein mining at all? &e/veinminer&7 switches it off for you, and on again.',
    '',
    TIP + 'Trees fall as a whole as well: chop the lowest log (&eFallingTree&7). Vein mining is &eProfet\'s Veinminer&7.',
    TIP + 'Tick the box when you mined your first vein.'],
    [check('I mined a whole vein')], [give('minecraft:torch', 16)], deps=['stone'], optional=True, icon='minecraft:iron_pickaxe')

# Iron Furnaces (author 22.12.2026: "Die Furnaces koennen wir auch mit auf die Quests aufnehmen"): next to the chests in
# Quality of Life. Times from config/ironfurnaces.json. Their energy never leaves the mod (Fabric port 1.1.0: only
# furnaces and the heat transmitter have a store, no energy API), so the texts say what a generator can feed.
IF = 'ironfurnaces:'
ql = CH['qol']
for qq in CH['prologue'].quests:
    if qq['_key'] == 'iron':
        qq['description'].append(TIP + 'Eight iron ingots around a furnace make an &eIron Furnace&7 that smelts faster. The side path &bQuality of Life&7 shows them all.')
ql.quest('furnace_iron', 'Faster Furnaces', 2, -5, [
    TIP + '&eIron Furnaces&7 smelt faster than a stone furnace and burn the same fuel. Eight copper or iron ingots around a furnace make the first one:',
    '{grid:III/IFI/III I=minecraft:iron_ingot F=minecraft:furnace result:' + IF + 'iron_furnace}',
    TIP + 'Seconds per item: stone &e10&7, copper &e9&7, iron &e8&7, silver &e7&7, gold &e6&7, diamond &e4&7, emerald and crystal &e2&7, obsidian &e1&7, netherite a quarter of a second.'],
    [item([IF + 'copper_furnace', IF + 'iron_furnace'])], [give('minecraft:coal', 16)], deps=['start'], icon=IF + 'iron_furnace', optional=True)
ql.quest('furnace_upgrade', 'Upgrade in Place', 4, -5, [
    TIP + 'Your furnace is already standing in the right spot? Craft an &eupgrade&7 instead of a new furnace: &esneak and right-click&7 the furnace with it.',
    TIP + 'Every upgrade says from which furnace to which it goes, for example &eStone to Iron&7 or &eIron to Gold&7.'],
    [item([IF + 'upgrade_' + u for u in ('copper', 'iron', 'iron2', 'silver', 'silver2', 'gold', 'gold2', 'diamond', 'emerald', 'crystal', 'obsidian', 'obsidian2', 'netherite')])],
    [rxp(40)], deps=['furnace_iron'], icon=IF + 'upgrade_iron', optional=True)
ql.quest('furnace_gold', 'Silver and Gold', 6, -5, [
    TIP + 'An Iron Furnace becomes a &eGold Furnace&7 with seven gold ingots and a block of gold, or a &eSilver Furnace&7 with silver and glass (silver ore is from Tech Reborn).'],
    [item([IF + 'silver_furnace', IF + 'gold_furnace'])], [give('minecraft:gold_ingot', 4)], deps=['furnace_upgrade'], icon=IF + 'gold_furnace', optional=True)
ql.quest('furnace_diamond', 'Diamond Furnace', 8, -5, [
    TIP + 'Six diamonds and two glass around a Gold Furnace: four seconds per item.'],
    [item(IF + 'diamond_furnace')], [crate('common')], deps=['furnace_gold'], icon=IF + 'diamond_furnace', optional=True)
ql.quest('furnace_emerald', 'Emerald or Crystal', 10, -5, [
    TIP + 'Two ways lead on from the Diamond Furnace: eight emeralds make an &eEmerald Furnace&7, seven glass and an Eye of Ender make a &eCrystal Furnace&7. Both need two seconds per item.'],
    [item([IF + 'emerald_furnace', IF + 'crystal_furnace'])], [crate('common')], deps=['furnace_diamond'], icon=IF + 'crystal_furnace', optional=True)
ql.quest('furnace_obsidian', 'Obsidian Furnace', 12, -5, [
    TIP + 'Four obsidian and four blaze rods around an Emerald or Crystal Furnace: one second per item.'],
    [item(IF + 'obsidian_furnace')], [crate('rare')], deps=['furnace_emerald'], icon=IF + 'obsidian_furnace', optional=True)
ql.quest('furnace_netherite', 'Netherite Furnace', 14, -5, [
    TIP + 'The fastest of them all: four netherite ingots, three magma cream and soul sand or soul soil around an Obsidian Furnace. A whole stack takes 16 seconds.'],
    [item(IF + 'netherite_furnace')], [crate('epic'), rxp(200)], deps=['furnace_obsidian'], icon=IF + 'netherite_furnace', shape='star', size=1.3, optional=True)
ql.quest('furnace_rainbow', '&dThe Rainbow Furnace', 16, -5, [
    TIP + 'The trophy for furnace collectors. One furnace of every kind from copper to obsidian makes eight &eRainbow Plating&7. Two Netherite Furnaces and seven colours of glass make a &eRainbow Core&7.',
    '{grid:PPP/PCP/PPP P=' + IF + 'rainbow_plating C=' + IF + 'rainbow_core result:' + IF + 'million_furnace}'],
    [item(IF + 'million_furnace')], [crate('epic', 2), rxp(300)], deps=['furnace_netherite'], icon=IF + 'million_furnace', optional=True)
ql.quest('furnace_augment', 'Blast or Smoke', 4, -6.8, [
    TIP + 'An &eaugment&7 changes what a furnace does. Right-click the furnace with it to put it in.',
    TIP + '&eBlasting&7 smelts only ores and metal and &eSmoking&7 only food, both twice as fast - like a blast furnace and a smoker.'],
    [item([IF + 'augment_blasting', IF + 'augment_smoking'])], [rxp(40)], deps=['furnace_iron'], icon=IF + 'augment_blasting', optional=True)
ql.quest('furnace_speed', 'Speed or Thrift', 6, -6.8, [
    TIP + 'The &eSpeed&7 augment halves the time but burns twice the fuel. &eFuel Efficiency&7 makes fuel last twice as long and slows the furnace down by a quarter.'],
    [item([IF + 'augment_speed', IF + 'augment_fuel'])], [give('minecraft:coal', 16)], deps=['furnace_augment'], icon=IF + 'augment_speed', optional=True)
ql.quest('furnace_generator', 'Power from Fuel', 8, -6.8, [
    TIP + 'With the &eGenerator&7 augment a furnace no longer smelts: it burns fuel and makes energy, from 40 per tick (iron) up to 1,000 (netherite).',
    TIP + 'This energy feeds the furnaces and the Wireless Heat Transmitter right next to it: open the side settings of the generator and set that side to &eoutput&7. Cables of other mods do not carry it.'],
    [item(IF + 'augment_generator')], [give('minecraft:charcoal', 16)], deps=['furnace_speed'], icon=IF + 'augment_generator', optional=True)
ql.quest('furnace_factory', 'Furnace Factory', 10, -6.8, [
    TIP + 'The &eFactory&7 augment smelts several stacks side by side: two in copper and iron, four in silver and gold, six from diamond on.',
    TIP + 'A factory runs on energy instead of fuel: put a furnace with the Generator augment next to it.'],
    [item(IF + 'augment_factory')], [crate('common')], deps=['furnace_generator'], icon=IF + 'augment_factory', optional=True)
ql.quest('furnace_heater', 'Heat Without Wires', 12, -6.8, [
    TIP + 'Heat many furnaces from one place: a generator furnace next to a &eWireless Heat Transmitter&7 fills it with energy.',
    TIP + 'Put a &eWireless Heat Receiver&7 into the transmitter to link it, then lay it into the fuel slot of any furnace from iron on. No more coal to carry.'],
    [item(IF + 'heater'), item(IF + 'item_heater')], [crate('rare')], deps=['furnace_factory'], icon=IF + 'heater', optional=True)

# =====================================================================================================
# Side path - Energized Power (author 17.12.2026: "ob der Mod Energized Power ... ein eigenes Chapter verdient hätte";
# 18.12.: "Tech-Mods muss man die Leute auf alle Fälle durchführen"). A guided road from the hammer to the teleporter.
# Chapter 3 keeps a pointer to it.
EP = 'energizedpower:'
CH['industry'].quest('ep_pointer', 'Energized Power', 0, 6.5, [
    TIP + '&eEnergized Power&7 is a second, simpler road into machines. It has its own side path: open &bEnergized Power&7 in the chapter list.'],
    [check('Show me the way')], [rxp(20)], deps=['start'], icon=EP + 'basic_machine_frame', optional=True)

ep = B.chapter('energized', '&bEnergized Power', EP + 'basic_machine_frame',
               ['&7A simpler road into machines: from the first hammer to the teleporter.'], PATHS, 'gear')
ep.quest('start', '&bEnergized Power', 0, 0, [
    TIP + '&eEnergized Power&7 is a second, simpler road into machines next to Tech Reborn. Its machines use the same energy system (Team Reborn Energy).',
    TIP + 'Everything starts with a &eHammer&7: hammer and ingot in the crafting grid make a &eplate&7.'],
    [item([EP + h + '_hammer' for h in ('wooden', 'stone', 'copper', 'iron', 'golden', 'diamond', 'netherite')])],
    [give('minecraft:copper_ingot', 16)], deps=['industry:start'], icon=EP + 'iron_hammer', shape='star', size=1.3)
ep.quest('plates', 'Plates and Wires', 2, 1, [
    TIP + 'Hammer copper and iron ingots into plates. A &eCutter&7 (iron plates, an iron nugget and sticks) turns a copper plate into &ewires&7.'],
    [item(EP + 'copper_plate', 4), item(EP + 'copper_wire', 2)], [give('minecraft:iron_ingot', 8)], deps=['start'])
ep.quest('silicon', 'Silicon', 2, -1, [
    TIP + 'Smelt &eNether quartz&7 in a furnace or blast furnace to get &eSilicon&7. Nine silicon make a silicon block - every machine frame needs one.'],
    [item(EP + 'silicon', 9)], [give('minecraft:quartz', 8)], deps=['start'])
ep.quest('frame', 'Basic Machine Frame', 4, 0, [
    TIP + 'Copper and iron ingots around a silicon block make the &eBasic Machine Frame&7, the heart of every Energized Power machine.'],
    [item(EP + 'basic_machine_frame')], [rxp(60)], deps=['plates', 'silicon'])
ep.quest('book', 'The Guide Book', 4, -2, [
    TIP + 'A book and a machine frame make the &eEnergized Power Book&7. It explains every machine with its recipe.'],
    [item(EP + 'energized_power_book')], [rxp(30)], deps=['frame'], optional=True)
ep.quest('power', 'First Power', 6, -1, [
    TIP + 'A &eCoal Engine&7 burns fuel, a &eSolar Panel&7 works for free in daylight. Either one gets your first machine running.'],
    [item([EP + 'coal_engine', EP + 'solar_panel_1'])], [give('minecraft:coal', 16)], deps=['frame'])
ep.quest('cables', 'Cables', 6, 1, [
    TIP + 'Cables carry the energy from generators to machines. They need &eCable Insulators&7: right-click a wool block with shears.'],
    [item([EP + 'tin_cable', EP + 'copper_cable'], 8)], [give('minecraft:white_wool', 8)], deps=['frame'])
ep.quest('battery', 'Store the Energy', 8, -1, [
    TIP + 'A &eBattery Box&7 stores energy for the night and evens out the load of your machines.'],
    [item(EP + 'battery_box')], [crate('common')], deps=['power'])
ep.quest('crusher', 'Crusher and Pulverizer', 8, 1, [
    TIP + 'The &eCrusher&7 breaks stone down to gravel and sand. The &ePulverizer&7 grinds ores into dust: more ingots from every ore.'],
    [item(EP + 'crusher'), item(EP + 'pulverizer')], [give('minecraft:raw_iron', 16)], deps=['power', 'cables'], any_dep=True)
ep.quest('furnace', 'Powered Smelting', 10, 0, [
    TIP + 'A &ePowered Furnace&7 smelts with energy instead of coal. Put the dust from the pulverizer in and collect the ingots.'],
    [item(EP + 'powered_furnace')], [rxp(80)], deps=['battery', 'crusher'], any_dep=True)
ep.quest('alloy', 'Steel and Alloys', 10, 2, [
    TIP + 'The &eAlloy Furnace&7 (iron plates, furnaces and bricks - it needs no power) melts ingots together: &esteel&7 for the metal press and &eadvanced alloy&7 for the advanced machines.'],
    [item(EP + 'alloy_furnace')], [give('minecraft:iron_ingot', 16)], deps=['furnace'])
ep.quest('press', 'Metal Press', 12, 1, [
    TIP + 'The &eMetal Press&7 (steel, iron blocks and a piston) makes wires, gears and rods. The molds come from the &ePress Mold Maker&7.'],
    [item(EP + 'metal_press')], [crate('common')], deps=['alloy'])
ep.quest('belts', 'Conveyor Belts', 12, -1, [
    TIP + '&eConveyor Belts&7 move items between machines (dried kelp or leather, iron plates and redstone). &eLoaders&7 put items on them, &eSorters&7 split them up.'],
    [item(EP + 'item_conveyor_belt', 6)], [give('minecraft:dried_kelp', 16)], deps=['furnace'])
ep.quest('crafter', 'The Auto Crafter', 14, 0, [
    TIP + 'The &eAuto Crafter&7 crafts any recipe on its own - even recipes that share the same ingredients. Feed it with belts, hoppers or pipes.'],
    [item(EP + 'auto_crafter')], [crate('rare')], deps=['press', 'belts'], any_dep=True)
ep.quest('charger', 'Charging', 14, -2, [
    TIP + 'The &eCharger&7 fills batteries and everything else that stores energy - and it charges copper ingots into &eenergized copper&7.'],
    [item(EP + 'charger')], [rxp(60)], deps=['crafter'])
ep.quest('growth', 'Plant Growth Chamber', 14, 2, [
    TIP + 'Crops and saplings grow in the &ePlant Growth Chamber&7 without any farmland. Feed it water and power.'],
    [item(EP + 'plant_growth_chamber')], [crate('rare')], deps=['crafter'], optional=True)
ep.quest('advanced', 'Advanced Machines', 16, 0, [
    TIP + 'A &eHardened Machine Frame&7 (steel, iron gears and rods, silicon) with energized copper, advanced alloy and silicon around it becomes the &eAdvanced Machine Frame&7: faster crushers, pulverizers and furnaces.'],
    [item(EP + 'advanced_machine_frame')], [rxp(150)], deps=['charger'])
ep.quest('energizer', 'Energized Metals', 18, 0, [
    TIP + 'The &eEnergizer&7 charges metals much faster than the charger: &eenergized copper and gold&7 and the &ecrystal matrix&7 of the teleporter.'],
    [item(EP + 'energizer')], [crate('rare')], deps=['advanced'])
ep.quest('weather', 'Weather and Time', 18, -2, [
    TIP + 'Tired of rain or nights? The &eWeather Controller&7 and the &eTime Controller&7 change them for the whole world - with a lot of energy.'],
    [item([EP + 'weather_controller', EP + 'time_controller'])], [crate('epic')], deps=['advanced'], optional=True)
ep.quest('teleporter', '&bThe Teleporter', 20, 0, [
    TIP + 'The crown of Energized Power: &eTeleporters&7 linked with a &eTeleporter Matrix&7 (the guide book shows how).',
    TIP + 'Stand on a teleporter and press &eRight Ctrl&7 to travel.'],
    [item(EP + 'teleporter')], [crate('legendary'), rxp(500)], deps=['energizer'], shape='star', size=1.4)

# =====================================================================================================
# Creatures - AdventureZ (author: "Adventure Z ... hat auch eigentlich was verdient in den Quests")
CH['creatures'].quest('az_start', 'AdventureZ', 0, 6.5, [
    TIP + '&eAdventureZ&7 brings new creatures to every corner of the Dream: mammoths in the snow, rhinos in the desert, crystal beetles in amethyst caves, orcs and shamans in the wild - and a few very angry bosses.',
    '',
    TIP + 'Tick the box when you are ready for them.',
    TIP + 'Riding a hatched dragon? Bind &eDragon Fly Down&7 and &eDragon Fire Breath&7 under Controls first: they start without a key.'],
    [check('Off to new adventures')], [rxp(40)], deps=['start'], icon='adventurez:spawn_mammoth')
CH['creatures'].quest('az_mammoth', 'The Mammoth', 2, 5.5, [
    TIP + '&eMammoths&7 roam cold places. They are peaceful until you hit them - then the tusks come out.'],
    [kill('adventurez:mammoth')], [give('minecraft:leather', 8)], deps=['az_start'], optional=True)
CH['creatures'].quest('az_summoner', 'The Summoner', 2, 7.5, [
    TIP + 'During thunderstorms a &eSummoner&7 may appear with its skeleton vanguard. Kill the vanguard first.'],
    [kill('adventurez:summoner')], [crate('rare')], deps=['az_start'], optional=True)
CH['creatures'].quest('az_necromancer', 'Necromancer', 4, 7.5, [
    TIP + 'In &eNether fortresses&7 the &eNecromancer&7 raises the dead around you. The &eBlaze Guardian&7 lives there too.'],
    [kill('adventurez:necromancer')], [crate('rare')], deps=['az_summoner'], optional=True)
CH['creatures'].quest('az_beast', 'The Piglin Beast', 4, 5.5, [
    TIP + 'Hunt piglins or mine nether gold ore too much, and they call their &ePiglin Beast&7.'],
    [kill('adventurez:piglin_beast')], [crate('rare')], deps=['az_mammoth'], optional=True)
CH['creatures'].quest('az_reaper', 'The Soul Reaper', 6, 5.5, [
    TIP + 'In the &esoul sand valleys&7 the &eSoul Reaper&7 rides its Nightmare. Defeat it - and the Nightmare can be tamed.'],
    [kill('adventurez:soul_reaper')], [crate('epic')], deps=['az_beast'], optional=True)
CH['creatures'].quest('az_golem', '&cThe Blackstone Golem', 6, 7.5, [
    TIP + 'The &eBlackstone Golem&7 is summoned by a ritual (look it up in JEI and the mod\'s description). It is the hardest fight AdventureZ has - bring your best gear.'],
    [kill('adventurez:blackstone_golem')], [crate('legendary'), rxp(500)], deps=['az_necromancer', 'az_reaper'], any_dep=True,
    optional=True, shape='heart', size=1.4)

# =====================================================================================================
# Quality of Life - new helpers of 1.7
CH['qol'].quest('tiab', 'Time in a Bottle', 0, 6, [
    TIP + 'A &eTime in a Bottle&7 collects time while it sits in your inventory. Shift-right-click a furnace, a crop or a machine with it to make it run faster - every click doubles the speed for 30 seconds.'],
    [item('tiab:time_in_a_bottle')], [rxp(80)], deps=['start'])
CH['qol'].quest('xptome', 'XP Tome', 2, 6, [
    TIP + 'Sneak and right-click with an &eXP Tome&7 to store your levels in it, right-click to get them back. Handy before a risky fight.'],
    [item('xpbook:xp_tome')], [rxp(60)], deps=['start'])
CH['qol'].quest('stick', 'Crafting on a Stick', 4, 6, [
    TIP + 'A crafting table, anvil, smithing table, loom or grindstone you can carry: right-click the stick and the screen opens anywhere.'],
    [item('crafting_on_a_stick:crafting_table')], [give('minecraft:stick', 16)], deps=['start'])
CH['qol'].quest('elevator', 'Up and Down', 6, 6, [
    TIP + 'Place two &eElevators&7 of the same colour on top of each other with air in between. Jump on the lower one to go up, sneak on the upper one to go down.'],
    [item('elevatorid:elevator_white', 2)], [rxp(40)], deps=['start'])
CH['qol'].quest('totem', 'Totem Slot', 8, 6, [
    TIP + 'Your inventory has a slot just for a &eTotem of Undying&7. A totem there saves you without taking up your hands.'],
    [item('minecraft:totem_of_undying')], [rxp(100)], deps=['start'], optional=True)
CH['qol'].quest('mobfarm', 'Easy Mob Farm', 2, 7.6, [
    TIP + 'Catch a mob with a &eMob Catcher&7, put the &eCapture Card&7 into a &eMob Farm&7, and it produces the mob\'s drops - no killing, no lag.'],
    [item('easy_mob_farm:animal_plains_farm')], [crate('rare')], deps=['xptome'], optional=True)
CH['qol'].quest('deathlog', 'Where Did I Die?', 4, 7.6, [
    TIP + 'Type &e/deathlog&7 to see your last 20 deaths: when, where and how. Your items lie there for five minutes.',
    TIP + 'On the community server an admin can bring back the inventory of a death with &eDeath Backup&7.',
    '',
    TIP + 'Tick the box when you tried it.'],
    [check('I looked at my death log')], [rxp(30)], deps=['stick'], optional=True)

# =====================================================================================================
# Builder's Dream - new decoration of 1.7
CH['builder'].quest('deco_start', 'Even More Decoration', 0, 4.4, [
    TIP + 'Dreamcraft 1.7 adds furniture and decoration: &eDecocraft&7, &eCobbleFurnies&7, &eAdditional Lights&7, &eFactory Blocks&7, &eChimes&7, &eMacaw\'s Holidays&7, &eConnected Glass&7 and new paintings (&eDark Paintings&7, &ePaintings++&7).',
    TIP + 'Search JEI by mod with &e@&7 and the mod name, for example &e@decocraft&7.'],
    [check('Show me the new blocks')], [rxp(30)], deps=['start'])
CH['builder'].quest('cobble', 'Cozy Furniture', 2, 4.4, [
    TIP + '&eCobbleFurnies&7: tables, chairs, cabinets and night stands in every wood. Right-click a chair to sit down.'],
    [item('cobblefurnies:oak_table'), item('cobblefurnies:oak_chair')], [give('minecraft:oak_planks', 32)], deps=['deco_start'], optional=True)
CH['builder'].quest('lights', 'Let There Be Light', 4, 4.4, [
    TIP + '&eAdditional Lights&7 turns every stone and wood into lamps, &eChimes&7 sing in the wind.'],
    [item('additional_lights:al_lamp_stone'), item('chimes:bamboo_chimes')], [give('minecraft:torch', 32)], deps=['deco_start'], optional=True)
CH['builder'].quest('glass', 'Seamless Glass', 6, 4.4, [
    TIP + '&eConnected Glass&7 makes windows without frames between the blocks, in every colour and as panes.'],
    [item('connectedglass:borderless_glass', 16)], [give('minecraft:sand', 32)], deps=['deco_start'], optional=True)
CH['builder'].quest('factory', 'Industrial Style', 8, 4.4, [
    TIP + '&eFactory Blocks&7: warning stripes, pipes, circuits and metal walls for a workshop that looks like one.'],
    [item('factory_blocks:caution', 8)], [give('minecraft:iron_ingot', 8)], deps=['deco_start'], optional=True)

# =====================================================================================================
# Kitchen & Farm - Chef's Delight and Crate Delight
CH['kitchen'].quest('chefs', 'Chefs and Cooks', 0, 5, [
    TIP + '&eChef\'s Delight&7 adds the &eChef&7 and the &eCook&7 to villages. They trade Farmer\'s Delight meals and ingredients. A villager becomes one when it finds a &eCooking Pot&7 or a &eSkillet&7 workstation.',
    '',
    TIP + 'Trade with a chef or a cook.'],
    [check('I traded with a chef')], [give('minecraft:emerald', 8)], deps=['skillet'], optional=True)
CH['kitchen'].quest('crates2', 'Crate Delight', 2, 5, [
    TIP + '&eCrate Delight&7 stores nine of almost every crop and food in one block - also Croptopia\'s.'],
    [item('cratedelight:apple_crate')], [give('minecraft:apple', 16)], deps=['crates'], optional=True)

# =====================================================================================================
# Explorer's Atlas - new places of 1.7
CH['atlas'].quest('epic', 'Epic Structures', 0, 5, [
    TIP + 'Villages, jungle temples, igloos, witch huts and dungeons have grown: &eEpic Structures&7 builds them bigger and older, and &eCTOV&7 gives villages a style for every biome.',
    '',
    TIP + 'Find an epic jungle temple.'],
    [struct('epic:epic_temple', 'Find an epic jungle temple')], [crate('rare')], deps=['start'], optional=True)
CH['atlas'].quest('explorify', 'Explorify', 2, 5, [
    TIP + '&eExplorify&7 scatters small places over the world: campsites, watchtowers, mausoleums, guide posts and taverns.'],
    [struct('explorify:campsite', 'Find an Explorify campsite')], [crate('common')], deps=['start'], optional=True)
CH['atlas'].quest('underwater', 'Villages Under the Sea', 4, 5, [
    TIP + 'Deep in the oceans lie &eunderwater villages&7, temples and gates. Bring water breathing.'],
    [struct('underwater_village:temple', 'Find an underwater temple')], [give('minecraft:potion', 1)], deps=['start'], optional=True)
CH['atlas'].quest('witch_village', 'The Witch Village', 6, 5, [
    TIP + 'In swamps and mangroves hides a hostile &eWitch Village&7 (Villages&Pillages). Cauldrons bubble, and the locals do not like visitors.'],
    [struct('villagesandpillages:village_witch', 'Find a witch village')], [crate('rare')], deps=['start'], optional=True)
CH['atlas'].quest('sakura', 'Sakura Groves', 8, 5, [
    TIP + '&ePromenade&7 adds pink sakura groves, maple forests, capybaras and ducks to the world.'],
    [biome('promenade:cotton_sakura_grove', 'Visit a sakura grove')], [give('minecraft:cherry_sapling', 2)], deps=['start'], optional=True)
CH['nether'].quest('incendium', 'A Nether Reborn', 2, 5.5, [
    TIP + '&eIncendium&7 rebuilds the Nether: new biomes, a taller world, and fortresses of its own like the &eNether Reactor&7 and the &eForbidden Castle&7.'],
    [struct('incendium:nether_reactor', 'Find a Nether Reactor')], [crate('epic')], deps=['enter'], optional=True)

# =====================================================================================================
# More pointers for 1.7 (author 18.12.2026: "wenn man die Spieler nicht darauf hinweist, werden sie dieses niemals
# finden" - helpers, trinkets and rings, the other kitchen mods, Easy Mob Farm, AdventureZ, the mining dimension)
CH['qol'].quest('muffler', 'Too Loud?', 0, 7.6, [
    TIP + 'Open your inventory and click the &eMuffler&7 button - the crossed-out speaker above its top right corner (&eExtreme Sound Muffler&7). Turn any single sound down or off: everywhere, or only around a place you choose (an &eanchor&7).',
    TIP + 'You can also give it a key under Controls.',
    '',
    TIP + 'Tick the box when you tried it.'],
    [check('I muffled a sound')], [rxp(20)], deps=['start'], optional=True)
CH['qol'].quest('barter', 'Bartering Station', 6, 7.6, [
    TIP + 'Piglins trade gold for treasures. Put gold into a &eBartering Station&7 and piglins nearby barter with it - the goods land in its slots, no chasing needed.'],
    [item('barteringstation:bartering_station')], [give('minecraft:gold_ingot', 8)], deps=['start'], optional=True)
CH['qol'].quest('melodies', 'Music!', 8, 7.6, [
    TIP + '&eImmersive Melodies&7 adds instruments: lute, flute, piano, trumpet, bagpipe and more. Right-click to pick a melody and play - everyone nearby hears it.'],
    [item(['immersive_melodies:' + i for i in ('lute', 'flute', 'piano', 'trumpet', 'bagpipe', 'didgeridoo', 'ender_bass', 'handpan', 'tiny_drum', 'triangle', 'vielle')])],
    [give('minecraft:note_block', 4)], deps=['start'], optional=True)
CH['qol'].quest('accessories', 'Rings and Relics', 10, 6, [
    TIP + 'Rings, necklaces and relics make you stronger. Wear them in the &eaccessory slots&7 of your inventory, next to the totem.',
    TIP + 'Gems and the Jeweler\'s Kit are in chapter 4 (&ePaths of Power&7); relics hide in loot chests and jungle pyramids.',
    '',
    TIP + 'Tick the box when you found your accessory slots.'],
    [check('I found my accessory slots')], [rxp(40)], deps=['totem'], optional=True)

CH['kitchen'].quest('squat', 'Grow by Crouching', 4, 5, [
    TIP + 'Crouch next to saplings and crops: every crouch has a chance to make them grow a step (&eSquat Grow&7).',
    '',
    TIP + 'Tick the box when a sapling grew.'],
    [check('A sapling grew while I crouched')], [give('minecraft:bone_meal', 8)], deps=['start'], optional=True)
for qq in CH['kitchen'].quests:
    if qq['_key'] == 'start':
        qq['description'].append(TIP + '&eCroptopia&7 has its own side path right below this one: fifty crops, fruit trees and hundreds of recipes.')

CH['builder'].quest('chisel_reborn', 'A Second Chisel', 10, 4.4, [
    TIP + '&eChisel Reborn&7 brings the classic &eChisel&7 with its own patterns. Right-click with it, put stone, wood or glass in and pick a pattern.'],
    [item('chisel:chisel')], [give('minecraft:stone', 64)], deps=['deco_start'], optional=True)

CH['creatures'].quest('axolotls', 'Rare Axolotls', 8, 6.5, [
    TIP + '&eMore Axolotl Variants&7 adds dozens of new axolotl colours - some of them very rare. Catch one in a bucket.'],
    [item('minecraft:axolotl_bucket')], [give('minecraft:tropical_fish_bucket')], deps=['start'], optional=True)

CH['atlas'].quest('formations', 'Formations', 10, 5, [
    TIP + '&eFormations&7 scatters small landmarks over the Overworld: hobbit holes, fountains, wells, copper spires, little temples and campsites. In the Nether it builds pillars, arenas and altars.',
    '',
    TIP + 'Tick the box when you found one.'],
    [check('I found a Formations landmark')], [crate('common')], deps=['start'], optional=True)

# The 1.7 rows sit below the old layout of their chapters. Their lines to the chapter's start quest would cross the
# whole chapter (book screenshots 18.12.), so these lines are hidden; the quests unlock the same way.
# Lines between two new quests stay.
for _ck in ('industry', 'creatures', 'qol', 'builder', 'kitchen', 'atlas', 'nether', 'deep'):
    _old_ids = {CH[_ck].qid(k) for k in _OLD[_ck]}
    for _q in CH[_ck].quests:
        if _q['_key'] not in _OLD[_ck] and any(d in _old_ids for d in _q.get('dependencies', [])):
            _q['hide_dependency_lines'] = True
