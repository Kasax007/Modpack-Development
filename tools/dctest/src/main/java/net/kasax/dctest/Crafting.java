package net.kasax.dctest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Crafting check (report 16.12.2026: "in the inventory nothing can be crafted, logs in the 2x2 grid show no planks").
 * Does with real mouse clicks what a player does: E opens the inventory, a click picks up a log, a click puts it into
 * the 2x2 grid, the result slot must show 4 planks, a click takes them out. Then sticks and a crafting table in the
 * 2x2 grid, shift-click crafting, and planks and a wooden pickaxe in a crafting table (3x3).
 * Singleplayer by default; with -Pserver=host:port it joins a dedicated server (the server pack, offline mode, the test
 * user must be op there, see -Puser).
 * Every check logs "[craft] CHECK name PASS|FAIL details", at the end "[craft] RESULT PASS|FAIL passed/total".
 */
final class Crafting {
    private static final List<String> failed = new ArrayList<>();
    private static int total;

    private Crafting() {
    }

    static void run(ClientGameTestContext ctx) {
        String server = System.getProperty("dc.server", "");
        if (server.isEmpty()) {
            try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
                s.setSeed("dreamcraft");
                s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                s.setAllowCommands(true);
            }).create()) {
                waitDrawn(ctx);
                sp.getServer().runOnServer(srv -> PackTest.LOG.info("[craft] singleplayer: gamerule limited_crafting = {}",
                        srv.overworld().getGameRules().get(GameRules.LIMITED_CRAFTING)));
                checks(ctx, c -> sp.getServer().runCommand(c), "singleplayer");
                sp.getServer().runOnServer(Crafting::sweep);
            }
        } else {
            PackTest.LOG.info("[craft] joining {}", server);
            ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(server),
                    new ServerData("dctest", server, ServerData.Type.OTHER), false, null));
            ctx.waitFor(mc -> (mc.player != null && mc.level != null)
                    || mc.gui.screen() instanceof net.minecraft.client.gui.screens.DisconnectedScreen, 20 * 900);
            boolean joined = ctx.computeOnClient(mc -> mc.player != null && mc.level != null);
            record("join the server", joined, joined ? "in the world" : "refused, see the disconnect reason in the log");
            if (!joined) {
                PackTest.LOG.info("[craft] RESULT FAIL {}/{} failed: {}", total - failed.size(), total, failed);
                return;
            }
            String user = ctx.computeOnClient(mc -> mc.getUser().getName());
            PackTest.LOG.info("[craft] joined as {}", user);
            ctx.waitTicks(60);
            String screen = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName());
            PackTest.LOG.info("[craft] screen after joining: {}", screen);
            ctx.setScreen(() -> null);
            waitDrawn(ctx);
            serverQuestBook(ctx);
            checks(ctx, c -> ctx.runOnClient(mc -> mc.player.connection.sendCommand(c)), "server " + server);
            ctx.runOnClient(mc -> mc.disconnect(new TitleScreen(), false));
            ctx.waitFor(mc -> mc.level == null, 20 * 120);
        }
        PackTest.LOG.info("[craft] RESULT {} {}/{} failed: {}", failed.isEmpty() ? "PASS" : "FAIL", total - failed.size(), total, failed);
    }

    /**
     * Server side (singleplayer): every log of #minecraft:logs and every plank pair of #minecraft:planks in the player's
     * 2x2 grid, through the real slotChangedCraftingGrid path (with Polymorph+ and all other mixins); then every crafting
     * recipe of the pack, built from the first item of each ingredient, must be found by the recipe manager.
     */
    private static void sweep(net.minecraft.server.MinecraftServer server) {
        var p = server.getPlayerList().getPlayers().get(0);
        var menu = p.inventoryMenu;
        for (int i = 0; i < 4; i++) menu.getSlot(1 + i).set(ItemStack.EMPTY);
        List<String> noPlanks = new ArrayList<>();
        int logs = 0;
        for (var h : BuiltInRegistries.ITEM.getTagOrEmpty(net.minecraft.tags.ItemTags.LOGS)) {
            logs++;
            menu.getSlot(1).set(new ItemStack(h.value()));
            ItemStack out = menu.getSlot(0).getItem();
            if (out.isEmpty()) noPlanks.add(BuiltInRegistries.ITEM.getKey(h.value()).toString());
            menu.getSlot(1).set(ItemStack.EMPTY);
        }
        record("every log gives something in the 2x2 grid", noPlanks.stream().allMatch(BY_DESIGN::containsKey),
                logs + " logs, without a result: " + noPlanks + " (by design: " + BY_DESIGN + ")");
        // Wood that is not in #minecraft:logs (ids ending in _log, _wood, _stem, _hyphae): a player calls it wood too.
        List<String> looseNoResult = new ArrayList<>();
        int loose = 0;
        for (var item : BuiltInRegistries.ITEM) {
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (!id.matches(".*(_log|_wood|_stem|_hyphae)") || new ItemStack(item).is(net.minecraft.tags.ItemTags.LOGS)) continue;
            loose++;
            menu.getSlot(1).set(new ItemStack(item));
            if (menu.getSlot(0).getItem().isEmpty()) looseNoResult.add(id);
            menu.getSlot(1).set(ItemStack.EMPTY);
        }
        PackTest.LOG.info("[craft] wood outside #minecraft:logs: {} items, without a 2x2 result: {}", loose, looseNoResult);
        List<String> noSticks = new ArrayList<>();
        int planks = 0;
        for (var h : BuiltInRegistries.ITEM.getTagOrEmpty(net.minecraft.tags.ItemTags.PLANKS)) {
            planks++;
            menu.getSlot(1).set(new ItemStack(h.value()));
            menu.getSlot(3).set(new ItemStack(h.value()));
            if (!menu.getSlot(0).getItem().is(Items.STICK)) noSticks.add(BuiltInRegistries.ITEM.getKey(h.value()) + " -> " + stack(menu.getSlot(0).getItem()));
            menu.getSlot(1).set(ItemStack.EMPTY);
            menu.getSlot(3).set(ItemStack.EMPTY);
        }
        record("every plank pair gives sticks in the 2x2 grid", noSticks.isEmpty(), planks + " planks, other results: " + noSticks);
        var rm = server.getRecipeManager();
        var level = server.overworld();
        int all = 0, same = 0, other = 0, special = 0, odd = 0;
        java.util.Map<String, Integer> otherMods = new java.util.TreeMap<>();
        List<String> none = new ArrayList<>(), others = new ArrayList<>(), nothing = new ArrayList<>();
        for (var h : rm.getRecipes()) {
            if (h.value().getType() != net.minecraft.world.item.crafting.RecipeType.CRAFTING) continue;
            var r = (net.minecraft.world.item.crafting.CraftingRecipe) h.value();
            if (r.isSpecial()) { special++; continue; }
            // One list of candidate items per grid cell. Shaped recipes of any class (vanilla and mods such as
            // Traveler's Backpack) have getWidth/getHeight/getIngredients; the others are laid out shapeless.
            List<List<ItemStack>> cells = new ArrayList<>();
            int w, hh;
            // RFTools wraps a shaped recipe (copy_components, syringe, dimlet cycle): the grid is that of the recipe inside.
            Object grid = inner(r);
            int[] shape = shape(grid);
            if (shape != null) {
                w = shape[0]; hh = shape[1];
                for (var oi : shapedIngredients(grid)) cells.add(oi.map(Crafting::candidates).orElse(List.of(ItemStack.EMPTY)));
            } else {
                var ings = r.placementInfo().ingredients();
                if (ings.isEmpty() || ings.size() > 9) { odd++; continue; }
                for (var i : ings) cells.add(candidates(i));
                w = cells.size() <= 4 ? 2 : 3; hh = w;
                while (cells.size() < w * hh) cells.add(List.of(ItemStack.EMPTY));
            }
            all++;
            // Try up to 64 combinations: some recipes check more than the item (a wand that takes the core, ...).
            java.util.Optional<? extends net.minecraft.world.item.crafting.RecipeHolder<?>> got = java.util.Optional.empty();
            net.minecraft.world.item.crafting.CraftingInput in = null;
            for (List<ItemStack> combo : combos(cells, 64)) {
                in = net.minecraft.world.item.crafting.CraftingInput.of(w, hh, combo.stream().map(s -> filled(r, s)).toList());
                got = rm.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, in, level);
                if (got.isPresent()) break;
            }
            if (got.isEmpty()) { none.add(h.id().identifier().toString()); continue; }
            if (((net.minecraft.world.item.crafting.CraftingRecipe) got.get().value()).assemble(in).isEmpty()) nothing.add(h.id().identifier().toString());
            if (got.get().id().equals(h.id())) { same++; continue; }
            ItemStack want = r.assemble(in), have = ((net.minecraft.world.item.crafting.CraftingRecipe) got.get().value()).assemble(in);
            if (ItemStack.isSameItemSameComponents(want, have)) same++;
            else {
                other++;
                String mine = h.id().identifier().getNamespace(), wins = got.get().id().identifier().getNamespace();
                otherMods.merge(mine + " -> " + wins, 1, Integer::sum);
                if (others.size() < 40) others.add(h.id().identifier() + " -> " + got.get().id().identifier());
            }
        }
        PackTest.LOG.info("[craft] recipe sweep: {} crafting recipes built from their ingredients: {} found, {} another recipe wins (same input), {} not found; {} special, {} without ingredients",
                all, same, other, none.size(), special, odd);
        PackTest.LOG.info("[craft] recipe sweep, another recipe wins (first 40): {}", others);
        PackTest.LOG.info("[craft] recipe sweep, another recipe wins, by mod: {}", otherMods);
        record("every crafting recipe is found by the recipe manager", none.isEmpty(), none.size() + " not found: " + (none.size() > 60 ? none.subList(0, 60) + " ..." : none));
        record("every crafting recipe gives something", nothing.isEmpty(), nothing.size() + " give nothing: " + (nothing.size() > 60 ? nothing.subList(0, 60) + " ..." : nothing));
    }

    /** Logs without a recipe of their own, on purpose. */
    private static final java.util.Map<String, String> BY_DESIGN = java.util.Map.of(
            "betternether:gloomwood_transition_log", "crafted together with a gloomwood log",
            "betternether:gloomwood_transition_stripped_log", "crafted together with a stripped gloomwood log",
            // Croptopia (Dreamcraft 1.7): the cinnamon tree is a spice tree, an axe strips the log and gives cinnamon
            "croptopia:cinnamon_log", "Croptopia: strip it with an axe for cinnamon (no planks recipe in the mod)",
            "croptopia:stripped_cinnamon_log", "Croptopia: stripped cinnamon log, no planks recipe in the mod",
            "croptopia:cinnamon_wood", "Croptopia: cinnamon wood, no planks recipe in the mod",
            "croptopia:stripped_cinnamon_wood", "Croptopia: stripped cinnamon wood, no planks recipe in the mod");

    private static List<ItemStack> candidates(net.minecraft.world.item.crafting.Ingredient i) {
        List<ItemStack> out = i.items().limit(6).map(h -> new ItemStack(h.value())).collect(java.util.stream.Collectors.toList());
        return out.isEmpty() ? List.of(ItemStack.EMPTY) : out;
    }

    /** Width and height of a shaped recipe of any class, or null. */
    private static int[] shape(Object r) {
        try {
            var c = r.getClass();
            int w = (int) c.getMethod("getWidth").invoke(r), h = (int) c.getMethod("getHeight").invoke(r);
            return shapedIngredients(r) == null ? null : new int[]{w, h};
        } catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    /** The shaped recipe inside a recipe that only wraps one, or the recipe itself. */
    private static Object inner(Object r) {
        try {
            Object v = r.getClass().getMethod("getRecipe").invoke(r);
            return v instanceof net.minecraft.world.item.crafting.ShapedRecipe ? v : r;
        } catch (ReflectiveOperationException e) {
            return r;
        }
    }

    /** A copy of the item that carries this data component of a mod. */
    private static ItemStack with(ItemStack s, String component, Object data) {
        @SuppressWarnings("unchecked")
        var type = (net.minecraft.core.component.DataComponentType<Object>) BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(net.minecraft.resources.Identifier.parse(component));
        ItemStack full = s.copy();
        full.set(type, data);
        return full;
    }

    /**
     * RFTools: the syringe has to be full of the mob the recipe names, the digit dimlet has to show the digit it names.
     * Mystical Agriculture: only a soul jar with souls in it can be emptied.
     */
    private static ItemStack filled(Object r, ItemStack s) {
        try {
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            if (id.equals("rftoolsutility:syringe")) {
                Object mob = r.getClass().getMethod("getMobId").invoke(r);
                return with(s, "rftoolsutility:syringe_data",
                        Class.forName("mcjty.rftoolsutility.modules.spawner.data.SyringeData").getConstructor(mob.getClass(), int.class).newInstance(mob, 10));
            }
            if (id.equals("mysticalagriculture:soul_jar") && r.getClass().getSimpleName().equals("SoulJarEmptyRecipe")) {
                var mob = net.minecraft.resources.Identifier.parse("mysticalagriculture:zombie");
                return with(s, "mysticalagriculture:soul_jar",
                        Class.forName("com.blakebr0.mysticalagriculture.api.components.SoulJarComponent").getConstructor(mob.getClass(), double.class).newInstance(mob, 4.0));
            }
            if (id.equals("rftoolsdim:digit_dimlet")) {
                String digit = (String) r.getClass().getMethod("getInput").invoke(r);
                Class<?> key = Class.forName("mcjty.rftoolsdim.modules.dimlets.data.DimletKey"), type = Class.forName("mcjty.rftoolsdim.modules.dimlets.data.DimletType");
                Object k = key.getConstructor(type, String.class).newInstance(type.getField("DIGIT").get(null), digit);
                return (ItemStack) Class.forName("mcjty.rftoolsdim.modules.dimlets.data.DimletTools").getMethod("getDimletStack", key).invoke(null, k);
            }
        } catch (ReflectiveOperationException e) {
            return s;
        }
        return s;
    }

    /** Shaped recipes that keep their pattern to themselves (Cucumber: tag results, upgrades that keep the damage): the grid the recipe book would lay out. */
    private static List<java.util.Optional<net.minecraft.world.item.crafting.Ingredient>> placedIngredients(Object r) {
        if (!(r instanceof net.minecraft.world.item.crafting.CraftingRecipe recipe)) return null;
        var place = recipe.placementInfo();
        if (place.isImpossibleToPlace()) return null;
        List<java.util.Optional<net.minecraft.world.item.crafting.Ingredient>> out = new ArrayList<>();
        for (int i : place.slotsToIngredientIndex()) {
            out.add(i == net.minecraft.world.item.crafting.PlacementInfo.EMPTY_SLOT ? java.util.Optional.empty() : java.util.Optional.of(place.ingredients().get(i)));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<java.util.Optional<net.minecraft.world.item.crafting.Ingredient>> shapedIngredients(Object r) {
        try {
            Object v = r.getClass().getMethod("getIngredients").invoke(r);
            if (!(v instanceof List<?> l)) return null;
            for (Object o : l) if (!(o instanceof java.util.Optional<?>)) return null;
            return (List<java.util.Optional<net.minecraft.world.item.crafting.Ingredient>>) v;
        } catch (ReflectiveOperationException e) {
            return placedIngredients(r);
        }
    }

    /** The first combinations of one candidate per cell, at most {@code max}. */
    private static List<List<ItemStack>> combos(List<List<ItemStack>> cells, int max) {
        List<List<ItemStack>> out = new ArrayList<>();
        out.add(new ArrayList<>());
        for (List<ItemStack> options : cells) {
            List<List<ItemStack>> next = new ArrayList<>();
            for (List<ItemStack> head : out) {
                for (ItemStack o : options) {
                    if (next.size() >= max) break;
                    List<ItemStack> l = new ArrayList<>(head);
                    l.add(o);
                    next.add(l);
                }
            }
            out = next;
        }
        return out;
    }

    private static void waitDrawn(ClientGameTestContext ctx) {
        for (int i = 0; i < 60; i++) {
            ctx.waitTicks(20);
            if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
        }
    }

    private static void checks(ClientGameTestContext ctx, Consumer<String> cmd, String where) {
        PackTest.LOG.info("[craft] checks in {}", where);
        cmd.accept("time set day");
        cmd.accept("weather clear");
        cmd.accept("gamemode survival @a");
        cmd.accept("fill 0 99 -6 6 99 6 minecraft:stone");
        cmd.accept("fill 0 100 -6 6 106 6 minecraft:air");
        cmd.accept("tp @a 3.5 100 3.5 180 35");
        ctx.waitTicks(40);

        // 1. 2x2 grid: one oak log -> 4 oak planks (the reported case)
        give(ctx, cmd, "minecraft:oak_log 1");
        open(ctx);
        PackTest.LOG.info("[craft] inventory screen {}, menu {}", ctx.computeOnClient(mc -> mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName()),
                ctx.computeOnClient(mc -> describe(mc.player.containerMenu)));
        click(ctx, invSlot(ctx, Items.OAK_LOG), InputConstants.MOUSE_BUTTON_LEFT);
        String carried = ctx.computeOnClient(mc -> stack(mc.player.containerMenu.getCarried()));
        PackTest.LOG.info("[craft] after a left click on the log: carried {}", carried);
        click(ctx, grid(ctx, 0), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        ctx.takeScreenshot("cr_01_log_in_2x2");
        check(ctx, "2x2 log shows planks", Items.OAK_PLANKS, 4);
        click(ctx, result(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        expectInv(ctx, "2x2 planks taken out", Items.OAK_PLANKS, 4, Items.OAK_LOG, 0);

        // 2. 2x2 grid: two planks above each other -> 4 sticks
        click(ctx, invSlot(ctx, Items.OAK_PLANKS), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, grid(ctx, 0), InputConstants.MOUSE_BUTTON_RIGHT);
        click(ctx, grid(ctx, 2), InputConstants.MOUSE_BUTTON_RIGHT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        ctx.takeScreenshot("cr_02_planks_in_2x2");
        check(ctx, "2x2 two planks show sticks", Items.STICK, 4);
        click(ctx, result(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        expectInv(ctx, "2x2 sticks taken out", Items.STICK, 4, Items.OAK_PLANKS, 2);
        close(ctx);

        // 3. 2x2 grid: four planks -> crafting table
        give(ctx, cmd, "minecraft:oak_planks 4");
        open(ctx);
        click(ctx, invSlot(ctx, Items.OAK_PLANKS), InputConstants.MOUSE_BUTTON_LEFT);
        for (int i = 0; i < 4; i++) click(ctx, grid(ctx, i), InputConstants.MOUSE_BUTTON_RIGHT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        check(ctx, "2x2 four planks show a crafting table", Items.CRAFTING_TABLE, 1);
        click(ctx, result(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        expectInv(ctx, "2x2 crafting table taken out", Items.CRAFTING_TABLE, 1, Items.OAK_PLANKS, 0);
        close(ctx);

        // 4. shift-click crafting: three logs in the grid, shift + click on the result crafts all of them
        give(ctx, cmd, "minecraft:birch_log 3");
        open(ctx);
        click(ctx, invSlot(ctx, Items.BIRCH_LOG), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, grid(ctx, 1), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        check(ctx, "2x2 birch logs show planks", Items.BIRCH_PLANKS, 4);
        int res = result(ctx);   // a shift-click: the test input cannot hold Shift for screen clicks, so send the same container click
        ctx.runOnClient(mc -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, res, 0,
                net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player));
        ctx.waitTicks(10);
        ctx.takeScreenshot("cr_03_after_shift_click");
        expectInv(ctx, "2x2 shift-click crafts all logs", Items.BIRCH_PLANKS, 12, Items.BIRCH_LOG, 0);
        close(ctx);

        // 5. crafting table (3x3): one log -> planks, then a wooden pickaxe
        cmd.accept("clear @a");
        cmd.accept("setblock 3 100 1 minecraft:crafting_table");
        cmd.accept("tp @a 3.5 100 3.5 180 35");
        ctx.waitTicks(20);
        give(ctx, cmd, "minecraft:spruce_log 1");
        cmd.accept("give @a minecraft:oak_planks 3");
        cmd.accept("give @a minecraft:stick 2");
        ctx.waitTicks(10);
        String hit = ctx.computeOnClient(mc -> mc.hitResult == null ? "null" : mc.hitResult.getType() + " " + mc.hitResult.getLocation()
                + (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? " block " + mc.level.getBlockState(b.getBlockPos()) : ""));
        PackTest.LOG.info("[craft] looking at {}", hit);
        // A right click with the log in hand, like a player. After an inventory screen the first click can go to
        // grabbing the mouse, so up to three clicks; then once more with an empty hand.
        String table = "none";
        for (int attempt = 1; attempt <= 4 && table.equals("none"); attempt++) {
            if (attempt == 4) {
                ctx.getInput().pressKey(InputConstants.KEY_9);   // hotbar slot 9 is empty
                ctx.waitTicks(5);
            }
            String hand = ctx.computeOnClient(mc -> stack(mc.player.getMainHandItem()));
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(30);
            table = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName());
            PackTest.LOG.info("[craft] right click {} with {} in hand: screen {}", attempt, hand, table);
        }
        PackTest.LOG.info("[craft] crafting table screen {}, menu {}", table, ctx.computeOnClient(mc -> describe(mc.player.containerMenu)));
        record("crafting table opens", !table.equals("none"), table);
        if (!table.equals("none")) {
            click(ctx, invSlot(ctx, Items.SPRUCE_LOG), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, grid(ctx, 4), InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            ctx.takeScreenshot("cr_04_log_in_3x3");
            check(ctx, "3x3 log shows planks", Items.SPRUCE_PLANKS, 4);
            click(ctx, result(ctx), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            expectInv(ctx, "3x3 planks taken out", Items.SPRUCE_PLANKS, 4, Items.SPRUCE_LOG, 0);
            click(ctx, invSlot(ctx, Items.OAK_PLANKS), InputConstants.MOUSE_BUTTON_LEFT);
            for (int i = 0; i < 3; i++) click(ctx, grid(ctx, i), InputConstants.MOUSE_BUTTON_RIGHT);
            click(ctx, invSlot(ctx, Items.STICK), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, grid(ctx, 4), InputConstants.MOUSE_BUTTON_RIGHT);
            click(ctx, grid(ctx, 7), InputConstants.MOUSE_BUTTON_RIGHT);
            ctx.waitTicks(10);
            ctx.takeScreenshot("cr_05_pickaxe_in_3x3");
            check(ctx, "3x3 planks and sticks show a wooden pickaxe", Items.WOODEN_PICKAXE, 1);
            click(ctx, result(ctx), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            expectInv(ctx, "3x3 pickaxe taken out", Items.WOODEN_PICKAXE, 1, Items.OAK_PLANKS, 0);
            // The Graveyard: a white bone staff from its three parts and white dye (" U ", "DM ", " L ").
            // The mod unlocks the five staff recipes once a player owns a staff (the Lich drops one),
            // and its crafting lock only lets unlocked staff recipes through.
            cmd.accept("clear @a");
            cmd.accept("give @a graveyard:black_bone_staff 1");
            ctx.waitTicks(20);
            cmd.accept("give @a graveyard:upper_bone_staff 1");
            cmd.accept("give @a graveyard:middle_bone_staff 1");
            cmd.accept("give @a graveyard:lower_bone_staff 1");
            cmd.accept("give @a minecraft:white_dye 1");
            ctx.waitTicks(10);
            Item upper = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("graveyard:upper_bone_staff"));
            Item middle = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("graveyard:middle_bone_staff"));
            Item lower = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("graveyard:lower_bone_staff"));
            Item staff = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("graveyard:white_bone_staff"));
            click(ctx, invSlot(ctx, upper), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, grid(ctx, 1), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, invSlot(ctx, BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("minecraft:white_dye"))), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, grid(ctx, 3), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, invSlot(ctx, middle), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, grid(ctx, 4), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, invSlot(ctx, lower), InputConstants.MOUSE_BUTTON_LEFT);
            click(ctx, grid(ctx, 7), InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            ctx.takeScreenshot("cr_06_bone_staff_in_3x3");
            check(ctx, "3x3 Graveyard white bone staff after owning a staff", staff, 1);
            close(ctx);
        }
        cmd.accept("setblock 3 100 1 minecraft:air");

        // 6. The Graveyard's burnt wood (burnt trees, ruined houses, gallows): a charred log -> 4 charred planks, two of
        // them -> sticks, and stripped scorched wood -> 4 scorched planks. Beach Craft 3.4.13 adds the recipes and puts
        // both planks into #minecraft:planks; before that the grid stayed empty.
        Item charredLog = item("graveyard:charred_log");
        Item charredPlanks = item("graveyard:charred_planks");
        give(ctx, cmd, "graveyard:charred_log 1");
        open(ctx);
        click(ctx, invSlot(ctx, charredLog), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, grid(ctx, 0), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        ctx.takeScreenshot("cr_08_charred_log_in_2x2");
        check(ctx, "2x2 Graveyard charred log shows planks", charredPlanks, 4);
        click(ctx, result(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        expectInv(ctx, "2x2 charred planks taken out", charredPlanks, 4, charredLog, 0);
        click(ctx, invSlot(ctx, charredPlanks), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, grid(ctx, 0), InputConstants.MOUSE_BUTTON_RIGHT);
        click(ctx, grid(ctx, 2), InputConstants.MOUSE_BUTTON_RIGHT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        check(ctx, "2x2 two charred planks show sticks", Items.STICK, 4);
        close(ctx);
        Item scorchedWood = item("graveyard:stripped_scorched_wood");
        give(ctx, cmd, "graveyard:stripped_scorched_wood 1");
        open(ctx);
        click(ctx, invSlot(ctx, scorchedWood), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, grid(ctx, 3), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        check(ctx, "2x2 Graveyard stripped scorched wood shows planks", item("graveyard:scorched_planks"), 4);
        close(ctx);

        // Diagnosis, not a check: with the game rule limited_crafting a player may only craft unlocked recipes, and
        // NERB (recipeBookMode DISABLED) unlocks none, so the 2x2 grid shows nothing at all.
        cmd.accept("gamerule limited_crafting true");
        give(ctx, cmd, "minecraft:oak_log 1");
        open(ctx);
        click(ctx, invSlot(ctx, Items.OAK_LOG), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, grid(ctx, 0), InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        ctx.takeScreenshot("cr_07_log_with_limited_crafting");
        int resultSlot = result(ctx);
        String limited = ctx.computeOnClient(mc -> stack(mc.player.containerMenu.getSlot(resultSlot).getItem()));
        PackTest.LOG.info("[craft] INFO with limited_crafting true, one oak log in the 2x2 grid shows: {}", limited);
        click(ctx, grid(ctx, 0), InputConstants.MOUSE_BUTTON_LEFT);
        click(ctx, freeSlot(ctx), InputConstants.MOUSE_BUTTON_LEFT);
        close(ctx);
        cmd.accept("gamerule limited_crafting false");
        PackTest.LOG.info("[craft] checks in {} done", where);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id));
    }

    private static void give(ClientGameTestContext ctx, Consumer<String> cmd, String what) {
        cmd.accept("clear @a");
        cmd.accept("give @a " + what);
        ctx.waitTicks(10);
    }

    private static void open(ClientGameTestContext ctx) {
        ctx.setScreen(() -> null);
        ctx.waitTicks(5);
        ctx.getInput().pressKey(o -> o.keyInventory);
        ctx.waitTicks(20);
    }

    private static void close(ClientGameTestContext ctx) {
        ctx.getInput().pressKey(o -> o.keyInventory);
        ctx.waitTicks(5);
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
    }

    /** A real mouse click on a slot of the open container screen (window coordinates = GUI coordinates x GUI scale). */
    private static void click(ClientGameTestContext ctx, int index, int button) {
        if (index < 0) {
            PackTest.LOG.info("[craft] click skipped: no such slot");
            return;
        }
        double[] at = ctx.computeOnClient(mc -> {
            if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) return null;
            Slot slot = s.getMenu().slots.get(index);
            double sc = mc.getWindow().getGuiScale();
            return new double[]{(pos(s, "leftPos") + slot.x + 8) * sc, (pos(s, "topPos") + slot.y + 8) * sc};
        });
        if (at == null) {
            PackTest.LOG.info("[craft] click skipped: no container screen open");
            return;
        }
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(button);
        ctx.waitTicks(5);
    }

    private static int pos(AbstractContainerScreen<?> s, String field) {
        try {
            var f = AbstractContainerScreen.class.getDeclaredField(field);
            f.setAccessible(true);
            return f.getInt(s);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Menu index of the player inventory slot that holds the item (hotbar and main inventory). */
    private static int invSlot(ClientGameTestContext ctx, Item item) {
        return ctx.computeOnClient(mc -> {
            AbstractContainerMenu m = mc.player.containerMenu;
            for (Slot s : m.slots) {
                if (s.container instanceof Inventory && s.getContainerSlot() < 36 && s.getItem().is(item)) return m.slots.indexOf(s);
            }
            return -1;
        });
    }

    /** Menu index of an empty main inventory slot. */
    private static int freeSlot(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            AbstractContainerMenu m = mc.player.containerMenu;
            for (Slot s : m.slots) {
                if (s.container instanceof Inventory && s.getContainerSlot() >= 9 && s.getContainerSlot() < 36 && s.getItem().isEmpty()) return m.slots.indexOf(s);
            }
            return -1;
        });
    }

    /** Menu index of crafting grid cell n (row by row). */
    private static int grid(ClientGameTestContext ctx, int n) {
        return ctx.computeOnClient(mc -> {
            AbstractContainerMenu m = mc.player.containerMenu;
            List<Slot> cells = new ArrayList<>();
            for (Slot s : m.slots) if (s.container instanceof CraftingContainer) cells.add(s);
            cells.sort(Comparator.comparingInt(Slot::getContainerSlot));
            return n < cells.size() ? m.slots.indexOf(cells.get(n)) : -1;
        });
    }

    private static int result(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            AbstractContainerMenu m = mc.player.containerMenu;
            for (Slot s : m.slots) if (s instanceof ResultSlot) return m.slots.indexOf(s);
            return -1;
        });
    }

    /** The result slot must show the item (as the server sent it). */
    private static void check(ClientGameTestContext ctx, String name, Item item, int count) {
        String shown = ctx.computeOnClient(mc -> {
            AbstractContainerMenu m = mc.player.containerMenu;
            for (Slot s : m.slots) if (s instanceof ResultSlot) return stack(s.getItem());
            return "no result slot";
        });
        String gridNow = ctx.computeOnClient(mc -> {
            StringBuilder b = new StringBuilder();
            for (Slot s : mc.player.containerMenu.slots) if (s.container instanceof CraftingContainer) b.append(stack(s.getItem())).append(' ');
            return b.toString().trim();
        });
        record(name, shown.equals(count + " " + BuiltInRegistries.ITEM.getKey(item)), "result " + shown + ", grid [" + gridNow + "]");
    }

    private static void expectInv(ClientGameTestContext ctx, String name, Item a, int na, Item b, int nb) {
        int[] n = ctx.computeOnClient(mc -> new int[]{count(mc, a), count(mc, b)});
        String carried = ctx.computeOnClient(mc -> stack(mc.player.containerMenu.getCarried()));
        record(name, n[0] == na && n[1] == nb, BuiltInRegistries.ITEM.getKey(a) + " " + n[0] + " (want " + na + "), "
                + BuiltInRegistries.ITEM.getKey(b) + " " + n[1] + " (want " + nb + "), carried " + carried);
    }

    private static int count(Minecraft mc, Item item) {
        int n = 0;
        Inventory inv = mc.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }

    /**
     * On the server: it sends the whole quest book (-Pqexpect=chapters,quests), J opens it, and with -Pqkept=ids (the
     * release check on the last release's world) the quests done there are still done.
     */
    private static void serverQuestBook(ClientGameTestContext ctx) {
        int[] counts = ctx.computeOnClient(mc -> WorldCheck.bookCounts());
        String expect = System.getProperty("dc.qexpect", "");
        if (expect.matches("\\d+,\\d+")) {
            String[] e = expect.split(",");
            record("the server sends the whole quest book", counts[0] == Integer.parseInt(e[0]) && counts[1] == Integer.parseInt(e[1]),
                    counts[0] + " chapters, " + counts[1] + " quests (release files: " + e[0] + ", " + e[1] + ")");
        }
        ctx.getInput().pressKey(InputConstants.KEY_J);
        ctx.waitTicks(30);
        String screen = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName());
        record("J opens the quest book on the server", screen.endsWith(".QuestBookScreen"), "screen " + screen);
        ctx.takeScreenshot("craft_server_questbook");
        ctx.setScreen(() -> null);
        ctx.waitTicks(5);
        String kept = System.getProperty("dc.qkept", "");
        if (!kept.isBlank()) {
            List<String> lost = new ArrayList<>();
            int n = 0;
            for (String q : kept.split(",")) {
                if (q.isBlank()) continue;
                n++;
                long id = Long.parseUnsignedLong(q.trim(), 16);
                if (!ctx.computeOnClient(mc -> WorldCheck.questDone(id))) lost.add(q.trim());
            }
            record("quests done in the last release's world are still done", lost.isEmpty(), n + " quests, not done any more: " + lost);
        }
    }

    private static void record(String name, boolean ok, String details) {
        total++;
        if (!ok) failed.add(name);
        PackTest.LOG.info("[craft] CHECK {} {}: {}", name, ok ? "PASS" : "FAIL", details);
    }

    private static String stack(ItemStack s) {
        return s.isEmpty() ? "empty" : s.getCount() + " " + BuiltInRegistries.ITEM.getKey(s.getItem());
    }

    private static String describe(AbstractContainerMenu m) {
        StringBuilder b = new StringBuilder(m.getClass().getName()).append(" id ").append(m.containerId).append(", ").append(m.slots.size()).append(" slots:");
        for (Slot s : m.slots) {
            if (s instanceof ResultSlot || s.container instanceof CraftingContainer) {
                b.append(' ').append(m.slots.indexOf(s)).append('=').append(s.getClass().getSimpleName()).append('@').append(s.x).append(',').append(s.y);
            }
        }
        return b.toString();
    }
}
