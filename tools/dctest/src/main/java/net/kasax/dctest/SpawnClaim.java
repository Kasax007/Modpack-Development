package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.Blocks;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The spawn as a server claim of Open Parties and Claims, done the way an op does it in the game, so the guide for the
 * community server names the right commands: the /oclaims commands the op can use (dumped from the command tree),
 * server claim mode on, an area claim of about 5x5 chunks around the player, server claim mode off. Then the claims are
 * read back through OPAC's API (all chunks owned by the same id, not by the player), a TNT explosion inside the claim
 * must not break blocks while the same explosion outside does, and a block break by the (op) player inside the claim is
 * logged. -Pscene=spawnclaim. Lines: [spawnclaim] usage / CHECK / RESULT.
 */
public class SpawnClaim {
    static final List<String> CHAT = new CopyOnWriteArrayList<>();
    static final List<String> CHECKS = new ArrayList<>();
    static final int R = 40; // blocks from the player to each side of the area claim

    static void log(String f, Object... a) { PackTest.LOG.info("[spawnclaim] " + f, a); }

    static void check(String name, boolean ok, String details) {
        CHECKS.add((ok ? "PASS " : "FAIL ") + name);
        log("CHECK {} {}: {}", name, ok ? "PASS" : "FAIL", details);
    }

    /** Types a command like the player (chat line with /), returns the chat lines it answered with. */
    static List<String> cmd(ClientGameTestContext ctx, String c, int ticks) {
        int n = CHAT.size();
        ctx.runOnClient(mc -> mc.player.connection.sendCommand(c));
        ctx.waitTicks(ticks);
        List<String> got = new ArrayList<>(CHAT.subList(n, CHAT.size()));
        log("/{} -> {}", c, got);
        return got;
    }

    /** Owner id of the claim of chunk (x, z) in the overworld, "free" when not claimed, "error" when OPAC is missing. */
    static String owner(MinecraftServer s, int x, int z) {
        try {
            ClassLoader cl = SpawnClaim.class.getClassLoader();
            Object api = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI", true, cl).getMethod("get", MinecraftServer.class).invoke(null, s);
            Object mgr = api.getClass().getMethod("getServerClaimsManager").invoke(api);
            Method get = Class.forName("xaero.pac.common.server.claims.api.IServerClaimsManagerAPI", true, cl)
                    .getMethod("get", Identifier.class, int.class, int.class);
            Object claim = get.invoke(mgr, Identifier.parse("minecraft:overworld"), x, z);
            if (claim == null) return "free";
            return String.valueOf(Class.forName("xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI", true, cl).getMethod("getPlayerId").invoke(claim));
        } catch (ReflectiveOperationException e) {
            log("owner: {}", e.toString());
            return "error";
        }
    }

