# Chapter 8 - The Mystic Fields (Mystical Agriculture, Agradditions, Tiered Crystals, Customization; December 2026, user
# request: "as mainline quests that you have to play through for the Dream Star").
# Executed inside dc_quests.py before the epilogue (shares its names). Facts and numbers come from the mods' own code,
# recipes and settings for 26.3; there is no guide book for this version, so these quests are the manual.
# Layout: the required line runs along y=0; better fields above the start, gear in the middle above, machines below,
# souls and the awakened tier at the bottom right.
MA, MAD, MC = 'mysticalagriculture:', 'mysticalagradditions:', 'matc:'


def seeds(*names):
    return [MA + n + '_seeds' for n in names]


y = B.chapter('mystic', '&28. The Mystic Fields', MA + 'inferium_essence',
              ['&7Fields that grow iron, diamonds and stars.'], STORY, 'diamond')
NEWLAND = 'New ores only lie in land that nobody has seen yet. In an older world go to the &eMining World&7 or far away from home.'

# ------------------------------------------------------------------------------------------------ the required line
y.quest('start', '&2The Mystic Fields', 0, 0, [
    KEEPER + '"Iron, diamonds, even stars - in the Dream everything can grow, if you know what to feed it."',
    '',
    TIP + 'This chapter is &eMystical Agriculture&7: you turn &eInferium Essence&7 into stronger and stronger essences and plant crops that grow every resource you need.',
    TIP + 'One in five creatures leaves an &eInferium Essence&7 behind when it dies. There is also &eInferium Ore&7 between y -32 and 64 (stone pickaxe, 2 to 4 essence each).',
    TIP + NEWLAND],
    [item(MA + 'inferium_essence', 4)], [give(MA + 'inferium_essence', 12)], icon=MA + 'inferium_essence', deps=['settler:done'], shape='star', size=1.5)
y.quest('shards', 'Prosperity Shards', 1.8, -1.2, [
    TIP + '&eProsperity Ore&7 lies between y -60 and 24. You need an &eiron pickaxe&7; Fortune gives more shards.',
    TIP + 'The Nether and the End have their own prosperity ore. Both give more shards than the one at home.',
    TIP + NEWLAND],
    [item(MA + 'prosperity_shard', 8)], [give(MA + 'prosperity_shard', 4)], deps=['start'])
y.quest('seeds', 'The First Seeds', 1.8, 1.2, [
    TIP + 'Eight Inferium Essence around &ewheat seeds&7 make &eInferium Seeds&7. Plant them on farmland near water.',
    TIP + 'A ripe plant gives its essence and always one seed back, sometimes a second one. Plant every spare seed: your field is the engine of this chapter.',
    '',
    TIP + '&cBone meal is wasted&7 on mystical crops. The watering can of the next quest makes them grow.'],
    [item(MA + 'inferium_seeds')], [give(MA + 'inferium_seeds', 2)], deps=['start'])
y.quest('can', 'The Watering Can', 3.6, 1.2, [
    TIP + 'Four iron ingots, a bowl and bone meal. &eRight-click water&7 once to fill it - it never runs dry.',
    TIP + '&eHold right-click&7 on your field: the plants grow many times faster. This matters more than the size of the field.',
    TIP + 'It works on ordinary crops, too.'],
    [item([MA + n + 'watering_can' for n in ('', 'inferium_', 'prudentium_', 'tertium_', 'imperium_', 'supremium_')])], [rxp(60)], icon=MA + 'watering_can', deps=['seeds'])
