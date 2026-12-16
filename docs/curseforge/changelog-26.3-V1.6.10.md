## Dreamcraft 26.3 V1.6.10 - Loot crates keep their loot, quest book themes

- **Loot crates keep their loot (Quest Icons 1.3.7).** Opening your last crate, or a single crate, gave you nothing
  when you had none of its loot yet, or when the loot was something that does not stack (like a sword or an elytra):
  the loot went into the crate's slot and was deleted right away. Now you always get it.
- **Quest book themes (Quest Icons 1.3.7):** the new **Theme** button in the top bar of the quest book changes its
  colours: Purple (the original look), Blue, Cyan, Green, Red, Orange, Pink, Gray, or a colour of your own.
- **Message in a Bottle (Beach Craft 3.4.12):** opening your last bottle no longer loses the empty glass bottle.
- **Quests in "4. Paths of Power":**
  - "The Spell Binding Table" and "A Book of Spells" said to hold the spell book in your offhand. It only works in the
    **Spell Book** slot at the top left of your inventory, and the quests say so now.
  - They also explain how to keep the number keys 1-9 for your items: bind the **Spell Hotbar Slot** keys in
    Options > Controls > Key Binds (search "spell hotbar").
  - The first quest of the chapter now says that a shield or food in your offhand moves your weapon's spell from
    right-click to key 1.
- The recipe book button in the inventory is hidden. It had no visible effect in this pack.
- Mod updates: Quest Icons 1.3.7 (was 1.3.6), Beach Craft 3.4.12 (was 3.4.11).

Your worlds and quest progress are kept.

### Server
- The loot crate and bottle fixes work on the server side, so a server must update too. Server and players should use
  V1.6.10.
- The server pack contains Quest Icons 1.3.7, Beach Craft 3.4.12 and the corrected quest chapter. To update an existing
  server, take these from the server pack, then restart the server:
  - replace mods/QuestIcons-*.jar with the new one;
  - replace mods/raft-*.jar with the new one;
  - replace config/questsicons/quests/chapters/power.snbt with the new one.
