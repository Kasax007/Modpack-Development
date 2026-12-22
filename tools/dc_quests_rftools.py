# RFTools and Nameless Trinkets (December 2026, user request: "nameless trinkets and rf tools, all of its mods", with
# "an extensive rf tools questline to explain the whole mod collection").
# Executed inside dc_quests.py after dc_quests_v17.py (shares its names). Four chapters: RFTools (power, crafting,
# storage), Utility (screens, redstone, teleporting, environment), Builder & Control, Dimensions.
# The numbers come from the mods' own configs and code for 26.3; their manual needs Patchouli, which does not exist
# for 26.3, so these quests are the manual. Not in the 26.3 jars and therefore not here: the security manager and its
# cards, the network monitor, the orphaning card.
CH = {chapter.key: chapter for chapter in B.chapters}
RB, RP, RS, RU, RL, RC, RD = ('rftools' + m + ':' for m in ('base', 'power', 'storage', 'utility', 'builder', 'control', 'dim'))
DOT = '&8• &7'                  # lists without an order
OOPS = '&cWatch out:&7 '        # the mistake everybody makes once


def step(n, text):
    return f'&e{n}. &7{text}'


# =====================================================================================================
# Side path - RFTools: power, crafting and storage
rf = B.chapter('rftools', '&9RFTools', RB + 'smartwrench',
               ['&7Seven mods, one toolbox. Start here: power, crafting and storage.'], PATHS, 'octagon')
rf.quest('start', '&9RFTools', 0, 0, [
    TIP + '&eRFTools&7 is a family of seven mods: compact machines for &epower, crafting, storage, teleporting, building, programming&7 and even &eyour own dimensions&7. Four chapters explain them step by step.',
    TIP + '&eRF&7 is the same energy as in Tech Reborn and Energized Power (1 RF = 1 E). Cables and machines of all three work together.',
    '',
    TIP + 'Almost every machine starts with a &eMachine Frame&7: iron ingots, gold nuggets and blue dye.',
    TIP + 'Hold &eShift&7 over any RFTools item to read what it does. You do not need the RFTools Manual that JEI shows: its book mod does not exist for this version. Everything is in these quests.'],
    [item(RB + 'machine_frame')], [give('minecraft:iron_ingot', 16), give('minecraft:blue_dye', 8)],
    icon=RB + 'machine_frame', deps=['industry:start'], shape='star', size=1.3)
rf.quest('wrench', 'The Smart Wrench', 2, 0, [
    TIP + 'One iron ingot and two blue dye. You will need this tool all the time:',
    DOT + '&eRight-click&7 a machine to turn it. On power cells it switches the side you click.',
    DOT + '&eSneak + right-click&7 picks the machine up. It keeps its energy, its items and its settings.',
    DOT + '&eRight-click into the air&7 switches between &ewrench mode&7 and &eselect mode&7. Stay in wrench mode: it also links two machines - right-click the first, then the second. Select mode is only for adding single blocks to a shield.'],
    [item([RB + 'smartwrench', RB + 'smartwrench_select'])], [rxp(30), give('minecraft:redstone', 16)], icon=RB + 'smartwrench', deps=['start'])
rf.quest('coal', 'First Power', 4, 0, [
    TIP + 'The &eCoal Generator&7 burns coal, charcoal or coal blocks - nothing else. It makes &e60 RF per tick&7 and one coal lasts 30 seconds.',
    '',
    TIP + 'Put the coal in by hand or with a hopper. The generator pushes its energy into every machine and every cable that touches it. The second slot charges items.'],
    [item(RP + 'coalgenerator')], [give('minecraft:coal', 32)], deps=['wrench'])
rf.quest('info', 'How Much Is Left?', 4, -2, [
    TIP + 'Place an &eInformation Screen&7 on a generator, a power cell or any other machine with energy. It shows how full the machine is and how much flows in and out.',
    TIP + 'On power cells a right-click with the Smart Wrench changes what it shows.'],
    [item(RB + 'information_screen')], [rxp(30)], deps=['coal'], optional=True)
rf.quest('cell', '&9Power Cells', 6, 0, [
    TIP + 'A &ePower Cell&7 is your battery: 500,000 RF in tier 1. Cells that touch each other join into one big battery.',
    '',
    TIP + OOPS + 'all six sides start &eclosed&7. Right-click a side with the Smart Wrench:',
    DOT + 'once: &9blue&7 - energy goes &ein&7 (towards your generator)',
    DOT + 'twice: &eyellow&7 - energy comes &eout&7 (towards your machines)',
    DOT + 'a third time: closed again',
    '',
    TIP + 'No screen, no setup - just the wrench. From here the path splits into power, crafting and storage.'],
    [item(RP + 'cell1')], [crate('common'), rxp(60)], deps=['coal'], shape='hexagon', size=1.2)
rf.quest('shards', 'Dimensional Shards', 4, 2, [
    TIP + 'The better machines need &eDimensional Shards&7. Their ore lies underground:',
    DOT + 'Overworld: a few small veins between y -15 and y 40',
    DOT + '&eMining World&7: about three times as much, at the same height',
    DOT + 'Nether: y 2 to 40 - many more veins',
    DOT + 'The End: inside the islands, the biggest veins',
    '',
    TIP + 'You need an iron pickaxe or better. &eFortune&7 works. In a hurry? JEI (&eR&7) shows how to craft a shard from nine other materials.'],
    [item(RB + 'dimensionalshard', 16)], [rxp(60), give(RB + 'dimensionalshard', 8)], deps=['wrench'])
rf.quest('infuser', 'The Machine Infuser', 6, 2, [
    TIP + 'The &eMachine Infuser&7 makes other machines better. An infused machine needs less power, works faster or reaches further.',
    '',
    step(1, 'Give the infuser power.'),
    step(2, 'Put shards into one slot and the machine into the other.'),
    step(3, 'Wait. 256 shards infuse a machine completely, but every shard helps.'),
    '',
    TIP + 'Hover over a machine to see how far it is infused. Good first choices: the coal generator (up to twice the power) and the crafter (half the cost).'],
    [item(RB + 'machine_infuser')], [give(RB + 'dimensionalshard', 16)], deps=['shards', 'cell'])
rf.quest('infused', 'Infused Gems', 4, 3.6, [
    TIP + 'Eight shards around a diamond or an ender pearl make an &eInfused Diamond&7 or an &eInfused Ender Pearl&7.',
    TIP + 'The big machines are built from them: blazing generators, advanced cells and the modules for flying.'],
    [item(RB + 'infused_diamond'), item(RB + 'infused_enderpearl')], [give('minecraft:diamond', 2)], deps=['shards'], optional=True)

# ----- power
rf.quest('cells', 'Bigger Cells', 10, -4.5, [
    TIP + 'Craft four &ePower Cores&7 around a cell to upgrade it. The energy inside is kept.',
    DOT + 'Tier 1: 500,000 RF, 250 RF per tick and side',
    DOT + 'Tier 2: 4 million RF, 1,000 RF per tick and side',
    DOT + 'Tier 3: 20 million RF, 4,000 RF per tick and side',
    '',
    TIP + 'All tiers can stand in the same battery (up to 729 blocks), and every further cell makes it faster.'],
    [item(RP + 'cell2')], [crate('common')], deps=['cell'])
rf.quest('dimcell', 'Power Without Cables', 12, -5.9, [
    TIP + '&eDimensional Cells&7 share one store of energy over any distance - even between dimensions. One stands at your generators, the next one at your far-away machines.',
    '',
    step(1, 'Put a &ePowercell Card&7 into the left slot of the first cell. This starts a network. Leave the card inside.'),
    step(2, 'Put a second card into the slot &eLink&7. Now it carries the same network.'),
    step(3, 'Put that card into the left slot of the second cell.'),
    step(4, 'Set the sides with the buttons &eIn&7 and &eOut&7, or side by side with the wrench.'),
    '',
    TIP + 'Energy from far away costs a few percent. Infusing the cells makes that cheaper.'],
    [item([RP + 'dimensionalcell_simple', RP + 'dimensionalcell', RP + 'dimensionalcell_advanced'], 2), item(RP + 'powercell_card', 2)],
    [crate('rare')], deps=['cells'])
rf.quest('agitator', 'Blazing Rods', 14, -5.9, [
    TIP + 'The &eBlazing Agitator&7 stirs normal blaze rods until they become &eBlazing Rods&7, the fuel of the Blazing Generator. It needs only a little power.',
    '',
    TIP + 'The first rod takes about eleven minutes and is still weak. The trick: a &efinished rod&7 makes the fresh rods right beside it &emuch&7 better, and faster too.',
    TIP + 'So keep your best rod in the middle - switch on its &elock button&7 - and put fresh blaze rods around it. Swap it for a better one after every round.'],
    [item(RP + 'blazing_agitator'), item(RP + 'blazing_rod', 4)], [give('minecraft:blaze_rod', 8)], deps=['dimcell'])