y.quest('crystal', 'A Crystal of Power', 3.6, -1.2, [
    TIP + 'An &eInfusion Crystal&7 turns four essences into one of the next tier. You make the first one in three steps:',
    '&e1. &7four shards around a diamond: &eProsperity Gemstone',
    '&e2. &7the gemstone and two Inferium Essence: &eInferium Gemstone',
    '&e3. &7the gemstone in the middle, four Inferium Essence and four shards around it: &eInferium Crystal',
    '',
    TIP + 'The crystal stays in the crafting grid. It is good for 256 crafts, so make a new one in time: the whole chapter uses up about thirteen of them. The &eMaster Infusion Crystal&7 further on never wears out.'],
    [item(MC + 'inferium_crystal')], [rxp(100), give(MA + 'prosperity_shard', 4)], deps=['shards', 'seeds'])
y.quest('prudentium', 'Prudentium', 5.4, 0, [
    TIP + 'The crystal in the middle, one Inferium Essence on each of its four sides: that is one &ePrudentium Essence&7, tier 2.',
    TIP + 'Every tier works like this: four become one. Going back is possible as well: one essence gives four of the tier below.'],
    [item(MA + 'prudentium_essence', 4)], [rxp(80)], deps=['crystal', 'can'])
y.quest('altar', '&dThe Infusion Altar', 7.2, 0, [
    TIP + 'All other seeds are made on the &eInfusion Altar&7. Place it on open ground: &eghost pedestals&7 show where the eight &eInfusion Pedestals&7 belong - three blocks away in the four directions, two and two blocks away on the diagonals. With shaders the ghosts are small.',
    TIP + 'How to use it: the seed goes on the altar, the other eight items on the pedestals, in any order. Then right-click the altar with the &eWand&7 (or give it a redstone signal) and wait five seconds.',
    TIP + 'JEI shows every infusion: press &eR&7 on a seed.'],
    [item(MA + 'infusion_altar'), item(MA + 'infusion_pedestal', 8), item(MA + 'wand')], [crate('common'), rxp(100)], deps=['prudentium'], shape='octagon', size=1.4)
y.quest('first', 'Grow Anything', 9, 0, [
    TIP + 'Every infusion starts with a &eProsperity Seed Base&7: four shards around wheat seeds.',
    TIP + 'Then you need four times the thing you want to grow and four essences of the seed\'s tier. Look at the seed: its tier is written on it.',
    TIP + 'Begin with something simple from tier 1 or 2: &estone, wood, dirt, coal, dye, nature&7 or one of the four elements &eair, earth, water, fire&7.'],
    [item(seeds('air', 'earth', 'water', 'fire', 'stone', 'dirt', 'wood', 'ice', 'deepslate', 'nature', 'dye', 'nether', 'coral', 'honey', 'coal',
                'amethyst', 'silicon', 'sulfur', 'aluminum', 'saltpeter'))],
    [give(MA + 'prosperity_seed_base', 2), rxp(120)], icon=MA + 'prosperity_seed_base', deps=['altar'])
y.quest('tertium', 'Tertium', 10.8, 0, [
    TIP + 'The next crystal: the old one in the middle, four essences of the new tier and four shards around it. You keep the old one. The &ePrudentium Crystal&7 makes &eTertium Essence&7, tier 3.'],
    [item(MC + 'prudentium_crystal'), item(MA + 'tertium_essence', 4)], [rxp(120), give(MA + 'prosperity_shard', 4)], deps=['first'])
y.quest('metal', 'A Field of Iron', 12.6, 0, [
    TIP + 'Tier 3 grows real resources: &eiron, copper, tin, lead, silver, redstone, glowstone, quartz, obsidian&7 and the drops of many monsters.',
    TIP + 'Eight iron essences make six iron ingots. JEI shows what each essence can become: press &eU&7 on it.'],
    [item(seeds('iron', 'copper', 'nether_quartz', 'glowstone', 'redstone', 'obsidian', 'prismarine', 'sculk', 'zombie', 'skeleton', 'creeper', 'spider',
                'phantom', 'rabbit', 'tin', 'bronze', 'zinc', 'brass', 'silver', 'lead'))],
    [give(MA + 'prosperity_seed_base'), rxp(150)], icon=MA + 'iron_seeds', deps=['tertium'])