    /** A hollow 3x3x3 stone cube with primed TNT in the middle; returns how many of the 26 stone blocks are left. */
    static int blast(ClientGameTestContext ctx, TestServerContext srv, BlockPos c) {
        srv.runCommand("fill " + (c.getX() - 1) + " " + (c.getY() - 1) + " " + (c.getZ() - 1) + " " + (c.getX() + 1) + " " + (c.getY() + 1) + " " + (c.getZ() + 1) + " minecraft:stone");
        srv.runCommand("setblock " + c.getX() + " " + c.getY() + " " + c.getZ() + " minecraft:air");
        ctx.waitTicks(5);
        srv.runCommand("summon minecraft:tnt " + (c.getX() + 0.5) + " " + c.getY() + " " + (c.getZ() + 0.5) + " {fuse:2}");
        ctx.waitTicks(30);
        return srv.computeOnServer(s -> {
            int n = 0;
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++)
                        if (s.overworld().getBlockState(c.offset(dx, dy, dz)).is(Blocks.STONE)) n++;
            return n;
        });
    }

    /** The (creative) player breaks block b like with a left click; true when it is gone on the server afterwards. */
    static boolean breaks(ClientGameTestContext ctx, TestServerContext srv, BlockPos b) {
        srv.runCommand("setblock " + b.getX() + " " + b.getY() + " " + b.getZ() + " minecraft:stone");
        ctx.waitTicks(20);
        for (int i = 0; i < 3; i++) { // the first click of a session sometimes does not reach the server
            ctx.runOnClient(mc -> mc.gameMode.startDestroyBlock(b, Direction.UP));
            ctx.waitTicks(20);
            if (srv.computeOnServer(s -> !s.overworld().getBlockState(b).is(Blocks.STONE))) return true;
        }
        return false;
    }

    static void run(ClientGameTestContext ctx) {
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) CHAT.add(msg.getString());
        });
        String pack = System.getProperty("dc.datapack", "");
        if (!pack.isEmpty()) {
            runPack(ctx, java.nio.file.Path.of(pack).toAbsolutePath());
            return;
        }
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.PEACEFUL);
        }).create()) {
            for (int i = 0; i < 60; i++) {
                ctx.waitTicks(20);
                if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
            }
            TestServerContext srv = sp.getServer();
            srv.runCommand("time set day");
            srv.runCommand("weather clear");

            // 1. the /oclaims commands the op can use
            List<String> usage = srv.computeOnServer(s -> {
                var src = s.getPlayerList().getPlayers().get(0).createCommandSourceStack();
                var disp = s.getCommands().getDispatcher();
                var node = disp.getRoot().getChild("oclaims");
                return node == null ? List.<String>of() : Arrays.asList(disp.getAllUsage(node, src, true));
            });
            for (String u : usage) log("usage: /oclaims {}", u);
            check("the player has /oclaims commands", !usage.isEmpty(), usage.size() + " forms");

            BlockPos p = srv.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).blockPosition());
            UUID me = srv.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getUUID());
            log("player at {}, uuid {}", p, me);
            srv.runCommand("gamemode creative @p");
            ctx.waitTicks(10);
            BlockPos b = p.offset(2, 1, 0);
            boolean before = breaks(ctx, srv, b);
            // only logged: in the pack the simulated click did not break the block even without a claim, so it is no
            // control; inside the claim OPAC answers with its own "not allowed" message, which is the evidence
            log("INFO before the claim the simulated click breaks the block: {}", before ? "broken" : "still there");
            int cx0 = Math.floorDiv(p.getX() - R, 16), cx1 = Math.floorDiv(p.getX() + R, 16);
            int cz0 = Math.floorDiv(p.getZ() - R, 16), cz1 = Math.floorDiv(p.getZ() + R, 16);
            java.util.function.Supplier<TreeMap<String, Integer>> areaOwners = () -> srv.computeOnServer(s -> {
                TreeMap<String, Integer> m = new TreeMap<>();
                for (int x = cx0; x <= cx1; x++)
                    for (int z = cz0; z <= cz1; z++) m.merge(owner(s, x, z), 1, Integer::sum);
                return m;
            });

            // 1b. one command, without switching the mode: /oclaims server claim ~-40 ~-40 ~40 ~40, then unclaim
            cmd(ctx, "oclaims server claim ~-" + R + " ~-" + R + " ~" + R + " ~" + R, 100);
            TreeMap<String, Integer> direct = areaOwners.get();
            check("/oclaims server claim ~-40 ~-40 ~40 ~40 claims the whole area for the server",
                    direct.size() == 1 && !direct.containsKey("free") && !direct.containsKey("error") && !direct.containsKey(me.toString()), direct.toString());
            cmd(ctx, "oclaims server unclaim ~-" + R + " ~-" + R + " ~" + R + " ~" + R, 100);
            TreeMap<String, Integer> freed = areaOwners.get();
            check("/oclaims server unclaim ~-40 ~-40 ~40 ~40 frees it again", freed.size() == 1 && freed.containsKey("free"), freed.toString());

            // 2. server claim mode on
            List<String> on = cmd(ctx, "oclaims server-claim-mode", 20);
            check("/oclaims server-claim-mode turns server claim mode on", on.stream().anyMatch(l -> l.contains("Server claim mode enabled")), on.toString());

            // 3. the area claim, built from the usage form "claim <from-block-pos> <to-block-pos>" (no optional parts)
            String area = null;
            for (String u : usage) {
                int from = u.indexOf("<from-block-pos>"), to = u.indexOf("<to-block-pos>");
                if (!u.startsWith("claim") || from < 0 || to < from) continue;
                String c = u.substring(0, to + "<to-block-pos>".length());
                c = c.replace("<from-block-pos>", "~-" + R + " ~-" + R).replace("<to-block-pos>", "~" + R + " ~" + R);
                if (c.contains("<") || c.contains("[") || c.contains("(") || c.contains("|")) continue;
                area = "oclaims " + c;
                break;
            }
            log("area claim command: /{}", area);
            check("an area claim form exists", area != null, String.valueOf(area));
            if (area != null) {
                List<String> got = cmd(ctx, area, 100);
                log("area claim answered: {}", got);
            }

            // 4. read back: every chunk of the area claimed, all by one id that is not the player's
            int x0 = Math.floorDiv(p.getX() - R, 16), x1 = Math.floorDiv(p.getX() + R, 16);
            int z0 = Math.floorDiv(p.getZ() - R, 16), z1 = Math.floorDiv(p.getZ() + R, 16);
            TreeMap<String, Integer> owners = srv.computeOnServer(s -> {
                TreeMap<String, Integer> m = new TreeMap<>();
                for (int x = x0; x <= x1; x++)
                    for (int z = z0; z <= z1; z++) m.merge(owner(s, x, z), 1, Integer::sum);
                return m;
            });
            int total = (x1 - x0 + 1) * (z1 - z0 + 1);
            log("chunks {}..{} x {}..{}: owners {}", x0, x1, z0, z1, owners);
            check("all " + total + " chunks of the area are claimed by one owner", owners.size() == 1 && !owners.containsKey("free") && !owners.containsKey("error"), owners.toString());
            check("the owner is the server, not the player", owners.size() == 1 && !owners.containsKey(me.toString()) && !owners.containsKey("error") && !owners.containsKey("free"),
                    owners.keySet() + " vs player " + me);
            String outside = srv.computeOnServer(s -> owner(s, x1 + 2, z0));
            check("a chunk two chunks outside the area stays free", outside.equals("free"), "chunk " + (x1 + 2) + "," + z0 + ": " + outside);

            // 5. server claim mode off again
            List<String> off = cmd(ctx, "oclaims server-claim-mode", 20);
            check("the same command turns server claim mode off again", off.stream().anyMatch(l -> l.contains("Server claim mode disabled")), off.toString());

            // 6. protection: TNT inside the claim vs. outside
            int in = blast(ctx, srv, p.offset(6, 12, 0));
            int out = blast(ctx, srv, p.offset(16 * (x1 - Math.floorDiv(p.getX(), 16)) + 30, 12, 0));
            log("TNT: {} of 26 stone left inside the claim, {} outside", in, out);
            check("an explosion inside the server claim breaks no blocks", in == 26, in + " of 26 left");
            check("the same explosion outside breaks blocks (control)", out < 26, out + " of 26 left");

            // 7. the op player (default claiming mode again) breaks the same block inside the claim: only logged, it says
            // whether ops must switch on server claim mode or admin mode to build at spawn
            int n = CHAT.size();
            boolean after = breaks(ctx, srv, b);
            log("INFO op in default mode breaks a block inside the server claim: {} (chat {})", after ? "broken" : "blocked", CHAT.subList(n, CHAT.size()));
            ctx.takeScreenshot("spawnclaim_done");
        }
        long failed = CHECKS.stream().filter(c -> c.startsWith("FAIL")).count();
        log("RESULT {} {}/{} failed: {}", failed == 0 ? "PASS" : "FAIL", CHECKS.size() - failed, CHECKS.size(),
                CHECKS.stream().filter(c -> c.startsWith("FAIL")).map(c -> c.substring(5)).toList());
    }

    static final String SERVER_ID = "00000000-0000-0000-0000-000000000000";

    /** Owners of the chunks x0..x1 x z0..z1 in the overworld, counted. */
    static TreeMap<String, Integer> owners(TestServerContext srv, int x0, int x1, int z0, int z1) {
        return srv.computeOnServer(s -> {
            TreeMap<String, Integer> m = new TreeMap<>();
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) m.merge(owner(s, x, z), 1, Integer::sum);
            return m;
        });
    }

    /**
     * -Pdatapack=tools/community-server/dreamcraft-spawn-claim: the community server's data pack. It must claim the area
     * around the server's spawn (blocks 416..511 x 208..303 = chunks 26..31 x 13..18) for the server by itself, as soon
     * as a player is online and far from that player (the "anyway" keyword), and only once.
     */
    static void runPack(ClientGameTestContext ctx, java.nio.file.Path pack) {
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(4);
            mc.options.simulationDistance().set(5);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.PEACEFUL);
        }).create()) {
            for (int i = 0; i < 60; i++) {
                ctx.waitTicks(20);
                if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
            }
            TestServerContext srv = sp.getServer();
            BlockPos p = srv.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).blockPosition());
            log("player at {} (chunk {},{}), the spawn area is chunks 26..31 x 13..18", p, p.getX() >> 4, p.getZ() >> 4);
            TreeMap<String, Integer> before = owners(srv, 26, 31, 13, 18);
            check("before the data pack the spawn area is free", before.equals(new TreeMap<>(java.util.Map.of("free", 36))), before.toString());

            String copied = srv.computeOnServer(server -> {
                try {
                    java.nio.file.Path to = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.DATAPACK_DIR).resolve(pack.getFileName().toString());
                    ChatAd.copyDir(pack, to);
                    return to.toString();
                } catch (java.io.IOException e) {
                    return "copy failed: " + e;
                }
            });
            log("data pack copied to {}", copied);
            srv.runCommand("reload");
            ctx.waitTicks(120);
            TreeMap<String, Integer> after = owners(srv, 26, 31, 13, 18);
            check("the data pack claimed all 36 chunks of the spawn area for the server",
                    after.equals(new TreeMap<>(java.util.Map.of(SERVER_ID, 36))), after.toString());
            TreeMap<String, Integer> around = new TreeMap<>();
            for (int[] c : new int[][]{{25, 15}, {32, 15}, {28, 12}, {28, 19}})
                around.merge(srv.computeOnServer(s -> owner(s, c[0], c[1])), 1, Integer::sum);
            check("the chunks right next to the area stay free", around.equals(new TreeMap<>(java.util.Map.of("free", 4))), around.toString());
            int claimed = srv.computeOnServer(s -> {
                var board = s.getScoreboard();
                var obj = board.getObjective("dreamcraft_spawn");
                if (obj == null) return -1;
                var info = board.getPlayerScoreInfo(net.minecraft.world.scores.ScoreHolder.forNameOnly("#claimed"), obj);
                return info == null ? 0 : info.value();
            });
            check("#claimed is 1 afterwards (the console can read it)", claimed == 1, "#claimed = " + claimed);

            // once only: free the area again from the server side; the data pack must not claim it a second time
            srv.runCommand("execute as @p run oclaims server unclaim 416 208 511 303 anyway");
            ctx.waitTicks(120);
            TreeMap<String, Integer> again = owners(srv, 26, 31, 13, 18);
            check("it runs once: after an unclaim the area stays free", again.equals(new TreeMap<>(java.util.Map.of("free", 36))), again.toString());
            ctx.takeScreenshot("spawnclaim_pack");
        }
        long failed = CHECKS.stream().filter(c -> c.startsWith("FAIL")).count();
        log("RESULT {} {}/{} failed: {}", failed == 0 ? "PASS" : "FAIL", CHECKS.size() - failed, CHECKS.size(),
                CHECKS.stream().filter(c -> c.startsWith("FAIL")).map(c -> c.substring(5)).toList());
    }
}