rf.quest('blazing', 'The Blazing Generator', 16, -5.9, [
    TIP + 'Up to four Blazing Rods burn in the &eBlazing Generator&7. Every rod has a &epower&7 and a &eduration&7 - hold Shift over it to see both.',
    TIP + 'It needs about half a minute to reach full power.',
    '',
    TIP + OOPS + 'the rods burn down even when nobody takes the energy. Connect big power cells before you start it. And a rod that was not agitated to the end is gone after a second.'],
    [item(RP + 'blazing_generator')], [crate('rare'), rxp(100)], deps=['agitator'])
rf.quest('rods', 'Better Rods', 18, -5.9, [
    TIP + 'The &eBlazing Infuser&7 improves finished rods with a catalyst, up to 64 steps per rod:',
    DOT + '&eRedstone&7: more power',
    DOT + '&eNether quartz&7: burns longer',
    DOT + '&eGlowstone dust&7: mostly longer, a little stronger',
    DOT + '&eDimensional Shards&7: both',
    DOT + '&eGhast tears&7 and &enether stars&7: a big jump',
    '',
    TIP + OOPS + 'an infused rod no longer helps others in the agitator. Keep your booster rods plain.'],
    [item(RP + 'blazing_infuser')], [give('minecraft:quartz', 32)], deps=['blazing'])
rf.quest('monitor', 'Watch the Power', 12, -3.1, [
    TIP + 'Two flat blocks for the side of a power cell or any other machine with energy. Their input side has to face it - turn them with the wrench.',
    DOT + '&ePower Level&7 shows a digit from 0 to 9 and gives a redstone signal of the same strength.',
    DOT + '&ePower Monitor&7 gives a signal while the energy is between two percentages that you set in its screen.',
    '',
    TIP + 'Use it to start a generator only when the battery runs low: most RFTools machines have a &eredstone button&7 in their screen.'],
    [item([RP + 'power_level', RP + 'power_monitor'])], [rxp(50)], deps=['cells'])
rf.quest('endergenic', 'Endergenic Power', 14, -3.1, [
    TIP + 'The strongest generator of RFTools - and a puzzle for redstone fans. Two &eEndergenic Generators&7 throw an ender pearl back and forth, and every good catch makes a lot of energy.',
    '',
    step(1, 'Place two generators, &eA&7 and &eB&7. Side by side is easiest, up to 11 blocks apart is possible.'),
    step(2, 'Right-click A with the wrench, then B: now A throws to B. Do the same the other way round. The chat tells you how many ticks a pearl flies (1 to 4).'),
    step(3, 'Place a &ePearl Injector&7 directly below A and fill it with ender pearls.')],
    [item(RP + 'endergenic', 2), item(RP + 'pearl_injector')], [give('minecraft:ender_pearl', 16)], deps=['monitor'])
rf.quest('catch', 'Catch the Pearl', 16, -3.1, [
    step(1, 'A redstone pulse on B makes it &echarge&7 for 15 ticks. Only now can it catch a pearl.'),
    step(2, 'A pulse on the injector throws a pearl from A to B. A catch &eat tick 10&7 is worth the most: 25,600 RF.'),
    step(3, 'B holds the pearl now, and that costs energy. Let A charge, then throw the pearl back with another pulse on B - same timing.'),
    '',
    TIP + 'With generators side by side the throw belongs 8 ticks after the charge: exactly &eone repeater on its longest setting&7. Every further catch of the same pearl brings 5% more, up to double.',
    TIP + OOPS + 'a pearl that meets an idle generator is lost, and sometimes one simply disappears. Keep the injector filled.',
    TIP + 'Tick the box when your pearl flies.'],
    [check('My generators catch their pearls', RP + 'endergenic')], [crate('epic'), rxp(150)], icon=RB + 'infused_enderpearl', deps=['endergenic'], optional=True)
rf.quest('ender_monitor', 'The Ender Monitor', 18, -3.1, [
    TIP + 'An &eEnder Monitor&7 next to an Endergenic Generator gives a redstone pulse when something happens there: a pearl was thrown, a pearl arrived or a pearl got lost. Choose the event in its screen.',
    TIP + 'With it the generators can start each other, and a lost pearl can call the injector.'],
    [item(RP + 'ender_monitor')], [give('minecraft:ender_pearl', 8)], deps=['catch'], optional=True)

# ----- crafting
rf.quest('crafter', 'The Crafter', 10, 0, [
    TIP + 'The &eCrafter&7 crafts on its own as long as it has ingredients and power (100 RF per craft).',
    '',
    step(1, 'Click a line in the list on the left.'),
    step(2, 'Lay the recipe into the grid. JEI\'s &e+&7 button does it for you.'),
    step(3, 'Press &eApply&7. Nothing happens before that!'),
    step(4, 'Fill in the ingredients by hand, hopper or pipe. The results wait in the output slots.'),
    '',
    TIP + '&eExt&7 sends the result to the output, &eInt&7 keeps it inside as an ingredient for the next recipe. &eKeep&7 leaves one item in every slot, so nothing gets mixed up.'],
    [item(RU + 'crafter1')], [give('minecraft:crafting_table', 4), rxp(60)], deps=['cell'])
rf.quest('crafter2', 'More Recipes', 12, 0, [
    TIP + 'Tier 1 knows two recipes, &etier 2 four&7 and &etier 3 eight&7. Two crafting tables and two redstone torches upgrade a crafter - it keeps everything inside.',
    '',
    TIP + 'Example: logs to planks (&eInt&7), planks to sticks (&eInt&7), sticks and coal to torches (&eExt&7) - all in one block. Switch to &eFast&7 when it cannot keep up.'],
    [item([RU + 'crafter2', RU + 'crafter3'])], [crate('common')], deps=['crafter'])
rf.quest('filter', 'The Filter Module', 14, 0, [
    TIP + 'A &eFilter Module&7 tells a machine which items it may use. Put it into the filter slot of a crafter, a modular storage or a builder.',
    DOT + '&eSneak + right-click&7 a chest: all its items go on the list.',
    DOT + '&eSneak + right-click&7 any block: this block goes on the list.',
    DOT + '&eRight-click&7 into the air: change the list. &eExpand&7 turns an item into its tag, so one entry can mean "all ores". Black- or whitelist: your choice.'],
    [item(RB + 'filter_module')], [rxp(50)], deps=['crafter2'])
rf.quest('card', 'The Crafting Card', 16, 0, [
    TIP + 'A &eCrafting Card&7 remembers one recipe. Right-click with it, lay the recipe in and press &eUpdate&7 to fill in the result.',
    TIP + 'You need these cards later for the crafting programs of RFTools Control.'],
    [item(RB + 'crafting_card')], [rxp(40)], deps=['filter'], optional=True)

# ----- storage
rf.quest('modular', 'Modular Storage', 10, 4.5, [
    TIP + 'One block instead of a wall of chests. A &eModular Storage&7 needs a &eStorage Module&7 in its slot: tier 1 holds 100 stacks.',
    TIP + 'Search, sort and group everything in its screen.',
    '',
    TIP + 'The items live &einside the module&7. Take it out and your whole storage fits into one slot of your backpack - so do not throw it into lava.'],
    [item(RS + 'modular_storage'), item(RS + 'storage_module0')], [give('minecraft:chest', 8), rxp(60)], deps=['cell'])
rf.quest('modules', 'Bigger Modules', 12, 5.9, [
    TIP + 'Upgrade a &eStorage Module&7 with a chest, gold and quartz: tier 2 holds 200 stacks, tier 3 holds 300 and tier 4 holds &e500 stacks&7.',
    TIP + 'Your items stay inside while you upgrade.'],
    [item([RS + 'storage_module1', RS + 'storage_module2', RS + 'storage_module3'])], [crate('common')], deps=['modular'])
rf.quest('scanner', 'The Storage Scanner', 12, 3.1, [
    TIP + 'One screen for all your chests. The &eStorage Scanner&7 finds every chest, barrel and drawer up to 20 blocks away.',
    '',
    step(1, 'Give it power and move the &eradius slider&7. The list on the left fills with your storages.'),
    step(2, 'Click a storage, then an item: a whole stack flies into your inventory. &eShift + click&7 takes a single one.'),
    step(3, 'Click the &estar&7 next to a storage. New items that you or a hopper put into the scanner go to the starred ones.'),
    '',
    TIP + 'The first line shows all starred storages together. Type into the search bar (&e@minecraft&7 searches by mod) and double-click a storage to see it glow.'],
    [item(RS + 'storage_scanner')], [crate('rare'), rxp(80)], deps=['modular'])
