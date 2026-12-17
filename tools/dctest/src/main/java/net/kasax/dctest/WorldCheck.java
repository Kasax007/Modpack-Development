package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Release check, singleplayer (-Pscene=world): what a player does first with a new version.
 * <ul>
 *   <li>a new world is created like from the menu (survival, seed "dreamcraft", the pack's default world type) and drawn;</li>
 *   <li>its worldgen is the pack's: the biome sources of the overworld, the Nether and the End hold the biomes of the
 *       worldgen mods (-Pworldgen=dim=namespace,...), and the Endless Sea dimension exists;</li>
 *   <li>J opens the quest book, the client knows all chapters and quests (-Pqexpect=chapters,quests from the release
 *       files) and quest progress reaches it;</li>
 *   <li>chunk generation: the player is sent to new land in every dimension, the server must generate the chunks around
 *       him and the client draw them (a screenshot each);</li>
 *   <li>-Pdump=FILE writes the registries of the running pack (RegDump) for the registry and quest checks.</li>
 * </ul>
 * Every check logs "[world] CHECK name PASS|FAIL: details", at the end "[world] RESULT PASS|FAIL passed/total".
 */
final class WorldCheck {
    private static final List<String> failed = new ArrayList<>();
    private static int total;
    private static final String FIRST_QUEST = "69EBF5E4D7E44EE2";
    /** Where the player is sent: dimension, x, y, z. Far from spawn, so the chunks are new. */
    private static final String[][] TRIPS = {
            {"minecraft:overworld", "2400", "200", "-1800"},
            {"minecraft:the_nether", "600", "64", "600"},
            {"minecraft:the_end", "1400", "80", "900"},
            {"raft:raftdim", "300", "130", "300"},
    };

    private WorldCheck() {
    }

    static void run(ClientGameTestContext ctx) {
        long t0 = System.currentTimeMillis();
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.NORMAL);
        }).create()) {
            long created = (System.currentTimeMillis() - t0) / 1000;
            boolean inWorld = ctx.computeOnClient(mc -> mc.player != null && mc.level != null);
            record("a new world is created", inWorld, "in " + created + " s");
            boolean drawn = waitDrawn(ctx, 90);
            record("the new world is drawn", drawn, "after " + (System.currentTimeMillis() - t0) / 1000 + " s");
            ctx.takeScreenshot("world_01_new");
            sp.getServer().runOnServer(WorldCheck::worldgen);

            questBook(ctx, sp);

            String dump = System.getProperty("dc.dump", "");
            if (!dump.isBlank()) {
                sp.getServer().runOnServer(server -> {
                    try {
                        RegDump.write(server, java.nio.file.Path.of(dump));
                    } catch (Exception e) {
                        PackTest.LOG.warn("[world] registry dump failed", e);
                    }
                });
            }

            sp.getServer().runCommand("gamemode spectator @a");
            sp.getServer().runCommand("time set day");
            int n = 2;
            for (String[] trip : TRIPS) {
                trip(ctx, sp, trip, n++);
            }
            sp.getServer().runCommand("execute in minecraft:overworld run tp @a 0 200 0");
            ctx.waitTicks(40);
        }
        PackTest.LOG.info("[world] RESULT {} {}/{} failed: {}", failed.isEmpty() ? "PASS" : "FAIL", total - failed.size(), total, failed);
    }

    /** The worldgen of the new world: biome sources per dimension and the dimensions of the pack. */
    private static void worldgen(MinecraftServer server) {
        Map<String, String> want = new TreeMap<>();
        String spec = System.getProperty("dc.worldgen",
                "minecraft:overworld=terralith,minecraft:the_nether=betternether,minecraft:the_end=betterend");
        for (String part : spec.split(",")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2) want.put(kv[0].trim(), kv[1].trim());
        }
        for (var e : want.entrySet()) {
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(e.getKey())));
            if (level == null) {
                record("worldgen of " + e.getKey(), false, "dimension missing");
                continue;
            }
            Map<String, Integer> byMod = new TreeMap<>();
            for (var h : level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
                String id = h.unwrapKey().map(k -> k.identifier().toString()).orElse("?:?");
                byMod.merge(id.substring(0, id.indexOf(':')), 1, Integer::sum);
            }
            String gen = level.getChunkSource().getGenerator().getClass().getSimpleName();
            record("worldgen of " + e.getKey() + " has the " + e.getValue() + " biomes", byMod.getOrDefault(e.getValue(), 0) > 0,
                    gen + ", biomes by mod: " + byMod);
        }
        TreeSet<String> dims = new TreeSet<>();
        for (ServerLevel l : server.getAllLevels()) dims.add(l.dimension().identifier().toString());
        record("the Endless Sea dimension exists", dims.contains("raft:raftdim"), "dimensions: " + dims);
        PackTest.LOG.info("[world] world type: seed {}, overworld generator {}", server.overworld().getSeed(),
                server.overworld().getChunkSource().getGenerator().getClass().getName());
    }

    /** J opens the quest book; the client has all chapters and quests; progress set on the server reaches it. */
    private static void questBook(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
        ctx.waitTicks(30);
        ctx.runOnClient(mc -> mc.gui.toastManager().clear());
        String screen = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName());
        record("J opens the quest book", screen.endsWith(".QuestBookScreen"), "screen " + screen);
        ctx.takeScreenshot("world_02_questbook");
        int[] counts = ctx.computeOnClient(mc -> bookCounts());
        String expect = System.getProperty("dc.qexpect", "");
        if (expect.matches("\\d+,\\d+")) {
            String[] e = expect.split(",");
            record("the quest book has every chapter and quest of the release",
                    counts[0] == Integer.parseInt(e[0]) && counts[1] == Integer.parseInt(e[1]),
                    counts[0] + " chapters, " + counts[1] + " quests (release files: " + e[0] + ", " + e[1] + ")");
        } else {
            record("the quest book is loaded", counts[0] > 0 && counts[1] > 0, counts[0] + " chapters, " + counts[1] + " quests");
        }
        ctx.setScreen(() -> null);
        sp.getServer().runCommand("quests complete " + FIRST_QUEST + " @a");
        ctx.waitTicks(40);
        boolean done = ctx.computeOnClient(mc -> questDone(Long.parseUnsignedLong(FIRST_QUEST, 16)));
        record("quest progress reaches the player", done, "quest " + FIRST_QUEST + " completed on the server, client sees it: " + done);
    }

    static int[] bookCounts() {
        try {
            Object book = Class.forName("net.kasax.questsicons.client.ClientQuests").getField("book").get(null);
            if (book == null) return new int[]{0, 0};
            List<?> chapters = (List<?>) book.getClass().getField("chapters").get(book);
            int quests = 0;
            for (Object ch : chapters) quests += ((List<?>) ch.getClass().getField("quests").get(ch)).size();
            return new int[]{chapters.size(), quests};
        } catch (Exception e) {
            PackTest.LOG.warn("[world] reading the quest book failed", e);
            return new int[]{-1, -1};
        }
    }

    static boolean questDone(long id) {
        try {
            Object progress = Class.forName("net.kasax.questsicons.client.ClientQuests").getField("progress").get(null);
            return (boolean) progress.getClass().getMethod("isQuestCompleted", long.class).invoke(progress, id);
        } catch (Exception e) {
            PackTest.LOG.warn("[world] reading the quest progress failed", e);
            return false;
        }
    }

    /** Sends the player to new land in one dimension; the chunks around him must be generated and drawn. */
    private static void trip(ClientGameTestContext ctx, TestSingleplayerContext sp, String[] trip, int n) {
        String dim = trip[0];
        int x = Integer.parseInt(trip[1]), y = Integer.parseInt(trip[2]), z = Integer.parseInt(trip[3]);
        long t0 = System.currentTimeMillis();
        sp.getServer().runCommand("execute in " + dim + " run tp @a " + x + " " + y + " " + z + " 135 30");
        ctx.waitFor(mc -> mc.level != null && mc.level.dimension().identifier().toString().equals(dim), 20 * 60);
        boolean drawn = waitDrawn(ctx, 120);
        String here = ctx.computeOnClient(mc -> mc.level == null ? "none" : mc.level.dimension().identifier().toString());
        // The picture can stand before the server has all 7x7 chunks (Incendium's Nether, V1.7.0: 41/49 when drawn after
        // 23 s): wait up to 60 s more for the last ones, the time in the details shows how long generation took.
        int[] chunks = {0, 0};
        for (int i = 0; i < 60; i++) {
            chunks = sp.getServer().computeOnServer(server -> {
                ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dim)));
                if (level == null) return new int[]{0, 0};
                int have = 0, all = 0;
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        all++;
                        if (level.getChunkSource().hasChunk((x >> 4) + dx, (z >> 4) + dz)) have++;
                    }
                }
                return new int[]{have, all};
            });
            if (chunks[1] > 0 && chunks[0] == chunks[1]) break;
            ctx.waitTicks(20);
        }
        long secs = (System.currentTimeMillis() - t0) / 1000;
        ctx.runOnClient(mc -> mc.gui.toastManager().clear());
        ctx.takeScreenshot(String.format("world_%02d_%s", n, dim.replace(':', '_')));
        record("new chunks generate and draw in " + dim, here.equals(dim) && drawn && chunks[0] == chunks[1],
                "at " + x + " " + z + ": " + chunks[0] + "/" + chunks[1] + " chunks generated, drawn " + drawn + ", " + secs + " s");
    }

    private static boolean waitDrawn(ClientGameTestContext ctx, int seconds) {
        for (int i = 0; i < seconds; i++) {
            ctx.waitTicks(20);
            if (i > 3 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) return true;
        }
        return false;
    }

    private static void record(String name, boolean ok, String details) {
        total++;
        if (!ok) failed.add(name);
        PackTest.LOG.info("[world] CHECK {} {}: {}", name, ok ? "PASS" : "FAIL", details);
    }
}
