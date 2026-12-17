# Dreamcraft 1.7 (major update, December 2026): the new side path Croptopia and new quests in the existing chapters.
# Executed inside dc_quests.py (shares its names). New quests sit in free rows below or above the old ones, so no
# old quest moves. Every quest key is new; the End chapter's first quest keeps its key (see dc_quests.py).
CH = {chapter.key: chapter for chapter in B.chapters}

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
CH['deep'].quest('mining_world', 'A World Made for Mining', 6, 5.6, [
    TIP + 'Tired of holes in your landscape? Build a &eMining Portal&7 from &ePortal Frames&7 and light it with the &ePortal Multitool&7.',
    TIP + 'It leads to the &eMining World&7: flat grass on top, and below it stone and deepslate full of every ore of the Overworld - modded ones too. No caves, no lakes, no trees in the way.'],
    [item('minionade_mining_dimension:portal_multitool'), dim('minionade_mining_dimension:mining_world', 'Enter the Mining World')],
    [crate('rare'), give('minecraft:torch', 32)], icon='minionade_mining_dimension:portal_frame', deps=['diamond'])

# =====================================================================================================
# Chapter 3 - Energized Power next to Tech Reborn
EP = 'energizedpower:'
CH['industry'].quest('ep_start', 'Energized Power', 0, 6.5, [
    TIP + '&eEnergized Power&7 is a second, simpler road into machines. Its energy works with Tech Reborn cables and batteries.',
    TIP + 'Start with a &eHammer&7: it turns ingots into plates in the crafting grid.',
    TIP + 'Later the &eTeleporter&7 sends you between linked places: stand on it and press &eRight Ctrl&7.'],
    [item(EP + 'iron_hammer')], [give('minecraft:copper_ingot', 16)], deps=['start'], icon=EP + 'iron_hammer')
CH['industry'].quest('ep_frame', 'Machine Frame', 2, 6.5, [
    TIP + 'Plates, circuits and cables make the &eBasic Machine Frame&7, the heart of every Energized Power machine.'],
    [item(EP + 'basic_machine_frame')], [rxp(60)], deps=['ep_start'])
CH['industry'].quest('ep_power', 'Sun and Coal', 4, 5.5, [
    TIP + 'A &eCoal Engine&7 burns fuel, a &eSolar Panel&7 works for free in daylight. Store the energy in a &eBattery Box&7.'],
    [item(EP + 'solar_panel_1'), item(EP + 'battery_box')], [crate('common')], deps=['ep_frame'])
CH['industry'].quest('ep_crusher', 'Crusher and Pulverizer', 4, 7.5, [
    TIP + 'The &eCrusher&7 breaks stone down to gravel and sand, the &ePulverizer&7 doubles your ores into dust.'],
    [item(EP + 'crusher'), item(EP + 'pulverizer')], [give('minecraft:raw_iron', 16)], deps=['ep_frame'])
CH['industry'].quest('ep_crafter', 'The Auto Crafter', 6, 6.5, [
    TIP + 'The &eAuto Crafter&7 crafts any recipe on its own - even recipes that share the same ingredients. Feed it with hoppers or pipes.'],
    [item(EP + 'auto_crafter')], [crate('rare')], deps=['ep_power', 'ep_crusher'])
CH['industry'].quest('ep_growth', 'Plant Growth Chamber', 8, 6.5, [
    TIP + 'Crops and saplings grow in the &ePlant Growth Chamber&7 without any farmland. Feed it water and power.'],
    [item(EP + 'plant_growth_chamber')], [crate('rare')], deps=['ep_crafter'], optional=True)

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
    TIP + 'Dreamcraft 1.7 adds furniture and decoration: &eDecocraft&7, &eCobbleFurnies&7, &eAdditional Lights&7, &eFactory Blocks&7, &eChimes&7, &eMacaw\'s Holidays&7, &eConnected Glass&7 and new paintings.',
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