rf.quest('remote', 'Storage in Your Pocket', 14, 3.1, [
    TIP + 'Open the scanner from far away:',
    step(1, '&eSneak + right-click&7 the scanner with a &eStorage Control Module&7.'),
    step(2, '&eSneak + right-click&7 with a &eTablet&7 opens its six slots. Put the module in.'),
    step(3, '&eRight-click&7 with the tablet: there is your storage.'),
    '',
    TIP + 'The scanner has to be in a loaded chunk (a chunk loader helps) - then it works from every dimension. With several modules in the tablet, &eHome&7 and &eEnd&7 switch between them.'],
    [item(RS + 'storage_control_module'), item([RB + 'tablet', RB + 'tablet_filled', RS + 'tablet_scanner', RU + 'tablet_screen', RU + 'tablet_redstone'])],
    [crate('rare')], icon=RB + 'tablet', deps=['scanner'])
rf.quest('done', '&9The Toolbox Is Full', 20, 0, [
    TIP + 'Your own power, machines that craft for you and one screen for all your chests. That is the heart of RFTools.',
    '',
    TIP + 'Go on with the next chapters: &eUtility&7 (screens, teleporters, spawners), &eBuilder & Control&7 (quarries, shields, programs) and &eDimensions&7.'],
    [check('My RFTools base is running', RB + 'machine_frame')], [crate('epic'), rxp(300)], icon='questsicons:quest_crown',
    deps=['cells', 'crafter2', 'scanner'], shape='star', size=1.4, hide_lines=True)


# =====================================================================================================
# Side path - RFTools Utility: screens, wireless redstone, teleporting, environment and spawner
ru = B.chapter('rftools_utility', '&9RFTools: Utility', RU + 'screen',
               ['&7Screens, wireless redstone, teleporters and machines that change the world around them.'], PATHS, 'octagon')
ru.quest('start', '&9The Smart Home', 0, 0, [
    TIP + '&eRFTools Utility&7 turns a base into a smart home: walls full of screens, lamps without redstone dust, beams that carry you across the world and machines that give everybody night vision.',
    '',
    TIP + 'The small blocks here are built on &eMachine Bases&7 (stone and gold nuggets). They are flat and stick to floors, walls and ceilings. The edge you aim at while placing is the redstone &eoutput&7. Wrong way round? The Smart Wrench turns them.'],
    [item(RB + 'machine_base', 4)], [give('minecraft:gold_nugget', 32), give('minecraft:redstone', 32)],
    icon=RU + 'screen', deps=['rftools:cell'], shape='star', size=1.3)

# ----- screens
ru.quest('screen', 'Your First Screen', 3, -5.5, [
    TIP + 'A &eScreen&7 shows everything you want to know - it only needs a controller.',
    '',
    step(1, 'Hang up the screen. Right-click it with a module to put the module in.'),
    step(2, 'Place a &eScreen Controller&7 within 32 blocks and give it power.'),
    step(3, 'Open the controller and press &eScan&7. Do that again after every new screen.'),
    '',
    TIP + OOPS + 'a screen never takes power itself. If it stays dark, the controller is empty or has not scanned.',
    TIP + 'The Smart Wrench makes screens bigger (up to 3x3 blocks) and transparent.'],
    [item(RU + 'screen'), item(RU + 'screen_controller')], [crate('common'), rxp(60)], deps=['start'])
ru.quest('text', 'Say Something', 5, -6.2, [
    TIP + 'The &eText Module&7 writes a line on the screen.',
    TIP + '&eSneak + right-click&7 the screen with &eempty hands&7 to open it: eleven slots for modules, one below the other as on the screen. The button next to a module opens its settings - text, colour, position and &elarge&7 letters.',
    '',
    TIP + 'The &eClock Module&7 shows the time in the same way.'],
    [item(RU + 'text_module')], [give(RU + 'clock_module')], deps=['screen'])
ru.quest('button', 'Press the Button', 7, -6.2, [
    TIP + 'Open doors and switch lamps from your screen:',
    step(1, 'Place a &eRedstone Receiver&7 next to the lamp or door, with its &eorange arrow&7 pointing at it.'),
    step(2, '&eRight-click&7 the receiver with a &eButton Module&7. The chat says "Channel set".'),
    step(3, 'Put the module into a screen and give the button a name.'),
    '',
    TIP + 'Switch on &etoggle&7 in the settings of the module and the button stays pressed until the next click.'],
    [item(RU + 'button_module')], [give('minecraft:redstone_lamp', 4)], deps=['text'])
ru.quest('link', 'The Screen in Your Hand', 9, -6.2, [
    TIP + '&eSneak + right-click&7 a screen with a &eScreen Link&7 and put the link into your &eTablet&7 (sneak + right-click into the air opens its slots). Now you carry the whole screen with you, buttons included.',
    TIP + 'The screen has to be in a loaded chunk.'],
    [item(RU + 'screen_link')], [rxp(60)], deps=['button'], optional=True)
ru.quest('energy', 'Machines on the Wall', 5, -4.8, [
    TIP + '&eSneak + right-click&7 a power cell or any machine with an &eEnergy Module&7, then put the module into a screen. In its settings you choose between a bar, the number or the change per tick.',
    '',
    TIP + 'The modules for &efluids&7, &ecounters&7, &emachine information&7 and &eredstone&7 work the same way.',
    TIP + OOPS + 'normal modules reach 64 blocks in the same dimension. The &ePlus&7 modules have no limit - the other end just has to be loaded.'],
    [item([RU + 'energy_module', RU + 'energyplus_module'])], [give('minecraft:ender_pearl', 4), rxp(50)], deps=['screen'])
ru.quest('inventory', 'What Is in the Chest?', 7, -4.8, [
    TIP + 'The &eInventory Module&7 shows up to four slots of a chest or machine: the coal in your generator, the ingots of your furnace.',
    TIP + 'Sneak + right-click the chest with it and pick the slots in the settings of the module (the first slot is number 0).'],
    [item([RU + 'inventory_module', RU + 'inventoryplus_module'])], [rxp(50)], deps=['energy'])
ru.quest('storage_screen', 'A Storage Wall', 9, -4.8, [
    TIP + 'The &eStorage Control Module&7 also works on a screen. Sneak + right-click your Storage Scanner with it first.',
    DOT + 'Click one of its nine fields with an item in your hand: now it shows how many you own.',
    DOT + 'Click the item: you get a stack. &eShift + click&7: a single one.',
    DOT + 'The two buttons below put away what you hold - or everything that fits.',
    '',
    TIP + 'A &eDump Module&7 is one big button that puts all chosen items from your inventory into the scanner.'],
    [item(RS + 'dump_module')], [crate('rare')], icon=RS + 'storage_control_module', deps=['inventory'])
ru.quest('tank', 'The Tank', 11, -4.8, [
    TIP + 'An RFTools &eTank&7 holds 32 buckets. Fill it with buckets or pipes. A filled bucket in its filter slot locks it to that fluid.',
    TIP + 'Show it on your screen with a &eFluid Module&7.'],
    [item(RU + 'tank')], [give('minecraft:bucket', 4)], deps=['storage_screen'], optional=True)

# ----- redstone
ru.quest('wireless', 'Wireless Redstone', 3, -1.5, [
    TIP + 'No more redstone dust through the whole base:',
    step(1, 'Place a &eRedstone Transmitter&7 - it opens its own channel.'),
    step(2, 'Right-click the transmitter with a &eRedstone Receiver&7 in your hand: now the receiver knows the channel.'),
    step(3, 'Place the receiver wherever you want.'),
    '',
    TIP + 'All flat redstone blocks have arrows: the signal goes in at the &eblue&7 arrow and comes out only at the &eorange&7 one. Click near an edge when you place the block and the orange arrow points there. The Smart Wrench turns it.',
    TIP + 'Any distance, any dimension, as many receivers as you like. In &eanalog mode&7 the strength of the signal arrives, too.'],
    [item(RU + 'redstone_transmitter'), item(RU + 'redstone_receiver')], [crate('common')], deps=['start'])
ru.quest('thin', 'Thin Circuits', 5, -2.2, [
    TIP + 'Two of the flat redstone blocks:',
    DOT + 'The &eWire&7 carries a signal straight on - also along walls and ceilings, without any lag.',
    DOT + 'The &eLogic&7 block has three inputs and one output. In its screen you decide for every combination: output &eoff&7, &eon&7 or &ekeep&7 (stay as it was). That replaces a whole table of redstone circuits.'],
    [item(RU + 'wire', 4), item(RU + 'logic')], [give('minecraft:redstone', 32)], deps=['wireless'])