y.quest('imperium', 'Imperium', 14.4, 0, [
    TIP + 'The &eTertium Crystal&7 makes &eImperium Essence&7, tier 4. One Imperium Essence is worth 64 Inferium.',
    TIP + 'Getting slow? Look at the quests above: better watering cans water a bigger area, and essence farmland gives more.'],
    [item(MC + 'tertium_crystal'), item(MA + 'imperium_essence', 4)], [rxp(180), give(MA + 'prosperity_shard', 6)], deps=['metal'])
y.quest('gold', 'Fields of Gold', 16.2, 0, [
    TIP + 'Tier 4: &egold, lapis, experience, steel, nickel, electrum, invar, ruby, sapphire&7, blaze rods, ghast tears and ender pearls.',
    TIP + 'The &eexperience&7 crop is worth a look: its essence becomes &eExperience Droplets&7.'],
    [item(seeds('gold', 'lapis_lazuli', 'end', 'experience', 'breeze', 'blaze', 'ghast', 'enderman', 'steel', 'nickel', 'electrum', 'invar', 'ruby',
                'sapphire', 'peridot', 'soulium'))],
    [give(MA + 'prosperity_seed_base'), crate('rare')], icon=MA + 'gold_seeds', deps=['imperium'])
y.quest('supremium', 'Supremium', 18, 0, [
    TIP + 'The &eImperium Crystal&7 makes &eSupremium Essence&7, tier 5: 256 Inferium in one piece.'],
    [item(MC + 'imperium_crystal'), item(MA + 'supremium_essence', 4)], [rxp(250), give(MA + 'prosperity_shard', 6)], deps=['gold'])
y.quest('diamond', 'Diamonds on a Stem', 19.8, 0, [
    TIP + 'Tier 5 grows the treasures of the deep: &ediamond, emerald, netherite, iridium, platinum&7 and wither skeleton skulls.',
    TIP + 'Nine diamond essences make one diamond. Iridium and platinum feed the great machines of &eTech Reborn&7.'],
    [item(seeds('diamond', 'emerald', 'netherite', 'wither_skeleton', 'platinum', 'iridium'))],
    [give(MA + 'prosperity_seed_base'), crate('epic')], icon=MA + 'diamond_seeds', deps=['supremium'])
y.quest('insanium', '&5Insanium', 21.6, 0, [
    TIP + 'There is one more tier. The &eSupremium Crystal&7 makes &5Insanium Essence&7: 1,024 Inferium in one piece.',
    '',
    STAR + 'an &eInsanium Gemstone&7 is one of its ingredients: a Prosperity Gemstone and two Insanium Essence. Keep one for the epilogue.'],
    [item(MC + 'supremium_crystal'), item(MAD + 'insanium_gemstone')], [crate('epic'), rxp(400)], deps=['diamond'], shape='hexagon', size=1.3, icon=MAD + 'insanium_essence')
y.quest('master', 'The Master Crystal', 21.6, -1.5, [
    TIP + 'Four Insanium Essence and four shards around the Supremium Crystal: the &eMaster Infusion Crystal&7 never breaks, works for every tier and even turns whole &eblocks&7 of essence.'],
    [item(MA + 'master_infusion_crystal')], [rxp(300)], deps=['insanium'], optional=True)
