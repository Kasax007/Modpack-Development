package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.Difficulty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Smoke test of the whole Dreamcraft pack in a real client: title screen (FancyMenu), the Drippy
 * loading overlay during a resource reload, world creation, chunk rendering, the quest book.
 */
public class PackTest implements FabricClientGameTest {
    static final Logger LOG = LoggerFactory.getLogger("dctest");

    /**
     * Leaves a server the way the game's own "Disconnect" button does: the connection is closed first. ({@code Minecraft.disconnect(screen, false)} alone keeps it
     * open until the server gives the player up after two minutes, and that late end is then handled in the middle of the next world.)
     */
    static void leaveServer(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE));
        ctx.waitFor(mc -> mc.level == null, 20 * 120);
        ctx.setScreen(TitleScreen::new);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String scene = System.getProperty("dc.scene", "smoke");
        LOG.info("[dctest] scene {}", scene);
        ctx.getInput().resizeWindow(1600, 900);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(0);
            mc.options.renderDistance().set(8);
            mc.resizeGui();
        });
        ctx.waitTicks(60);
        ctx.takeScreenshot("dc_01_title");
        ctx.runOnClient(mc -> {
            if (mc.gui.screen() != null) {
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen())) {
                    LOG.info("[dctest] widget {} '{}' at {},{} {}x{}", w.getClass().getName(), w.getMessage().getString(), w.getX(), w.getY(), w.getWidth(), w.getHeight());
                }
            }
        }); // dumpWidgets
        if (scene.equals("boot")) {
            LOG.info("[dctest] boot ok");
            return;
        }
        ctx.waitTicks(40);
        ctx.takeScreenshot("dc_02_title_later");
        String screenClass = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName());
        LOG.info("[dctest] title screen class {}", screenClass);
        if (scene.equals("film")) {
            new Film(ctx, java.nio.file.Path.of(System.getProperty("dc.out", "film"))).run(
                    java.util.List.of(System.getProperty("dc.shots", "menu").split(",")));
            return;
        }
        if (scene.equals("quests")) {
            questScene(ctx);
            return;
        }
        if (scene.equals("qrun") || scene.equals("bccheck")) {
            qrunScene(ctx, scene);
            return;
        }
        if (scene.equals("spellkeys")) {
            SpellKeys.run(ctx);
            return;
        }
        if (scene.equals("chatad")) {
            ChatAd.run(ctx);
            return;
        }
        if (scene.equals("spawnclaim")) {
            SpawnClaim.run(ctx);
            return;
        }
        if (scene.equals("keys")) {
            KeyDump.run(ctx);
            return;
        }
        if (scene.equals("market")) {
            marketScene(ctx);
            return;
        }
        if (scene.equals("crates")) {
            Crates.run(ctx);
            return;
        }
        if (scene.equals("refill")) {
            Refill.run(ctx);
            return;
        }
        if (scene.equals("cooking")) {
            Cooking.run(ctx);
            return;
        }
        if (scene.equals("crafting")) {
            Crafting.run(ctx);
            return;
        }
        if (scene.equals("world")) {
            WorldCheck.run(ctx);
            return;
        }
        if (scene.equals("lang")) {
            LangCheck.run(ctx);
            return;
        }
        if (scene.equals("rejoin")) {
            RejoinCheck.run(ctx);
            return;
        }
        if (scene.equals("newmods")) {
            NewMods.run(ctx);
            return;
        }
        if (scene.equals("loadscreens")) {
            LoadScreens.run(ctx);
            return;
        }
        if (scene.equals("cullcheck")) {
            CullCheck.run(ctx);
            return;
        }
        if (scene.equals("recipebutton")) {
            Cooking.button(ctx);
            return;
        }
        // The Drippy overlay only shows while resources load: trigger a reload and catch it.
        ctx.runOnClient(mc -> { mc.reloadResourcePacks(); });
        ctx.waitTicks(2);
        ctx.takeScreenshot("dc_03_loading");
        ctx.waitTicks(10);
        ctx.takeScreenshot("dc_04_loading_later");
        ctx.waitFor(mc -> mc.gui.overlay() == null, 20 * 600);
        long t0 = System.currentTimeMillis();
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.NORMAL);
        }).create()) {
            LOG.info("[dctest] world created in {} s", (System.currentTimeMillis() - t0) / 1000);
            for (int i = 0; i < 60; i++) {
                ctx.waitTicks(20);
                if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
            }
            LOG.info("[dctest] world drawn after {} s", (System.currentTimeMillis() - t0) / 1000);
            ctx.takeScreenshot("dc_05_world");
            sp.getServer().runCommand("time set day");
            sp.getServer().runCommand("weather clear");
            ctx.waitTicks(40);
            ctx.takeScreenshot("dc_06_world_day");
            ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
            ctx.waitTicks(20);
            ctx.takeScreenshot("dc_07_questbook");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
            ctx.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
            ctx.waitTicks(20);
            ctx.takeScreenshot("dc_08_inventory");
            ctx.setScreen(() -> null);
            sp.getServer().runCommand("gamemode creative @a");
            sp.getServer().runCommand("tp @a ~ ~60 ~");
            ctx.waitTicks(60);
            ctx.takeScreenshot("dc_09_overview");
        }
        LOG.info("[dctest] done");
    }

    /**
     * Farming for Blockheads market (issue #121, "the market doesn't sell anything"): places a market in front of the
     * player, opens it with a real right click (the use key) and logs what the client menu received: recipes,
     * filtered recipes and categories, on the server the number of market recipes and their displays.
     */
    private void marketScene(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            s.setAllowCommands(true);
        }).create()) {
            for (int i = 0; i < 60; i++) {
                ctx.waitTicks(20);
                if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
            }
            sp.getServer().runCommand("time set day");
            sp.getServer().runCommand("weather clear");
            // A flat platform at a fixed place; the player places the market from the hotbar like a player would
            // (that also spawns the merchant), then opens it with a right click.
            sp.getServer().runCommand("fill 0 99 -6 6 99 6 minecraft:stone");
            sp.getServer().runCommand("fill 0 100 -6 6 106 6 minecraft:air");
            sp.getServer().runCommand("clear @p");
            sp.getServer().runCommand("give @p farmingforblockheads:market 1");
            sp.getServer().runCommand("tp @p 3.5 100 3.5 180 60");
            ctx.waitTicks(40);
            ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_1);
            ctx.waitTicks(5);
            String placeHit = ctx.computeOnClient(mc -> mc.hitResult == null ? "null" : mc.hitResult.getType() + " " + mc.hitResult.getLocation());
            LOG.info("[market] place: looking at {}", placeHit);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(60);
            ctx.takeScreenshot("m_01_placed");
            sp.getServer().runCommand("tp @p 3.5 100 4.5 180 10");
            ctx.waitTicks(20);
            String hit = ctx.computeOnClient(mc -> mc.hitResult == null ? "null" : mc.hitResult.getType() + " " + mc.hitResult.getLocation());
            LOG.info("[market] open: looking at {}", hit);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(40);
            ctx.takeScreenshot("m_02_open");
            String client = ctx.computeOnClient(mc -> describeMenu(mc.player.containerMenu)
                    + " | screen " + (mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName()));
            LOG.info("[market] client {}", client);
            sp.getServer().runOnServer(server -> {
                var rm = server.getRecipeManager();
                int recipes = 0, displays = 0;
                StringBuilder first = new StringBuilder();
                for (var holder : rm.getRecipes()) {
                    if (!String.valueOf(net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType())).equals("farmingforblockheads:market")) continue;
                    recipes++;
                    int[] n = {0};
                    rm.listDisplaysForRecipe(holder.id(), d -> n[0]++);
                    displays += n[0];
                    if (first.length() < 400) first.append(holder.id()).append(n[0] == 0 ? "(no display) " : " ");
                }
                LOG.info("[market] server: {} market recipes, {} displays; first: {}", recipes, displays, first);
                for (var p : server.getPlayerList().getPlayers()) {
                    LOG.info("[market] server menu of {}: {}", p.getName().getString(), describeMenu(p.containerMenu));
                }
            });
            // pay one emerald like the reporter did
            sp.getServer().runCommand("give @p minecraft:emerald 8");
            ctx.waitTicks(10);
            ctx.takeScreenshot("m_03_open_emeralds");
            // buy wheat seeds the way the screen does it: the Market's place-recipe message (server side), then take
            // the result with a shift click
            sp.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().get(0);
                var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                        net.minecraft.resources.Identifier.parse("farmingforblockheads:market/minecraft/wheat_seeds"));
                java.util.List<net.minecraft.world.item.crafting.display.RecipeDisplayEntry> entries = new java.util.ArrayList<>();
                server.getRecipeManager().listDisplaysForRecipe(key, entries::add);
                if (entries.isEmpty()) {
                    LOG.info("[market] buy: no display for {}", key);
                    return;
                }
                try {
                    Class<?> msg = Class.forName("net.blay09.mods.farmingforblockheads.network.MarketPlaceRecipeMessage", true, PackTest.class.getClassLoader());
                    Object m = msg.getConstructor(int.class, net.minecraft.world.item.crafting.display.RecipeDisplayId.class, boolean.class)
                            .newInstance(p.containerMenu.containerId, entries.get(0).id(), false);
                    msg.getMethod("handle", net.minecraft.server.level.ServerPlayer.class, msg).invoke(null, p, m);
                } catch (ReflectiveOperationException e) {
                    LOG.info("[market] buy: could not send the place message: {}", e.toString());
                    return;
                }
                LOG.info("[market] buy: placed {} -> payment {} result {}", entries.get(0).id(), p.containerMenu.getSlot(0).getItem(), p.containerMenu.getSlot(1).getItem());
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("m_04_selected");
            sp.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().get(0);
                p.containerMenu.clicked(1, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, p);
                int seeds = 0, emeralds = 0;
                for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                    var s = p.getInventory().getItem(i);
                    if (s.is(net.minecraft.world.item.Items.WHEAT_SEEDS)) seeds += s.getCount();
                    if (s.is(net.minecraft.world.item.Items.EMERALD)) emeralds += s.getCount();
                }
                LOG.info("[market] buy: after taking the result: {} wheat seeds, {} emeralds in the inventory (payment slot {})",
                        seeds, emeralds, p.containerMenu.getSlot(0).getItem());
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("m_05_bought");
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);
        }
        LOG.info("[market] done");
    }

    /** Class of a menu and, for the market menu, the sizes of its recipe lists (read by reflection). */
    static String describeMenu(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        if (menu == null) return "null";
        StringBuilder s = new StringBuilder(menu.getClass().getName());
        for (String f : new String[]{"recipes", "filteredRecipes", "categories", "currentCategory"}) {
            try {
                var field = menu.getClass().getDeclaredField(f);
                field.setAccessible(true);
                Object v = field.get(menu);
                s.append(' ').append(f).append('=').append(v instanceof java.util.Collection<?> c ? String.valueOf(c.size()) : String.valueOf(v));
            } catch (ReflectiveOperationException e) {
                // not a market menu
            }
        }
        return s.toString();
    }

    /**
     * Opens the real quest book: optional registry dump (-Pdump=FILE), screenshots of chapters (-Pchapters=all or
     * filenames, at -Pwin=WxH and -Pgui=scale) and of single quests (-Pquests=hex ids).
     */
    private void questScene(ClientGameTestContext ctx) {
        String win = System.getProperty("dc.win", "");
        if (win.matches("\\d+x\\d+")) {
            String[] wh = win.split("x");
            ctx.getInput().resizeWindow(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
        }
        String[] guis = System.getProperty("dc.gui", "0").split(",");
        int gui = Integer.parseInt(guis[0].trim());
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(gui);
            mc.resizeGui();
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            s.setAllowCommands(true);
        }).create()) {
            ctx.waitTicks(100);
            String dump = System.getProperty("dc.dump", "");
            if (!dump.isBlank()) {
                sp.getServer().runOnServer(server -> {
                    try {
                        RegDump.write(server, java.nio.file.Path.of(dump));
                    } catch (Exception e) {
                        LOG.warn("[dctest] registry dump failed", e);
                    }
                });
            }
            sp.getServer().runCommand("quests complete 69EBF5E4D7E44EE2 @a");
            // -Pqdone=hex ids: quests to complete first, so the book looks like a player in the middle of the pack
            for (String q : System.getProperty("dc.qdone", "").split(",")) {
                if (!q.isBlank()) sp.getServer().runCommand("quests complete " + q.trim() + " @a");
            }
            ctx.waitTicks(20);
            ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
            ctx.waitTicks(30);
            ctx.runOnClient(mc -> mc.gui.toastManager().clear());
            ctx.takeScreenshot("q_00_book");
            Class<?> screenClass;
            try {
                screenClass = Class.forName("net.kasax.questsicons.client.gui.QuestBookScreen");
            } catch (ClassNotFoundException e) {
                throw new RuntimeException(e);
            }
            String chapters = System.getProperty("dc.chapters", "");
            if (!chapters.isBlank()) {
                java.util.List<String> names = ctx.computeOnClient(mc -> chapterNames());
                java.util.Set<String> want = new java.util.HashSet<>(java.util.List.of(chapters.split(",")));
                for (String g : guis) {   // one round of screenshots per GUI scale
                    int scale = Integer.parseInt(g.trim());
                    ctx.runOnClient(mc -> {
                        mc.options.guiScale().set(scale);
                        mc.resizeGui();
                    });
                    ctx.waitTicks(10);
                    int c = 1;
                    for (String name : names) {
                        if (!chapters.equals("all") && !want.contains(name)) continue;
                        ctx.runOnClient(mc -> selectChapter(mc, screenClass, name));
                        ctx.waitTicks(10);
                        ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                        ctx.takeScreenshot(String.format("q_g%d_c%02d_%s", scale, c++, name));
                    }
                }
            }
            String visit = System.getProperty("dc.visit", "");
            if (!visit.isBlank()) {   // e.g. raft:raftdim: does the dimension generate in the full pack?
                ctx.setScreen(() -> null);
                sp.getServer().runCommand("execute in " + visit + " run tp @a 0 130 0");
                for (int i = 0; i < 60; i++) {
                    ctx.waitTicks(20);
                    if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
                }
                ctx.takeScreenshot("q_visit");
                for (String s : System.getProperty("dc.locate", "").split(",")) {
                    if (!s.isBlank()) sp.getServer().runCommand("execute in " + visit + " run locate structure " + s.trim());
                }
                ctx.waitTicks(100);
                LOG.info("[dctest] visited {}", visit);
                ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
                ctx.waitTicks(30);
            }
            String[] quests = System.getProperty("dc.quests", "").split(",");
            int n = 1;
            for (String q : quests) {
                if (q.isBlank()) continue;
                long id = Long.parseUnsignedLong(q.trim(), 16);
                ctx.runOnClient(mc -> {
                    var screen = mc.gui.screen();
                    if (screen != null && screenClass.isInstance(screen)) {
                        try {
                            screenClass.getMethod("openQuest", long.class).invoke(screen, id);
                        } catch (Exception e) {
                            LOG.warn("[dctest] openQuest failed", e);
                        }
                    }
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot(String.format("q_%02d_%s", n++, q.trim()));
            }
        }
    }

    /**
     * The in-game quest check (see QuestRun): -Pplan=FILE (from tools/qrun_plan.py), -Pout=DIR, -Pqonly=chapters/keys;
     * -Pdata=FILE also writes the final loot tables and natural spawns (DataDump).
     */
    private void qrunScene(ClientGameTestContext ctx, String scene) {
        int rd = Integer.parseInt(System.getProperty("dc.rd", "6"));
        ctx.runOnClient(mc -> mc.options.renderDistance().set(rd));
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed(System.getProperty("dc.seed", "dreamcraft"));
            s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.NORMAL);
        }).create()) {
            ctx.waitTicks(100);
            String data = System.getProperty("dc.data", "");
            if (!data.isBlank()) sp.getServer().runOnServer(server -> {
                try {
                    DataDump.write(server, java.nio.file.Path.of(data));
                } catch (Exception e) {
                    LOG.warn("[dctest] data dump failed", e);
                }
            });
            if (scene.equals("bccheck")) {
                try {
                    new BcCheck(ctx, sp, java.nio.file.Path.of(System.getProperty("dc.out", "bccheck"))).run();
                } catch (Exception e) {
                    LOG.warn("[bccheck] run failed", e);
                }
            }
            String plan = System.getProperty("dc.plan", "");
            if (!plan.isBlank()) {
                try {
                    new QuestRun(ctx, sp, java.nio.file.Path.of(System.getProperty("dc.out", "qrun"))).run(java.nio.file.Path.of(plan));
                } catch (Exception e) {
                    LOG.warn("[qrun] run failed", e);
                }
            }
        }
        LOG.info("[dctest] qrun scene done");
    }

    /** File names of the chapters of the quest book the client received, in book order. */
    static java.util.List<String> chapterNames() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            Object book = Class.forName("net.kasax.questsicons.client.ClientQuests").getField("book").get(null);
            for (Object ch : (java.util.List<?>) book.getClass().getField("chapters").get(book)) {
                out.add((String) ch.getClass().getField("filename").get(ch));
            }
        } catch (Exception e) {
            LOG.warn("[dctest] reading the chapters failed", e);
        }
        return out;
    }

    /** Shows one chapter in the open quest book, the way a click on it in the chapter list does. */
    static void selectChapter(Minecraft mc, Class<?> screenClass, String name) {
        var screen = mc.gui.screen();
        if (screen == null || !screenClass.isInstance(screen)) return;
        try {
            Object book = Class.forName("net.kasax.questsicons.client.ClientQuests").getField("book").get(null);
            for (Object ch : (java.util.List<?>) book.getClass().getField("chapters").get(book)) {
                if (!name.equals(ch.getClass().getField("filename").get(ch))) continue;
                var m = screenClass.getDeclaredMethod("selectChapter", ch.getClass());
                m.setAccessible(true);
                m.invoke(screen, ch);
                LOG.info("[dctest] chapter {} shown", name);
            }
        } catch (Exception e) {
            LOG.warn("[dctest] selectChapter failed", e);
        }
    }
}