ru.quest('timing', 'Everything in Time', 7, -2.2, [
    DOT + 'The &eTimer&7 sends a pulse again and again; you type in the ticks (20 = one second). A pulse at its input starts the time from the beginning.',
    DOT + 'The &eSequencer&7 plays a pattern of 64 steps, once or in a loop.',
    DOT + 'The &eCounter&7 counts pulses and fires at the number you choose.',
    '',
    TIP + 'Farms, light shows, doors that close by themselves: these three do it.'],
    [item([RU + 'timer', RU + 'sequencer', RU + 'counter'], 2)], [rxp(60)], deps=['thin'])
ru.quest('sensor', 'Sensors', 5, -0.8, [
    DOT + 'The &eSensor&7 looks 1, 3 or 5 blocks ahead, where its &epurple arrow&7 points: is a block there, is the crop ripe, how many animals or players stand in front of it?',
    DOT + 'The &eInventory Checker&7 watches a slot of the chest at its purple arrow and gives a signal when there are more items than you typed in. The first slot is number 0.'],
    [item(RU + 'sensor'), item(RU + 'invchecker')], [rxp(60)], deps=['wireless'])
ru.quest('analog', 'Signal Strength', 7, -0.8, [
    DOT + 'The &eDigit&7 shows the strength of a signal, 0 to F (F = 15).',
    DOT + 'The &eAnalog&7 block compares its two sides A and B and multiplies or adds to the signal - a comparator that can calculate.'],
    [item([RU + 'digit', RU + 'analog'])], [rxp(40)], deps=['sensor'], optional=True)
ru.quest('redinfo', 'Redstone Remote Control', 9, -1.5, [
    TIP + 'Right-click your transmitters and receivers with the &eRedstone Information&7 to collect their channels. In the Tablet it becomes a remote control: see and switch every signal from anywhere.'],
    [item(RU + 'redstone_information')], [rxp(60)], deps=['timing', 'analog'], any_dep=True, optional=True)

# ----- teleporting
ru.quest('teleport', 'Beam Me Up', 3, 2.1, [
    TIP + 'You leave from a &eMatter Transmitter&7 and arrive at a &eMatter Receiver&7 - in the next room or in another dimension.',
    '',
    step(1, 'Give both of them power.'),
    step(2, 'Open them and type in a name, for example "Home" and "Nether base".'),
    step(3, 'Keep the two blocks above the receiver free.'),
    '',
    TIP + 'The next quest connects them.'],
    [item(RU + 'matter_transmitter'), item(RU + 'matter_receiver')], [give('minecraft:ender_pearl', 8)], deps=['start'])
ru.quest('dial', 'The Dialing Device', 5, 2.1, [
    TIP + 'The &eDialing Device&7 connects a transmitter with a receiver. Place it within 10 blocks of the transmitter and give it power.',
    '',
    step(1, 'Choose your transmitter in the upper list.'),
    step(2, 'Choose the receiver in the lower list.'),
    step(3, 'Click &eDial&7 - or &eDial Once&7 to hang up after one trip.'),
    step(4, 'Step into the beam and wait a moment.'),
    '',
    TIP + 'A trip costs 5,000 RF plus 10 RF per block, never more than 100,000. Another dimension always costs 100,000.',
    TIP + OOPS + 'too little energy on the way makes you sick, or worse. Fill the transmitter &eand&7 the receiver before you go.'],
    [item(RU + 'dialing_device')], [crate('rare'), rxp(100)], deps=['teleport'], shape='hexagon', size=1.2)
ru.quest('analyzer', 'Is It Safe?', 7, 1.4, [
    TIP + 'With a &eDestination Analyzer&7 next to the Dialing Device the button &eCheck&7 tells you whether a receiver is ready.',
    TIP + 'Next to a transmitter it colours the beam: green is safe, yellow is unknown and red means: stay here.'],
    [item(RU + 'destination_analyzer')], [rxp(60)], deps=['dial'])
ru.quest('simple', 'Quick Dial', 9, 1.4, [
    TIP + 'The &eSimple Dialer&7 connects one fixed pair with a redstone signal - a lever, a button on your screen, a pressure plate.',
    TIP + 'Before you place it, sneak + right-click the transmitter with it and then the receiver.'],
    [item(RU + 'simple_dialer')], [give('minecraft:ender_pearl', 4)], deps=['analyzer'])
ru.quest('booster', 'The Matter Booster', 7, 2.8, [
    TIP + 'The receiver at the other end has run dry? You still arrive, but the trip hurts. With a &eMatter Booster&7 right next to your transmitter you arrive safe and sound - it takes 20,000 RF from the transmitter instead.',
    TIP + 'Good for receivers far away, where nobody looks after the power.'],
    [item(RU + 'matter_booster')], [rxp(60)], deps=['dial'])
ru.quest('porter', 'The Charged Porter', 9, 2.8, [
    TIP + 'A &eCharged Porter&7 is a transmitter for your pocket.',
    step(1, 'Charge it, for example in the second slot of a coal generator or in a dimensional cell.'),
    step(2, '&eSneak + right-click&7 a Matter Receiver: this is your target.'),
    step(3, '&eRight-click&7 into the air, stand still - and you are home.'),
    '',
    TIP + 'It pays half more than a transmitter does.'],
    [item(RU + 'charged_porter')], [crate('rare')], deps=['booster'])
ru.quest('porter2', 'Many Homes', 11, 2.8, [
    TIP + 'The &eAdvanced Charged Porter&7 stores 1 million RF and remembers several receivers. Press &eHome&7 or &eEnd&7 to switch between them.',
    TIP + 'The porter in the middle of the recipe keeps its charge and its target.'],
    [item(RU + 'advanced_charged_porter')], [crate('rare'), rxp(100)], deps=['porter'])

# ----- environment and spawner
ru.quest('syringe', 'A Little Sting', 3, 5.9, [
    TIP + 'Hit the same kind of mob &eten times&7 with a &eSyringe&7 and it is full of its essence. Right-click to see how full it is.',
    TIP + 'Another kind of mob starts again at zero, so keep one syringe per mob.',
    '',
    TIP + 'Full syringes make two things possible: &eeffects&7 for your whole base and mobs from the &eSpawner&7.'],
    [item(RU + 'syringe', 2)], [give('minecraft:iron_ingot', 16)], deps=['start'])
EFFECTS = [RU + m + '_module' for m in ('featherfalling', 'glowing', 'haste', 'luck', 'nightvision', 'noteleport', 'peaceful', 'regeneration', 'saturation', 'speed', 'waterbreathing')]
ru.quest('env', 'The Environmental Controller', 5, 5.2, [
    TIP + 'One machine gives everybody around it an effect - speed, haste, night vision, regeneration ...',
    '',
    step(1, 'Craft a &eModule Template&7 (infused diamond, iron, shards).'),
    step(2, 'Add a &efull&7 syringe of the right mob and the material that JEI shows: that is your module. Speed needs a wolf, haste a pillager, luck a cat.'),
    step(3, 'Put it into the &eEnvironmental Controller&7 and give it power.'),
    step(4, 'Set the radius and the lowest and highest height (Y).'),
    '',
    TIP + OOPS + 'it starts with the heights 30 to 70. If your base is higher or lower, nothing happens until you change them. The effect itself needs up to ten seconds to appear.'],
    [item(RU + 'environmental_controller'), item(EFFECTS)], [crate('rare'), rxp(100)], deps=['syringe'])
ru.quest('effects', 'More Effects', 7, 5.2, [
    TIP + 'Up to seven modules work at the same time. A few good ones:',
    DOT + '&eNight Vision&7 (drowned), &eFeather Falling&7 (chicken), &eSaturation&7 (zombie) and &eRegeneration&7 (witch)',
    DOT + '&ePeaceful&7 (iron golem): no monsters appear in the whole area',
    DOT + '&eNo Teleport&7 (enderman): Endermen stay where they are',
    '',
    TIP + 'The power depends on the size of the area - make it only as big as your base. The list in the screen decides who gets the effects: everybody, only the named players or only mobs.'],
    [item(EFFECTS, 3)], [crate('rare')], icon=RU + 'nightvision_module', deps=['env'])
ru.quest('flight', '&9Free Flight', 9, 5.2, [
    TIP + 'The &eFlight Module&7: everybody around the controller can fly like in creative mode. Perfect for building.',
    TIP + 'It needs the &eAdvanced Module Template&7 (infused gems), ghast tears and a syringe full of ghast.',
    '',
    TIP + OOPS + 'the effect ends at the edge of the area and when the power runs out. Do not be far above the ground then.'],
    [item(RU + 'flight_module')], [crate('epic'), rxp(150)], deps=['effects'])
ru.quest('spawner', 'The Spawner', 5, 6.6, [
    TIP + 'The &eSpawner&7 makes any mob whose full syringe you put in - no monster dungeon needed. It works for animals, monsters and even for iron golems.',
    TIP + 'Every mob costs power and three kinds of matter. A cow, for example: a little &eleather&7, some &edirt&7 and a lot of &eliving matter&7 (food and plants).',
    TIP + 'Put the syringe in and its screen shows what it wants.'],
    [item(RU + 'spawner')], [give('minecraft:rotten_flesh', 32)], deps=['syringe'])
