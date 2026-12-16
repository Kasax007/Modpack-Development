package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Cooking for Blockheads cooking table (Discord, 16.12.2026: "the kitchen table won't work"). Builds a small kitchen
 * (counter, cooking table, fridge in a row), puts three wheat into the fridge and three into the player's inventory,
 * opens the table with a real right click and does what a player does in its screen: click bread in the list (the
 * menu asks the server for the recipes of bread), then shift-click it to cook as much bread as the ingredients allow.
 * Logs what the client menu received, the server's recipe displays and what the inventory and the fridge hold after.
 */
final class Cooking {
    private static final BlockPos TABLE = new BlockPos(3, 100, 1);
    private static final BlockPos FRIDGE = new BlockPos(4, 100, 1);

    private Cooking() {
    }

    static void run(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
        }).create()) {
            for (int i = 0; i < 60; i++) {
                ctx.waitTicks(20);
                if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
            }
            var srv = sp.getServer();
            srv.runCommand("time set day");
            srv.runCommand("weather clear");
            srv.runCommand("fill 0 99 -6 6 99 6 minecraft:stone");
            srv.runCommand("fill 0 100 -6 6 106 6 minecraft:air");
            srv.runCommand("setblock 2 100 1 cookingforblockheads:counter[facing=south]");
            srv.runCommand("setblock 3 100 1 cookingforblockheads:cooking_table[facing=south]");
            srv.runCommand("setblock 4 100 1 cookingforblockheads:white_fridge[facing=south]");
            srv.runCommand("clear @p");
            srv.runCommand("give @p minecraft:wheat 3");
            srv.runCommand("tp @p 3.5 100 3.5 180 35");
            ctx.waitTicks(20);
            srv.runOnServer(server -> {
                var be = server.overworld().getBlockEntity(FRIDGE);
                try {
                    Container c = (Container) be.getClass().getMethod("getContainer").invoke(be);
                    c.setItem(0, new ItemStack(Items.WHEAT, 3));
                    be.setChanged();
                    PackTest.LOG.info("[cooking] fridge: {}", c.getItem(0));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    PackTest.LOG.info("[cooking] fridge: could not fill it ({}), block entity {}", e, be);
                }
                PackTest.LOG.info("[cooking] server recipe displays: {}", displays(server));
            });
            ctx.waitTicks(20);
            ctx.takeScreenshot("c_01_kitchen");
            String hit = ctx.computeOnClient(mc -> mc.hitResult == null ? "null" : mc.hitResult.getType() + " " + mc.hitResult.getLocation());
            PackTest.LOG.info("[cooking] open: looking at {}", hit);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(40);
            ctx.takeScreenshot("c_02_open");
            String opened = ctx.computeOnClient(mc -> describe(mc.player.containerMenu));
            PackTest.LOG.info("[cooking] client after opening: {}", opened);
            int slot = ctx.computeOnClient(mc -> findCraftable(mc.player.containerMenu, Items.BREAD));
            PackTest.LOG.info("[cooking] bread is in list slot {}", slot);
            if (slot < 0) {
                PackTest.LOG.info("[cooking] RESULT FAIL: bread is not in the cooking table's list");
                return;
            }
            // a left click on bread in the list: the menu selects it and asks the server for the recipes of bread
            ctx.runOnClient(mc -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, slot, 0, ContainerInput.PICKUP, mc.player));
            ctx.waitTicks(30);
            ctx.takeScreenshot("c_03_bread_selected");
            String selected = ctx.computeOnClient(mc -> describe(mc.player.containerMenu));
            PackTest.LOG.info("[cooking] client after selecting bread: {}", selected);
            // a shift click on the selected bread: cook as much as possible into the inventory
            ctx.runOnClient(mc -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, slot, 0, ContainerInput.QUICK_MOVE, mc.player));
            ctx.waitTicks(30);
            ctx.takeScreenshot("c_04_after_craft");
            int[] counts = new int[3];
            srv.runOnServer(server -> {
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                counts[0] = count(p, Items.BREAD);
                counts[1] = count(p, Items.WHEAT);
                var be = server.overworld().getBlockEntity(FRIDGE);
                try {
                    Container c = (Container) be.getClass().getMethod("getContainer").invoke(be);
                    for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(Items.WHEAT)) counts[2] += c.getItem(i).getCount();
                } catch (ReflectiveOperationException | RuntimeException e) {
                    counts[2] = -1;
                }
                PackTest.LOG.info("[cooking] server menu: {}", describe(p.containerMenu));
            });
            ctx.waitTicks(5);
            PackTest.LOG.info("[cooking] after the shift click: {} bread, {} wheat in the inventory, {} wheat in the fridge",
                    counts[0], counts[1], counts[2]);
            boolean ok = counts[0] == 2 && counts[1] == 0 && counts[2] == 0;
            PackTest.LOG.info("[cooking] RESULT {}: recipes shown {}, 2 bread cooked from 3 wheat in the inventory and 3 in the fridge: {}",
                    ok ? "PASS" : "FAIL", selected.contains("recipesForSelection=null") ? "no" : "yes", ok);
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);
            ctx.takeScreenshot("c_05_closed");
            // The recipe book button of the inventory: with Not Enough Recipe Book's buttonMode TOGGLE it shows and
            // hides JEI. Screenshots before and after a click on it, and the widgets of the screen.
            ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
            ctx.waitTicks(20);
            ctx.takeScreenshot("c_06_inventory");
            String widgets = ctx.computeOnClient(mc -> {
                StringBuilder b = new StringBuilder();
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen())) {
                    b.append(w.getClass().getSimpleName()).append('@').append(w.getX()).append(',').append(w.getY())
                            .append(' ').append(w.getWidth()).append('x').append(w.getHeight()).append("; ");
                }
                return b.toString();
            });
            PackTest.LOG.info("[cooking] inventory widgets: {}", widgets);
            // a real left click on the button (window coordinates = GUI coordinates times the GUI scale)
            double[] at = ctx.computeOnClient(mc -> {
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen())) {
                    if (!(w instanceof net.minecraft.client.gui.components.ImageButton)) continue;
                    double sc = mc.getWindow().getGuiScale();
                    return new double[]{(w.getX() + w.getWidth() / 2.0) * sc, (w.getY() + w.getHeight() / 2.0) * sc};
                }
                return null;
            });
            String button = ctx.computeOnClient(mc -> recipeButton(mc));
            PackTest.LOG.info("[cooking] recipe book button: {}; JEI overlay enabled: {}", button, jeiOverlay());
            if (at == null) {
                PackTest.LOG.info("[cooking] no recipe book button to click");
                ctx.setScreen(() -> null);
                return;
            }
            ctx.getInput().setCursorPos(at[0], at[1]);
            ctx.waitTicks(2);
            ctx.getInput().pressMouse(0);
            ctx.waitTicks(20);
            ctx.takeScreenshot("c_07_inventory_after_button");
            PackTest.LOG.info("[cooking] after a click on the button: JEI overlay enabled: {}", jeiOverlay());
            ctx.getInput().pressMouse(0);   // click again: JEI keeps the overlay state in its config, leave it as it was
            ctx.waitTicks(20);
            PackTest.LOG.info("[cooking] after a second click: JEI overlay enabled: {}", jeiOverlay());
            ctx.takeScreenshot("c_08_inventory_button_again");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
        }
        PackTest.LOG.info("[cooking] done");
    }

    /**
     * Only the recipe book button of the inventory (-Pscene=recipebutton): what a real click on it does to JEI's overlay
     * toggle (read while the mouse button is held and after it is released), and what a direct press of the button does.
     */
    static void button(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
        }).create()) {
            ctx.waitTicks(100);
            ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
            ctx.waitTicks(20);
            ctx.takeScreenshot("b_01_inventory");
            String button = ctx.computeOnClient(mc -> recipeButton(mc));
            double[] at = ctx.computeOnClient(mc -> {
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen())) {
                    if (!(w instanceof net.minecraft.client.gui.components.ImageButton)) continue;
                    double sc = mc.getWindow().getGuiScale();
                    return new double[]{(w.getX() + w.getWidth() / 2.0) * sc, (w.getY() + w.getHeight() / 2.0) * sc, sc};
                }
                return null;
            });
            PackTest.LOG.info("[button] {}; JEI overlay enabled: {}", button, jeiOverlay());
            if (at == null) return;
            ctx.getInput().setCursorPos(at[0], at[1]);
            ctx.waitTicks(2);
            String under = ctx.computeOnClient(mc -> {
                double x = mc.mouseHandler.xpos() / at[2], y = mc.mouseHandler.ypos() / at[2];
                return "cursor " + mc.mouseHandler.xpos() + "," + mc.mouseHandler.ypos() + " = GUI " + x + "," + y + ", child there: "
                        + mc.gui.screen().getChildAt(x, y).map(c -> c.getClass().getSimpleName()).orElse("none");
            });
            PackTest.LOG.info("[button] {}", under);
            ctx.getInput().holdMouse(0);
            ctx.waitTicks(2);
            PackTest.LOG.info("[button] mouse held: JEI overlay enabled: {}", jeiOverlay());
            ctx.getInput().releaseMouse(0);
            ctx.waitTicks(2);
            PackTest.LOG.info("[button] mouse released: JEI overlay enabled: {}", jeiOverlay());
            ctx.waitTicks(20);
            ctx.takeScreenshot("b_02_after_real_click");
            // the button's own press, without the mouse
            String pressed = ctx.computeOnClient(mc -> {
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen())) {
                    if (!(w instanceof net.minecraft.client.gui.components.ImageButton b)) continue;
                    b.onPress(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 1, b.getY() + 1, new net.minecraft.client.input.MouseButtonInfo(0, 0)));
                    return "pressed; JEI overlay enabled: " + jeiOverlay();
                }
                return "no button";
            });
            PackTest.LOG.info("[button] direct press: {}", pressed);
            ctx.waitTicks(20);
            ctx.takeScreenshot("b_03_after_direct_press");
            String back = ctx.computeOnClient(mc -> {
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen())) {
                    if (!(w instanceof net.minecraft.client.gui.components.ImageButton b)) continue;
                    b.onPress(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 1, b.getY() + 1, new net.minecraft.client.input.MouseButtonInfo(0, 0)));
                    return "pressed again; JEI overlay enabled: " + jeiOverlay();
                }
                return "no button";
            });
            PackTest.LOG.info("[button] {}", back);
            ctx.waitTicks(20);
            ctx.takeScreenshot("b_04_after_second_press");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
        }
        PackTest.LOG.info("[button] done");
    }

    /** The recipe book button of the open screen: its sprites are the vanilla recipe book's (NERB's TOGGLE needs that). */
    private static String recipeButton(Minecraft mc) {
        for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen())) {
            if (!(w instanceof net.minecraft.client.gui.components.ImageButton)) continue;
            try {
                var f = net.minecraft.client.gui.components.ImageButton.class.getDeclaredField("sprites");
                f.setAccessible(true);
                Object sprites = f.get(w);
                boolean vanilla = sprites != null && sprites.equals(net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.RECIPE_BUTTON_SPRITES);
                return "ImageButton at " + w.getX() + "," + w.getY() + " with the recipe book sprites: " + vanilla;
            } catch (ReflectiveOperationException e) {
                return "ImageButton at " + w.getX() + "," + w.getY() + " (sprites unreadable: " + e + ")";
            }
        }
        return "none (hidden)";
    }

    /** JEI's overlay toggle (Ctrl+O), read by reflection. */
    private static String jeiOverlay() {
        try {
            Object state = Class.forName("mezz.jei.common.Internal").getMethod("getClientToggleState").invoke(null);
            return String.valueOf(state.getClass().getMethod("isOverlayEnabled").invoke(state));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "unknown (" + e + ")";
        }
    }

    /** Number of recipes and of their displays on the server, and the displays of minecraft:bread. */
    private static String displays(MinecraftServer server) {
        var rm = server.getRecipeManager();
        int recipes = 0, withDisplay = 0;
        for (var holder : rm.getRecipes()) {
            recipes++;
            int[] n = {0};
            rm.listDisplaysForRecipe(holder.id(), d -> n[0]++);
            if (n[0] > 0) withDisplay++;
        }
        int[] bread = {0};
        rm.listDisplaysForRecipe(ResourceKey.create(Registries.RECIPE, Identifier.parse("minecraft:bread")), d -> bread[0]++);
        return recipes + " recipes, " + withDisplay + " with a display, minecraft:bread has " + bread[0];
    }

    private static int count(ServerPlayer p, Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    /** Index of the list slot (a CraftableListingFakeSlot) that shows the given item, or -1. */
    private static int findCraftable(AbstractContainerMenu menu, Item item) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot s = menu.slots.get(i);
            if (!s.getClass().getSimpleName().equals("CraftableListingFakeSlot")) continue;
            try {
                Object craftable = s.getClass().getMethod("getCraftable").invoke(s);
                if (craftable == null) continue;
                ItemStack stack = (ItemStack) craftable.getClass().getMethod("itemStack").invoke(craftable);
                if (stack.is(item)) return i;
            } catch (ReflectiveOperationException e) {
                return -1;
            }
        }
        return -1;
    }

    /** Class of the menu and, for the kitchen menu, its craftables and the recipes it got for the selection. */
    static String describe(AbstractContainerMenu menu) {
        if (menu == null) return "null";
        StringBuilder s = new StringBuilder(menu.getClass().getSimpleName());
        for (String f : new String[]{"craftables", "recipesForSelection", "selectionRecipesPending", "selectedCraftable"}) {
            try {
                var field = menu.getClass().getDeclaredField(f);
                field.setAccessible(true);
                Object v = field.get(menu);
                s.append(' ').append(f).append('=');
                if (v instanceof java.util.Collection<?> c) {
                    s.append(c.size());
                    if (f.equals("craftables")) {
                        s.append(" [");
                        int k = 0;
                        for (Object o : c) {
                            if (k++ == 8) { s.append(" ..."); break; }
                            try {
                                s.append(' ').append(((ItemStack) o.getClass().getMethod("itemStack").invoke(o)).getItem());
                            } catch (ReflectiveOperationException e) {
                                s.append(" ?");
                            }
                        }
                        s.append(" ]");
                    }
                } else if (v != null && f.equals("selectedCraftable")) {
                    try {
                        s.append(((ItemStack) v.getClass().getMethod("itemStack").invoke(v)).getItem());
                    } catch (ReflectiveOperationException e) {
                        s.append('?');
                    }
                } else {
                    s.append(v);
                }
            } catch (ReflectiveOperationException e) {
                // not a kitchen menu
            }
        }
        if (Minecraft.getInstance().gui.screen() != null && menu == Minecraft.getInstance().player.containerMenu) {
            s.append(" | screen ").append(Minecraft.getInstance().gui.screen().getClass().getSimpleName());
        }
        return s.toString();
    }
}