y.quest('dragon', '&dThe Dragon\'s Seed', 23.6, 0, [
    KEEPER + '"The dragon is gone, Dreamer - but what if you could grow a new beginning?"',
    '',
    TIP + 'Tier 6 crops need a &eCrux&7: a block directly &eunder&7 the farmland. The &eEnder Dragon&7 leaves eight &eDragon Scales&7 where it takes the last hit, exactly enough for both parts:',
    '&e1. &eDragon Egg Crux&7: a diamond block, four scales, four Insanium Essence (crafting table)',
    '&e2. &eDragon Egg Seeds&7: seed base, four scales, four Insanium Essence (Infusion Altar)',
    '',
    TIP + 'Strike the last blow above the island: scales that fall into the void are gone. If your dragon is dead already, set four &eEnd Crystals&7 around its portal: one in the middle of each side, on the raised stone right beside the portal, not on the outer edge. The dragon comes back, with new scales.',
    TIP + 'Fertilizer does not work on this crop, the watering can does.'],
    [item(MAD + 'dragon_egg_crux'), item(MA + 'dragon_egg_seeds')], [crate('epic'), rxp(500)], deps=['insanium', 'end:dragon'], shape='heart', size=1.4, icon=MA + 'dragon_egg_seeds')
y.quest('done', '&2Master of the Fields', 25.6, 0, [
    KEEPER + '"You no longer take from the Dream. You let it grow. Well done."',
    '',
    TIP + 'Harvest your first &eDragon Egg Essence&7. Nine make a chunk, three chunks make a &eDragon Egg&7 of your own - on a server nobody has to share the only egg any more.',
    TIP + 'With this the fields are ready for the &dDream Star&7.'],
    [item(MA + 'dragon_egg_essence')], [crate('legendary'), rxp(800), give(MA + 'mystical_fertilizer', 16)], deps=['dragon'], shape='star', size=1.7, icon=MA + 'dragon_egg_essence')

# ------------------------------------------------------------------------------------------------ better fields
y.quest('farmland', 'Essence Farmland', 1.8, 2.6, [
    TIP + 'Put an essence, dirt and &eany hoe&7 into the crafting grid (the hoe stays with you), or an essence and farmland. Nobody tramples it, and it stays farmland when it is dry. Only a block on top turns it back to dirt.',
    TIP + 'Keep water next to it all the same: on dry soil plants grow less than half as fast.',
    TIP + 'Crops on it drop a second seed and a second essence more often, best on farmland of their own tier. &eInferium&7 gives up to three times as much on Supremium Farmland.'],
    [item([MA + t + '_farmland' for t in ('inferium', 'prudentium', 'tertium', 'imperium', 'supremium')] + [MAD + 'insanium_farmland'])],
    [give(MA + 'inferium_essence', 8)], icon=MA + 'inferium_farmland', deps=['seeds'], optional=True)
y.quest('fertilizer', 'Mystical Fertilizer', 3.6, 2.6, [
    TIP + 'Four bone meal, a diamond and four Inferium Essence make four &eMystical Fertilizer&7. One of them makes a crop or a sapling grow up at once - mystical crops, too, except tier 6.',
    TIP + 'Crops sometimes drop &eFertilized Essence&7. With it instead of bone meal the recipe gives eight.'],
    [item(MA + 'mystical_fertilizer')], [give(MA + 'mystical_fertilizer', 4)], deps=['can'], optional=True)
y.quest('cans', 'Rain for Everyone', 5.4, 2.6, [
    TIP + 'Watering cans grow with your tiers: four Mystical Fertilizer and four essence ingots around the old can. The first two water 3 by 3 blocks, then 5, 7, 9 and finally &e11 by 11&7.'],
    [item([MA + t + '_watering_can' for t in ('prudentium', 'tertium', 'imperium', 'supremium')])], [rxp(120)], icon=MA + 'prudentium_watering_can', deps=['fertilizer'], optional=True)
y.quest('accelerator', 'Growth Accelerators', 7.2, 2.6, [
    TIP + 'Put &eGrowth Accelerators&7 in a column below the farmland: every one of them makes the plant above grow a little faster, day and night, without you. The higher the tier, the deeper it may sit.'],
    [item([MA + t + '_growth_accelerator' for t in ('inferium', 'prudentium', 'tertium', 'imperium', 'supremium')])], [rxp(80)], icon=MA + 'inferium_growth_accelerator', deps=['cans'], optional=True)