ru.quest('beamer', 'The Matter Beamer', 7, 6.6, [
    TIP + '&eMatter Beamers&7 feed the spawner. You need &ethree&7 of them, one for each kind of matter.',
    '',
    step(1, 'Place them within 8 blocks of the spawner and give them power.'),
    step(2, 'Right-click a beamer with the Smart Wrench, then the spawner. Repeat it for every beamer.'),
    step(3, 'Fill in the matter, by hand or with hoppers.'),
    step(4, 'Give every beamer a redstone signal: without it, it does nothing.')],
    [item(RU + 'matter_beamer', 3)], [give('minecraft:glowstone', 8)], deps=['spawner'])
ru.quest('spawning', 'It Lives!', 9, 6.6, [
    TIP + 'As soon as all three buffers are full enough, the mob appears in front of the spawner. Turn the spawner with the wrench if a wall is in the way.',
    TIP + 'A lever on the beamers is your off switch. Build a farm around it and you never run out of bones, leather or blaze rods.'],
    [check('My spawner made a mob', RU + 'spawner')], [crate('epic')], icon=RU + 'spawner', deps=['beamer'])
ru.quest('done', '&9The Smart Home Is Ready', 14, 0, [
    TIP + 'Screens on the walls, beams between your bases and effects for everybody. Your base now works for you.'],
    [check('My base is a smart home', RU + 'screen')], [crate('epic'), rxp(300)], icon='questsicons:quest_crown',
    deps=['energy', 'wireless', 'dial', 'env'], shape='star', size=1.4, hide_lines=True)


# =====================================================================================================
# Side path - RFTools Builder (builder, scanner, projector, chambers, vehicles, shields) and RFTools Control
rb = B.chapter('rftools_builder', '&9RFTools: Builder & Control', RL + 'builder',
               ['&7Machines that dig, build, copy and protect - and a computer that runs your base.'], PATHS, 'octagon')
rb.quest('start', '&9The Builder', 0, 0, [
    TIP + 'One block that digs quarries, builds castles, pumps lakes empty and copies whole houses: the &eBuilder&7.',
    TIP + 'What it does depends on the &ecard&7 you put in. It holds 1 million RF and is always hungry, so connect it to your power cells.',
    '',
    TIP + 'It loads the chunks it digs in by itself. Only its own chunk has to stay loaded: stay near or put a chunk loader beside it.'],
    [item(RL + 'builder')], [give('minecraft:brick', 16), rxp(80)], deps=['rftools:cell'], shape='star', size=1.3)
rb.quest('card', 'The Shape Card', 2, 0, [
    TIP + 'Right-click the &eShape Card&7 in the air to open it:',
    DOT + 'the &eshape&7: box, sphere, dome, cylinder, prism, torus, cone, arch, roof, heart ...',
    DOT + '&esolid&7 or hollow',
    DOT + '&eDim&7: the size, up to 512 blocks',
    DOT + '&eOffset&7: where it stands, counted from the Builder',
    '',
    TIP + '&eQuick way:&7 sneak + right-click the Builder with the card, then right-click two opposite corners of the area. The card fills in the rest.'],
    [item(RL + 'shape_card_def')], [give('minecraft:paper', 16)], deps=['start'])
rb.quest('build', 'Let It Build', 4, 0, [
    step(1, 'Put the card into the Builder.'),
    step(2, 'Place a &echest&7 with building blocks &edirectly above or below&7 the Builder.'),
    step(3, 'Give it power and flip a &elever&7 beside it.'),
    '',
    TIP + OOPS + 'the Builder starts at the moment the redstone signal switches on. Changed the card or ran out of blocks? Switch the lever off and on again, or press the button with the height (&eY&7) in its screen.',
    TIP + 'The &ehighlight&7 button shows you where it is working. Tick the box when your first shape stands.'],
    [check('The Builder built my first shape', RL + 'builder')], [crate('rare'), rxp(100)], icon=RL + 'builder', deps=['card'], shape='hexagon', size=1.2)

# ----- quarries and pumps
rb.quest('quarry', 'The Quarry Card', 7, -5.5, [
    TIP + 'With a &eQuarry Card&7 the Builder digs the area instead. Everything goes into the chest above or below it.',
    TIP + 'Set the area like before: a size of 32 x 60 x 32, for example, with an offset of -31 in Y, starts just below the Builder.',
    '',
    TIP + 'In the screen of the card you choose what to &evoid&7 - cobblestone, dirt, gravel ... - so the chest does not fill up with it.',
    TIP + 'This card puts dirt where the blocks were. No open hole, no monsters in the dark.'],
    [item(RL + 'shape_card_quarry')], [give('minecraft:chest', 4), rxp(80)], deps=['build'])
rb.quest('clear', 'Leave Nothing Behind', 9, -6.2, [
    TIP + 'The &eClearing&7 Quarry Card leaves air: perfect for a cellar or an underground hall. Eight glass around a Quarry Card, and with eight dirt you get the normal one back.',
    '',
    TIP + OOPS + 'the Builder does not know what you built. Check the area before you flip the lever, or a wall of your base is in the chest.'],
    [item(RL + 'shape_card_quarry_clear')], [rxp(60)], deps=['quarry'])
rb.quest('void', 'The Void Card', 11, -6.2, [
    TIP + 'The &eVoid Card&7 removes everything and keeps nothing. It is the fastest and cheapest way to flatten a hill.',
    TIP + 'Gone is gone - check the area twice.'],
    [item(RL + 'shape_card_void')], [rxp(60)], deps=['clear'], optional=True)
rb.quest('fortune', 'Fortune or Silk Touch', 9, -4.8, [
    DOT + '&eFortune&7 Quarry Card: more diamonds, coal, redstone and shards, at twice the power',
    DOT + '&eSilk Touch&7 Quarry Card: the ore blocks themselves, at three times the power',
    '',
    TIP + 'Both exist as clearing cards, too. A Fortune quarry in the &eMining World&7 also digs up plenty of &eDimensional Shards&7.'],
    [item([RL + 'shape_card_' + c for c in ('quarry_fortune', 'quarry_silk', 'quarry_clear_fortune', 'quarry_clear_silk')])],
    [crate('rare'), rxp(120)], deps=['quarry'])
rb.quest('pump', 'Pump and Pour', 11, -4.8, [
    TIP + 'The &ePump Card&7 sucks up water, lava or oil from the area, the &eLiquid Card&7 fills an area with it.',
    TIP + 'The fluid goes into - or comes from - a &etank&7 directly above or below the Builder. The RFTools Tank is a good one.',
    '',
    TIP + 'A lake of lava in the Nether plus a pump: fuel for a long time.'],
    [item([RL + 'shape_card_pump', RL + 'shape_card_pump_clear', RL + 'shape_card_liquid'])], [give('minecraft:bucket', 4), rxp(60)], deps=['fortune'])

# ----- shapes, scans, holograms
rb.quest('composer', 'New Shapes', 7, -2.2, [
    TIP + 'The &eComposer&7 makes one card out of several: &eadd&7 a second shape, &esubtract&7 it or keep only where both &eintersect&7.',
    TIP + 'Sphere minus a smaller sphere minus a box: your first dome with a door. The big preview in its screen can be turned with the mouse.'],
    [item(RL + 'composer')], [give(RL + 'shape_card_def', 2)], deps=['build'])
rb.quest('scan', 'The Scanner', 9, -2.2, [
    TIP + 'The &eScanner&7 reads a real building into a card.',
    step(1, 'Put a Shape Card into the slot at the top: its size and offset are the area. The letters N, E, S, W, U and D move it.'),
    step(2, 'Put a second card into the slot at the bottom.'),
    step(3, 'Give it power and press &eScan&7.'),
    '',
    TIP + 'In a Builder with a chest full of the right blocks the second card builds your house again.'],
    [item(RL + 'scanner')], [rxp(80)], deps=['composer'])
rb.quest('projector', 'Holograms', 11, -2.2, [
    TIP + 'The &eProjector&7 shows a card as a hologram above itself: a model of your base, a turning globe, a plan for your next building.',
    TIP + 'Set angle, offset and size in its screen. The &eM&7 button shows real block textures, &eAuto&7 lets it turn.'],
    [item(RL + 'projector')], [crate('rare')], deps=['scan'])

# ----- space chambers and vehicles
rb.quest('chamber', 'The Space Chamber', 7, -0.8, [
    TIP + 'A &eSpace Chamber&7 marks a box in the world that you want to copy or move, with everything in it.',
    '',
    step(1, 'Mark the eight corners of the box: seven &eSpace Chamber&7 blocks and one &eSpace Chamber Controller&7.'),
    step(2, 'Right-click the controller with the Smart Wrench. The chat tells you whether it worked.'),
    step(3, '&eSneak + right-click&7 the controller with a &eSpace Card&7.')],
    [item(RL + 'space_chamber_controller'), item(RL + 'space_chamber', 7), item(RL + 'space_chamber_card')], [rxp(100)], deps=['build'])
