# Dreamcraft 26.3 V1.7.3

**New: vein mining, upgradable furnaces and a choice when you join a quest team. Fixes: a server crash, the Market,
trial vaults and portals on the Nether roof.**

### New
- **Profet's Veinminer:** sneak and mine one ore, and the whole vein comes out (up to 64 blocks). Every block costs
  durability, but a vein never breaks your tool.
- **Iron Furnaces:** faster furnaces from copper to netherite. Upgrade a furnace in place: sneak and right-click it
  with an upgrade.
- **Two start quests:** "Better Together" explains quest teams, "Claim Your Land" explains claiming chunks with the map.
- **Choose how you join a quest team (Quest Icons 1.3.13):** if you bring progress the team does not have, you pick:
  combine both, take the team's, keep yours or start over together. Keeping yours and starting over need the team
  owner's OK. Rewards you already took stay taken.

### Fixes
- **Quest teams:** joining a team no longer drops your own progress, and leaving a team keeps what you did together.
- **The Market** sells everything again: flowers, mushrooms, soils and animal spawn eggs (a diamond each) next to
  seeds and saplings. It had only shown its default groups.
- **Trial vaults no longer freeze singleplayer:** opening a vault with a trial key could hang the game until you were
  kicked. The vault animation of Fancy World Animations is switched off for vaults; vaults themselves work as before.
- **No more portals on the Nether roof:** in worlds started before V1.7.0, a new Nether portal could appear on top of
  the old Nether roof. New portals are built below it again.
- **Mining dimension quest** now explains the Portal Multitool, how to craft Portal Frames (Multitool + stone brick)
  and the 2 x 3 opening.

### For servers
- **Fixed a server crash:** with the logging mod Ledger, closing a chest could crash the whole server when the player
  then left the game (an item had changed while the chest was open).
- **A much smaller log:** new land with overrun villages (The Graveyard) wrote over a million warning lines a day.
  They are counted now; world generation is unchanged.
- Operators get `/repair` (the item in your hand, or `/repair <player>`).
- The logging mod Ledger no longer stops saving when a machine's fake player (a quarry, for example) breaks blocks.