# ------------------------------------------------------------------------------------------------ gear and augments
y.quest('gear', 'Essence Gear', 9, -1.8, [
    TIP + 'Tools, weapons and armour of essence start from &ediamond&7 gear: two gemstones and two ingots of the tier around the old piece. Enchantments stay on it, and so do the augments.',
    TIP + 'Supremium tools never break.'],
    [item([MA + 'inferium_' + g for g in ('sword', 'pickaxe', 'axe', 'shovel', 'hoe', 'helmet', 'chestplate', 'leggings', 'boots', 'bow', 'sickle', 'scythe')])],
    [rxp(120)], icon=MA + 'inferium_pickaxe', deps=['first'], optional=True)
y.quest('table', 'The Tinkering Table', 10.8, -1.8, [
    TIP + '&eAugments&7 are extras for essence gear: a bigger mining area, speed, jump, night vision and more. Infuse them on the altar from a &eBlank Augment&7, then put them on your gear at the &eTinkering Table&7.',
    TIP + 'An augment only fits gear of at least its own tier, and you can take it out again.',
    TIP + 'Careful with &eAttack AOE&7 on a sword: it also hits &epets and villagers&7 beside your target.'],
    [item(MA + 'tinkering_table'), item(MA + 'blank_augment')], [give(MA + 'prosperity_shard', 6)], deps=['gear'], optional=True)
y.quest('scythe', 'Sickle and Scythe', 10.8, -3.2, [
    TIP + 'The &eScythe&7 harvests a whole area of ripe crops and plants them again. &eSneak&7 while you right-click: without sneaking only the plant you look at is harvested.',
    TIP + 'The &eSickle&7 cuts grass, leaves and flowers in an area.',
    TIP + 'Careful in a fight: a hit with the scythe also hurts &epets and villagers&7 beside your target.'],
    [item([MA + t + '_scythe' for t in ('diamond', 'inferium', 'prudentium', 'tertium', 'imperium', 'supremium')])], [rxp(80)], icon=MA + 'diamond_scythe', deps=['gear'], optional=True)

# ------------------------------------------------------------------------------------------------ souls
y.quest('soulium', 'Soulium', 12.6, 1.8, [
    TIP + 'Grey veins of &eSoulstone&7 lie in the Nether, with &eSoulium Ore&7 inside. The ore drops &eSoulium Dust&7, and Fortune gives more. Two dust and a Prosperity Ingot make a &eSoulium Ingot&7.',
    TIP + 'It only lies in parts of the Nether that nobody has seen yet. The Mining World has none.'],
    [item(MA + 'soulium_dust', 4)], [rxp(100)], deps=['tertium', 'nether:start'], optional=True)
y.quest('dagger', 'Bottled Souls', 12.6, 3.2, [
    TIP + 'Carry an empty &eSoul Jar&7 and strike the last blow with the &eSoulium Dagger&7: the soul of the creature goes into the jar. One jar holds only one kind.',
    TIP + '&eFour full jars&7 of the same creature, a &eSoulium Seed Base&7 and four essences make its seeds on the Infusion Altar: cows, zombies, blazes, wither skeletons - their crops give the drops.'],
    [item([MA + 'soulium_dagger', MA + 'passive_soulium_dagger', MA + 'hostile_soulium_dagger']), item(MA + 'soul_jar', 4)], [give(MA + 'soulium_dust', 4), rxp(120)], icon=MA + 'soulium_dagger', deps=['soulium'], optional=True)

# ------------------------------------------------------------------------------------------------ machines
y.quest('machines', 'Mystical Machines', 14.4, 1.8, [
    TIP + 'The &eMachine Frame&7 is the start of all machines of this mod. They burn coal like a furnace or take &epower&7 from your cables (Tech Reborn, RFTools, Energized Power).',
    TIP + '&eMachine Upgrades&7 make them faster and widen their reach. The better ones need far more energy, too: use a power cable instead of coal then.'],
    [item(MA + 'machine_frame')], [give('minecraft:redstone', 16)], deps=['soulium'], optional=True)