rb.quest('copy', 'Copy, Move, Swap', 9, -0.8, [
    TIP + 'Put the Space Card into a Builder and choose what happens:',
    DOT + '&eCopy&7: builds the same again, with blocks from the chest',
    DOT + '&eMove&7: the whole room moves here - chests and machines included',
    DOT + '&eBack&7: and back again',
    DOT + '&eSwap&7: both places change',
    DOT + '&eCollect&7: only picks up the items that lie in the chamber',
    '',
    TIP + 'With &eentities&7 switched on, animals and players come along. It even works between dimensions. Try it with something small first.'],
    [check('I copied or moved a room', RL + 'space_chamber_card')], [crate('rare'), rxp(100)], icon=RL + 'space_chamber_card', deps=['chamber'])
rb.quest('mover', 'Build a Vehicle', 11, -0.8, [
    TIP + 'An elevator, a train, a flying ship: everything in a space chamber can become a &evehicle&7.',
    '',
    step(1, 'Build it in a chamber. Put a &eMover Control&7 block inside: these are the buttons for the driver.'),
    step(2, 'Put the Space Card and a &eVehicle Card&7 into the &eVehicle Builder&7, give it a name and press &eCreate&7.')],
    [item(RL + 'vehicle_builder'), item(RL + 'vehicle_card'), item(RL + 'mover_control')], [rxp(100)], deps=['copy'])
rb.quest('ride', 'All Aboard!', 13, -0.8, [
    TIP + '&eMovers&7 are the stops. Place them in a straight line, up to 128 blocks apart, and give every one a name.',
    '',
    step(1, 'Place a &eMover Controller&7 next to one of the movers, give it power and press &eScan&7.'),
    step(2, 'Put the Vehicle Card into a mover: your vehicle appears.'),
    step(3, 'Choose the vehicle and a stop in the controller and press &eMove&7 - or get in and use the control block.'),
    '',
    TIP + 'The space around the stops has to be free.'],
    [item(RL + 'mover', 2), item(RL + 'mover_controller')], [crate('epic'), rxp(150)], deps=['mover'])

# ----- shields
rb.quest('shield', 'Raise the Shield', 7, 2.1, [
    TIP + 'The &eShield Projector&7 makes walls out of energy.',
    '',
    step(1, 'Put a Shape Card into it - a hollow dome or box works well. Or place &eShield Template&7 blocks (all of one colour) beside it as the wall.'),
    step(2, 'Give it power.'),
    step(3, 'Right-click it with the Smart Wrench: the shield is up. Do it again and it is gone.'),
    '',
    TIP + OOPS + 'a new shield lets everybody through. It needs a filter - that is the next quest.',
    TIP + 'Changed the shape? Take the shield down and raise it again.'],
    [item(RL + 'shield_block1')], [give('minecraft:obsidian', 8), rxp(100)], deps=['build'])
rb.quest('filters', 'Friend or Foe', 9, 1.4, [
    TIP + '&eFilters&7 decide who gets through. Choose a kind - hostile, passive, item, player or everything - and what happens: &ePass&7, &eSolid&7, &eDamage&7 or both (&eSolDmg&7). Then press &eAdd&7.',
    '',
    TIP + 'The list works from top to bottom and the first match counts: put "player: Pass" above "all: Solid". With a name the filter is only for this one player.',
    TIP + 'With &edamage&7 the shield becomes a monster farm. Dimensional Shards in its slot give you looting.'],
    [check('My shield knows friend and foe', RL + 'shield_block1')], [crate('rare')], icon=RL + 'shield_block1', deps=['shield'])
rb.quest('tiers', 'Bigger Shields', 11, 1.4, [
    TIP + 'Tier 1 can hold 256 blocks of shield, tier 2 already 1,024, tier 3 4,096 and tier 4 32,768 - enough for a dome over your whole base.',
    TIP + 'You upgrade the projector in the crafting grid. The bigger the shield, the more power it needs.'],
    [item([RL + 'shield_block2', RL + 'shield_block3', RL + 'shield_block4'])], [crate('epic')], deps=['filters'])
rb.quest('mimic', 'Now You See It ...', 9, 2.8, [
    TIP + 'Choose the look of your shield: &einvisible&7, a glowing &eshield&7, &etransparent&7, &esolid&7 or &emimic&7.',
    TIP + 'In mimic mode it looks like the block you put into the projector. A stone wall that only you can walk through is a very good secret door.'],
    [check('I changed the look of my shield', RL + 'blue_shield_template_block')], [rxp(60)], icon=RL + 'blue_shield_template_block', deps=['shield'], optional=True)

# ----- RFTools Control
rb.quest('control', '&9RFTools Control', 0, 5.9, [
    TIP + 'A computer for your base! With &eRFTools Control&7 you write small programs that move items, switch redstone or craft - without a single line of code: you only connect picture tiles.',
    '',
    TIP + 'Almost everything starts with a &eCard Base&7: gold nuggets, green dye and redstone.'],
    [item(RC + 'card_base', 4)], [give('minecraft:gold_nugget', 32), give('minecraft:redstone', 32)],
    icon=RC + 'processor', deps=['rftools:cell'], shape='star', size=1.3)
rb.quest('programmer', 'The Programmer', 2, 5.9, [
    TIP + 'In the &eProgrammer&7 you put a program together.',
    DOT + 'On the left are the tiles, called &eopcodes&7. Drag one onto the grid. Tiles next to each other connect.',
    DOT + 'Double-click the little arrow between two tiles to change the way.',
    DOT + 'Click a tile and set its values at the bottom.',
    DOT + 'Drop a tile on the trash can to delete it. &eCtrl + Z&7 undoes &eClear&7 and pasting.',
    '',
    TIP + 'Put a &eProgram Card&7 in and press &eSave&7. &eVal&7 looks for mistakes.'],
    [item(RC + 'programmer'), item(RC + 'program_card')], [give(RC + 'card_base', 2)], deps=['control'])
rb.quest('processor', 'The Processor', 4, 5.9, [
    TIP + 'The &eProcessor&7 runs the program. It needs:',
    DOT + 'power',
    DOT + 'at least one &eCPU core&7 in the expansion slots. Better cores run faster and use more power',
    DOT + 'your &eProgram Card&7 in one of the slots at the top',
    '',
    TIP + 'The console in its screen shows messages and errors.'],
    [item(RC + 'processor'), item([RC + 'cpu_core_500', RC + 'cpu_core_1000', RC + 'cpu_core_2000'])], [crate('rare')], deps=['programmer'])
rb.quest('first', 'Hello World', 6, 5.9, [
    TIP + 'Every program starts with an &eevent&7. Try this one:',
    step(1, 'Place the tile &eEvent: redstone on&7 and right beside it &eOperation: log message&7.'),
    step(2, 'Click the second tile and type in a message.'),
    step(3, 'Save it on the card, put the card into the processor and press a button next to it.'),
    '',
    TIP + 'The message appears in the console. Next idea: &eEvent: repeat&7 with &eOperation: set redstone&7 makes a blinking lamp.',
    TIP + 'Tick the box when your program runs.'],
    [check('My first program runs', RC + 'program_card')], [crate('rare'), rxp(120)], icon=RC + 'program_card', deps=['processor'], shape='hexagon', size=1.2)
rb.quest('memory', 'Memory and Network', 8, 5.2, [
    DOT + 'A &eRAM chip&7 gives your programs eight variables, up to 32 in total. Press the &e...&7 button beside the card to allow it to use them - and the item slots.',
    DOT + 'With a &eNetwork Card&7 the processor reaches &enodes&7 up to 8 blocks away, with the advanced card 16. Give the network a name: type &enet setup myname&7 into the console.'],
    [item(RC + 'ram_chip'), item([RC + 'network_card', RC + 'advanced_network_card'])], [rxp(80)], deps=['first'])
rb.quest('node', 'Nodes', 10, 5.2, [
    TIP + 'A &eNode&7 is an arm of your processor. Place it next to a chest, a tank or a door.',
    TIP + 'Open it and type in the &echannel&7 (the name of your network) and a &enode name&7 like "ores". In your programs you can now choose this node together with one of its sides.'],
    [item(RC + 'node')], [give(RC + 'card_base', 4)], deps=['memory'])
