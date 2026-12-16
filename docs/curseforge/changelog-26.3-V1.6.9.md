## Dreamcraft 26.3 V1.6.9 - The Cooking Table works again

- **Cooking for Blockheads: the Cooking Table works again.** It listed the food you could make, but clicking a food
  showed no recipe ("Select an item on the right to see its recipe."), so nothing could be cooked.
  - The cause was Not Enough Recipe Book 0.5. It removed the recipe data that the Cooking Table reads.
  - Version 0.6.2 keeps that data, and the Cooking Table shows and cooks its recipes again. It also uses the
    ingredients in the fridge and counters of your kitchen.
- Mod updates:
  - Not Enough Recipe Book 0.6.2 (was 0.5).
  - ShatterLib 0.7.0-beta.5 (was 0.7.0-beta.1). Not Enough Recipe Book 0.6.2 needs it.
  - Cooking for Blockheads 26.3.0.4 (was 26.3.0.2).
- The recipe book button in the inventory keeps its old setting (Not Enough Recipe Book's TOGGLE mode, now in the new
  file `config/nerb-client.json5`). Without that file, the new version would hide the button.

Your worlds and quest progress are kept.

### Server
- The fix works on the server side, so a server must update too. Server and players should use V1.6.9.
- The server pack contains the three new jars. To update an existing server, take these from the server pack, then
  restart the server:
  - replace mods/nerb-*.jar with the new one;
  - replace mods/shatterlib-*.jar with the new one;
  - replace mods/cookingforblockheads-*.jar with the new one.