y.quest('harvester', 'The Harvester', 14.4, 3.2, [
    TIP + 'The &eHarvester&7 cuts the ripe crops in front of it, plants them again and keeps the harvest inside: 3 by 3 blocks at first, up to 15 by 15 with the best upgrade.',
    TIP + 'It is your first step to a farm that runs alone: harvester beside the field, growth accelerators below, a hopper for the harvest.',
    TIP + 'It works for whoever claimed the land it stands on. So put it on your own claim: from outside it leaves the crops of a claim alone.',
    TIP + 'Do not put it on essence farmland: a block on top turns that back into dirt.'],
    [item(MA + 'harvester')], [crate('common'), rxp(150)], deps=['machines'], optional=True)
y.quest('reprocessor', 'The Seed Reprocessor', 16.2, 1.8, [
    TIP + 'Too many seeds? The &eSeed Reprocessor&7 turns each one into &etwo&7 essences.'],
    [item(MA + 'seed_reprocessor')], [rxp(100)], deps=['machines'], optional=True)
y.quest('infuser', 'The Ore Infuser', 16.2, 3.2, [
    TIP + 'The &eOre Infuser&7 turns essence and stone into &eore&7.',
    TIP + 'Worth it for &ediamonds, emeralds, copper and lapis&7: mined with &eFortune III&7 the ore gives about twice as much as the crafting table. Iron and gold give more on the crafting table.'],
    [item(MA + 'ore_infuser')], [rxp(100)], deps=['machines'], optional=True)

# ------------------------------------------------------------------------------------------------ beyond
y.quest('enchanter', 'The Enchanter', 18, 1.8, [
    TIP + 'The &eEnchanter&7 writes exactly the enchantment you choose on your gear. Each level costs 64 &eExperience Essence&7 and a few matching items: press &eU&7 on the Enchanter in JEI.',
    TIP + '&eMystical Enlightenment&7 on an essence sword, axe or scythe is its best secret: see the next quest.'],
    [item(MA + 'enchanter')], [rxp(150)], deps=['gold', 'soulium'], optional=True)
y.quest('cognizant', 'Cognizant Dust', 18, 3.2, [
    TIP + '&eCognizant Dust&7 only falls when you kill the &eWither&7 or the &eEnder Dragon&7 with an essence weapon in your &emain hand&7 that carries &eMystical Enlightenment&7. A higher level gives more dust.'],
    [item(MA + 'cognizant_dust', 4)], [rxp(250)], deps=['enchanter'], optional=True)
y.quest('awakening', 'The Awakening', 19.8, 3.2, [
    TIP + 'The &eAwakening Altar&7 needs four pedestals and four &eEssence Vessels&7. Ten essences each of &eair, earth, water and fire&7 go into the vessels, a &eSupremium Block&7 on the altar and one Cognizant Dust on every pedestal.',
    TIP + 'The result is a block of &eAwakened Supremium&7, the material of the strongest gear in this mod. On the crafting table it becomes nine essences.'],
    [item(MA + 'awakened_supremium_essence')], [crate('epic'), rxp(400)], deps=['cognizant', 'supremium'], optional=True)
y.quest('witherstar', 'A Field of Stars', 23.6, 1.8, [
    TIP + 'The second crop of tier 6 grows &eNether Stars&7. Its crux needs two stars and two &eWithering Souls&7 (one Wither in three leaves one), its seeds four more stars.',
    TIP + '27 essences are one star. Beacons for everyone!'],
    [item(MAD + 'nether_star_crux'), item(MA + 'nether_star_seeds')], [crate('legendary'), rxp(600)], deps=['insanium', 'epilogue:wither'], optional=True, icon=MA + 'nether_star_seeds')