rb.quest('autocraft', 'Crafting on Request', 12, 5.2, [
    TIP + 'The &eCrafting Station&7 shows everything your processor can craft. Choose an item, and your program makes it in the &eWorkbench&7.',
    '',
    step(1, 'Place both next to the processor, and a chest with &eCrafting Cards&7: your recipes.'),
    step(2, 'Start the program with &eEvent: craft&7 and choose this chest as its inventory.'),
    step(3, 'Get the ingredients from your storage, push them to the workbench and take out the result.'),
    step(4, 'End with &eOperation: mark craft ok&7.'),
    '',
    TIP + 'The hardest program of all. If you only want one thing without end, a Crafter is easier.'],
    [item(RC + 'workbench'), item(RC + 'craftingstation')], [crate('epic'), rxp(200)], deps=['node'])
rb.quest('modules', 'Programs on Your Screens', 8, 6.6, [
    TIP + 'Four modules bring the processor to an RFTools screen. Sneak + right-click the processor with one, then put it into the screen.',
    DOT + '&eVariable&7: shows a value',
    DOT + '&eInteraction&7: a button that sends a signal to your program',
    DOT + '&eConsole&7: the messages',
    DOT + '&eVector Art&7: pictures that your program draws (needs a &eGraphics Card&7)'],
    [item([RC + 'variable_module', RC + 'interaction_module', RC + 'console_module', RC + 'vectorart_module'])], [rxp(80)], deps=['first'])
rb.quest('token', 'Tokens', 10, 6.6, [
    TIP + 'A &eToken&7 is a piece of paper for programs: they can write a number, a text or an item on it and read it again later. Use it as a ticket, a key or a lottery number.',
    TIP + 'And if two processors want to talk to each other, link them with a &eNetwork Identifier&7.'],
    [item(RC + 'token')], [rxp(60)], deps=['modules'], optional=True)
rb.quest('multitank', 'Four Fluids, One Tank', 12, 6.6, [
    TIP + 'The &eMulti Tank&7 holds four different fluids at once. Only a processor can fill and empty it, buckets do not work.'],
    [item(RC + 'tank')], [rxp(60)], deps=['token'], optional=True)
rb.quest('done', '&9Architect and Programmer', 15.5, 2.1, [
    TIP + 'You dig without a pickaxe, build without a ladder and let your base think for itself. There is not much left that you still have to do by hand.'],
    [check('The Builder does the work now', RL + 'builder')], [crate('epic'), rxp(300)], icon='questsicons:quest_crown',
    deps=['fortune', 'projector', 'copy', 'filters', 'first'], shape='star', size=1.4, hide_lines=True)


# =====================================================================================================
# Side path - RFTools Dimensions
rd = B.chapter('rftools_dimensions', '&9RFTools: Dimensions', RD + 'dimension_builder',
               ['&7Write your own worlds - and never let them run out of power.'], PATHS, 'octagon')
rd.quest('start', '&9Worlds of Your Own', 0, 0, [
    TIP + 'With &eRFTools Dimensions&7 you make new worlds while you play: floating islands, endless caves, a land of glass under a purple sky.',
    TIP + 'What a world looks like is written on a &eDimension Tab&7. An empty one is only paper and redstone.',
    '',
    TIP + 'Before you start you need a working teleporter (&eRFTools: Utility&7) and plenty of power.'],
    [item(RD + 'empty_dimension_tab')], [give('minecraft:paper', 16), give('minecraft:redstone', 32)],
    icon=RD + 'dimension_builder', deps=['rftools_utility:dial'], shape='star', size=1.3)
rd.quest('enscriber', 'The Enscriber', 2, 0, [
    TIP + 'The &eEnscriber&7 writes &edimlets&7 onto a tab. A dimlet is one property of a world: the shape of the land, a biome, the colour of the sky ...',
    TIP + 'You do not own a single one? Good news: for your first world you do not need any.'],
    [item(RD + 'enscriber')], [give(RB + 'dimensionalshard', 8)], deps=['start'])
rd.quest('random', 'Roll the Dice', 4, 0, [
    step(1, 'Put an empty tab into the Enscriber and leave all dimlet slots empty.'),
    step(2, 'Type in a name: only small letters, numbers and &e_&7.'),
    step(3, 'Press &eStore&7. You get a &eRealized Dimension Tab&7.'),
    '',
    TIP + 'Everything you leave out is rolled by chance, so nobody knows what waits there. Hold Shift over the tab to see what your world will cost.'],
    [item(RD + 'realized_dimension_tab')], [rxp(80)], deps=['enscriber'])
rd.quest('builder', 'The Dimension Builder', 6, 0, [
    TIP + 'Put the tab into the &eDimension Builder&7 and give it power. Hold Shift over the tab to watch the progress. At 100% your world exists.',
    TIP + 'From now on the builder feeds it, because every dimension eats power, day and night. Bigger wishes, bigger hunger.',
    '',
    TIP + OOPS + 'a dimension without power &ckills everybody inside&7. Leave the tab in the builder, keep the builder loaded (chunk loader!) and connect it to big power cells.'],
    [item(RD + 'dimension_builder')], [crate('rare'), rxp(150)], deps=['random'], shape='hexagon', size=1.2)
rd.quest('monitor', 'How Much Is Left?', 6, -1.6, [
    TIP + 'Take a &eDimension Monitor&7 with you. In one of your dimensions its tooltip shows the power that is left.',
    TIP + 'Below 9% you get slow and weak, below 2% it gets much worse. At zero it is over. When you feel it: leave!'],
    [item(RD + 'dimension_monitor')], [rxp(60)], deps=['builder'])
rd.quest('probe', 'Sleep Mode', 6, 1.6, [
    TIP + 'Place an &eActivity Probe&7 in your dimension on your first visit. From then on it uses no power while nobody is there and nothing in it is loaded.',
    TIP + 'The cheapest way to own many worlds.'],
    [item(RD + 'activity_probe')], [rxp(60)], deps=['builder'])
rd.quest('travel', 'The First Step', 8, 0, [
    TIP + 'On the arrival platform a charged &eMatter Receiver&7 is already waiting. It has the name of your dimension: choose it in your Dialing Device and step into the beam. The trip costs 100,000 RF.',
    '',
    TIP + OOPS + 'nobody built a way back! Take a charged &eCharged Porter&7 with your home as its target - or a transmitter, a dialing device and power.',
    TIP + 'Tick the box when you are back home.'],
    [check('I visited my own dimension', RU + 'matter_receiver')], [crate('rare'), rxp(200)], icon=RU + 'matter_receiver', deps=['builder'])
rd.quest('phased', 'Life Insurance', 8, -1.6, [
    TIP + 'A charged &ePhased Field Generator&7 keeps you alive when the power of a dimension runs out. One million RF last for about eight minutes - time to run.',
    TIP + 'It only works in your &ehotbar&7, not in the rest of your inventory.'],
    [item(RD + 'phased_field_generator')], [crate('rare')], deps=['monitor'])
rd.quest('huts', 'Lost Knowledge', 10, 0, [
    TIP + 'To choose your dimlets yourself you need &eLost Knowledge&7 first.',
    DOT + 'In RFTools dimensions there are small huts with a chest full of it, sometimes with a finished dimlet. They are rare - fly over the land and look for them.',
    DOT + 'Every tenth &eEnderman&7 drops one, in any dimension.',
    DOT + 'Loot chests hold some, too - best are strongholds, bastions, ancient cities and end cities.'],
    [item([RD + k + '_lost_knowledge' for k in ('common', 'uncommon', 'rare', 'legendary')], 2)], [rxp(100)], deps=['travel'])
rd.quest('blobs', 'Dimensional Blobs', 10, 1.6, [
    TIP + '&eDimensional Blobs&7 live only in RFTools dimensions and drop &eessences&7. The small ones have 30 health, the rare ones 250 and the legendary ones 5,000.',
    TIP + OOPS + 'near them you get hungry and weak, the big ones poison you. They heal as long as the dimension has power.',
    '',
    TIP + 'No blobs far and wide? A few random worlds have none. Make another one.'],
    [kill(RD + 'dimensional_blob_common', 3, RD + 'common_essence')], [crate('rare'), rxp(120)], icon=RD + 'common_essence', deps=['travel'])
rd.quest('researcher', 'The Researcher', 12, 0, [
    TIP + 'Put Lost Knowledge into the &eResearcher&7 and give it power. After a moment you know &ewhich&7 dimlet it belongs to. It is a matter of luck, and the same one can come twice.',
    TIP + 'If you put in a finished dimlet or a full absorber instead, you learn exactly this one.'],
    [item(RD + 'researcher')], [rxp(100)], deps=['huts'])
rd.quest('empty', 'Empty Dimlets', 12, -1.6, [
    TIP + 'Four paper and a Dimensional Shard make an &eEmpty Dimlet&7. Every kind has its own one: with cobblestone and dirt it becomes an empty &eterrain&7 dimlet, with clay and redstone an empty &ebiome&7 dimlet, and so on. JEI shows them all.'],
    [item(RD + 'empty_dimlet', 4)], [give(RB + 'dimensionalshard', 16)], deps=['huts'])
rd.quest('holder', 'The Dimlet Workbench', 14, 0, [
    TIP + 'Place a &eKnowledge Holder&7 right next to a &eDimlet Workbench&7 and put your researched knowledge into the holder.',
    TIP + 'The workbench now lists every dimlet that you can make. The button &eAll&7 shows the others, too.'],
    [item(RD + 'knowledge_holder'), item(RD + 'dimlet_workbench')], [crate('rare')], deps=['researcher'])
rd.quest('parts', 'Memory and Energy', 14, 1.6, [
    TIP + 'Every dimlet needs a &eMemory Module&7 and an &eEnergy Module&7. The common ones are made of redstone, glowstone, a shard and lapis or redstone blocks.',
    TIP + 'Rarer dimlets want better modules. You upgrade them with the essences of the blobs.'],
    [item(RD + 'part_memory_0', 2), item(RD + 'part_energy_0', 2)], [rxp(100)], deps=['researcher', 'blobs'])
KINDS = ('terrain', 'attribute', 'feature', 'structure', 'biome', 'biome_category', 'biome_controller', 'block', 'fluid', 'tag', 'time', 'sky', 'mob', 'weather', 'effect')
rd.quest('dimlet', 'Your First Dimlet', 16, 0, [
    TIP + 'Click a dimlet in the list of the workbench: the grid lights up and shows where everything belongs - the empty dimlet of the right kind, the modules and an essence. Then press &eCreate&7.'],
    [item([RD + k + '_dimlet' for k in KINDS])], [crate('epic'), rxp(200)], icon=RD + 'terrain_dimlet', deps=['holder', 'parts', 'empty'])
rd.quest('absorber', 'Absorbers', 16, 1.6, [
    TIP + 'Some dimlets want a sample of the real thing. The absorbers collect it:',
    DOT + 'the &eBlock Absorber&7 eats 256 blocks of the kind below it',
    DOT + 'the &eFluid Absorber&7 does the same with a lake',
    DOT + 'the &eBiome Absorber&7 has to stand in the biome for about four minutes',
    DOT + 'the &eStructure Absorber&7 has to stand inside the structure',
    '',
    TIP + 'A full one goes into the Dimlet Workbench - or into the Researcher first.'],
    [item([RD + k + '_absorber' for k in ('block', 'fluid', 'biome', 'structure')])], [rxp(100)], deps=['parts'])
rd.quest('knowledge', 'Rare Knowledge', 16, -1.6, [
    TIP + 'Nine common Lost Knowledge make an &euncommon&7 one, nine uncommon a &erare&7 one and nine rare a &elegendary&7 one. The rarest dimlets hide there.'],
    [item([RD + k + '_lost_knowledge' for k in ('uncommon', 'rare', 'legendary')])], [crate('rare')], icon=RD + 'legendary_lost_knowledge', deps=['empty'], optional=True)
rd.quest('design', 'Made to Order', 18, 0, [
    TIP + 'Now write a world the way &eyou&7 want it. Put your dimlets into the Enscriber, from left to right:',
    DOT + 'one &eterrain&7, one &etime&7 and one &ebiome controller&7 at most',
    DOT + 'a &eblock&7, &efluid&7 or &eattribute&7 dimlet goes right &ebefore&7 the terrain or feature that it changes: glass before islands makes islands of glass',
    DOT + '&eEfficiency&7 makes the world cheaper to run',
    '',
    TIP + 'The word below the slots says &aOk&7 or &cError&7 - hover over it to read why. What you leave out is still rolled by chance.'],
    [check('I designed a dimension', RD + 'realized_dimension_tab')], [crate('epic'), rxp(250)], icon=RD + 'realized_dimension_tab', deps=['dimlet'])
rd.quest('editor', 'The Dimension Editor', 18, -1.6, [
    TIP + 'The &eDimension Editor&7 changes a finished world: a new sky, other weather, effects, peaceful or cheaper. Put in the tab, a dimlet and power.',
    DOT + 'A &eMatter Receiver&7 instead of the dimlet brings back a lost arrival receiver.',
    DOT + '&eTNT&7 deletes the dimension. Everybody has to be out of it.'],
    [item(RD + 'dimension_editor')], [rxp(120)], deps=['design'], optional=True)
rd.quest('digits', 'Twins', 18, 1.6, [
    TIP + 'The same dimlets always belong to the same world. Want a second one with the same properties? Add a &eDigit Dimlet&7: it does nothing, but it makes the row of dimlets a new one.'],
    [item(RD + 'digit_dimlet')], [rxp(60)], deps=['design'], optional=True)
rd.quest('done', '&9Maker of Worlds', 20.5, 0, [
    TIP + 'From a lump of coal to your own universe. You know the whole RFTools collection now - and somewhere out there is a world that nobody but you has ever seen.'],
    [check('This world is mine', RD + 'dimension_builder')], [crate('legendary'), rxp(500)], icon='questsicons:quest_crown',
    deps=['design'], shape='star', size=1.4)

# ----- the pointer from chapter 3, like the one to Energized Power
CH['industry'].quest('rft_pointer', 'RFTools', 2, 6.5, [
    TIP + '&eRFTools&7 is a whole toolbox: wireless power, crafters, a storage you can search, screens, teleporters, a machine that builds and digs, and dimensions of your own.',
    TIP + 'It has four side paths. Open &9RFTools&7 in the chapter list and start there.'],
    [check('Show me the way')], [rxp(20)], deps=['start'], icon=RB + 'smartwrench', optional=True, hide_lines=True)

# =====================================================================================================
# Nameless Trinkets - the last row of "Quality of Life"
NT = 'nameless_trinkets:'
q = CH['qol']
q.quest('trinkets', 'Nameless Trinkets', 0, 9.2, [
    TIP + 'More than 50 strange little things hide in the chests of the world: about every third loot chest holds one. Each of them can do something special - hover over it to read what.',
    '',
    TIP + 'Wear them in the accessory slots of your inventory. Four &eTrinket&7 slots take all of them, some also fit as a charm, belt, ring or shoes.'],
    [dict(item('#' + NT + 'nameless_trinkets_tag'), title='Any Nameless Trinket')], [crate('common'), rxp(40)], icon=NT + 'mysterious_trinket', deps=['accessories'], hide_lines=True, optional=True)
q.quest('trinket_dust', 'Magic Dust', 2, 9.2, [
    TIP + 'Many trinkets can be crafted, and all of them start with &eDubious Dust&7: an iron pickaxe, gunpowder, a redstone block, gold and iron.',
    TIP + 'Four of it with blaze rods, glowstone and quartz make &eGlowing Dust&7. With eyes of ender and netherite scrap you get &eUltimate Dust&7.'],
    [item(NT + 'dubious_dust')], [give('minecraft:gunpowder', 8), rxp(40)], deps=['trinkets'], optional=True)
q.quest('trinket_magnet', 'It Kinda Works!', 4, 9.2, [
    TIP + 'The &eBroken Magnet&7 pulls items to you, the &eExperience Magnet&7 pulls experience. Together with Glowing Dust they become the &eSuper Magnet&7: more range, both at once.'],
    [item([NT + 'broken_magnet', NT + 'experience_magnet', NT + 'super_magnet'])], [rxp(60)], deps=['trinket_dust'], optional=True)
q.quest('trinket_recycle', 'One More Try', 6, 9.2, [
    TIP + 'You found a trinket that you do not need? Right-click an &eamethyst block&7 with it: it breaks into an &eUnknown Fragment&7.',
    TIP + 'Nine fragments make a &eMysterious Trinket&7. Use it and get a random one - with a little luck even one more trinket slot.'],
    [item(NT + 'unknown_fragment')], [give(NT + 'unknown_fragment', 3)], deps=['trinket_magnet'], optional=True)
q.quest('trinket_wings', '&bEthereal Wings', 8, 9.2, [
    TIP + 'Feathers, glass panes, a phantom membrane and Glowing Dust: with the &eEthereal Wings&7 you fly like in creative mode, without fireworks.',
    TIP + OOPS + 'take them off in the air and you fall.'],
    [item(NT + 'ethereal_wings')], [crate('rare'), rxp(80)], deps=['trinket_recycle'], optional=True)
q.quest('trinket_crown', '&6The Crown of the Gods', 10, 9.2, [
    TIP + 'For collectors: the &eCracked Crown&7 raises all your stats by half. In the smithing table, with a nether star, it becomes &eGod\'s Crown&7.',
    TIP + 'And if you have too many trinkets, build a &eDying Star&7: feed it with them, and each one can make you stronger forever.'],
    [item([NT + 'cracked_crown', NT + 'gods_crown', NT + 'dying_star'])], [crate('epic'), rxp(150)], deps=['trinket_wings'], optional=True)
