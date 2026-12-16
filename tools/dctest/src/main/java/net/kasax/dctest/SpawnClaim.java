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
        if (Boolean.getBoolean("dc.console")) {
            runConsole(ctx);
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

    /** What the console printed (the command source of {@link #console}); OPAC answers later, so it is a shared list. */
    static final List<String> CONSOLE = new CopyOnWriteArrayList<>();

    /** Runs a command like the server console does (level 4, output collected in CONSOLE); returns its new lines. */
    static List<String> console(ClientGameTestContext ctx, TestServerContext srv, String command, int ticks) {
        int n = CONSOLE.size();
        srv.runOnServer(s -> {
            net.minecraft.commands.CommandSource sink = new net.minecraft.commands.CommandSource() {
                @Override public void sendSystemMessage(net.minecraft.network.chat.Component c) { CONSOLE.add(c.getString()); }
                @Override public boolean acceptsSuccess() { return true; }
                @Override public boolean acceptsFailure() { return true; }
                @Override public boolean shouldInformAdmins() { return false; }
            };
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSource(sink), command);
        });
        ctx.waitTicks(ticks);
        List<String> got = new ArrayList<>(CONSOLE.subList(n, CONSOLE.size()));
        log("console> {} -> {}", command, got);
        return got;
    }

    /** The first number in the console's answer to a fill, -1 when there is none ("No blocks were filled"). */
    static int filled(List<String> answer) {
        for (String l : answer) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(l);
            if (l.startsWith("Successfully") && m.find()) return Integer.parseInt(m.group(1));
        }
        return -1;
    }

    /**
     * The TNT check the console can do on the live server: a 3x3x3 stone cube at y 299..301 around (x, 300, z), built only
     * where all 27 blocks are air (structure_void first, so nothing else is touched), TNT in its middle, then the stone
     * that is left is counted (stone -> glass) and the cube removed again. Returns the stone left of 26, -1 when the
     * place was not free.
     */
    static int consoleBlast(ClientGameTestContext ctx, TestServerContext srv, int x, int z) {
        String box = (x - 1) + " 299 " + (z - 1) + " " + (x + 1) + " 301 " + (z + 1);
        boolean loaded = console(ctx, srv, "forceload query " + x + " " + z, 2).stream().anyMatch(l -> l.contains("is marked"));
        if (!loaded) console(ctx, srv, "forceload add " + x + " " + z, 20);
        int left = -1;
        if (filled(console(ctx, srv, "fill " + box + " minecraft:structure_void replace minecraft:air", 2)) == 27) {
            console(ctx, srv, "fill " + box + " minecraft:stone replace minecraft:structure_void", 2);
            console(ctx, srv, "setblock " + x + " 300 " + z + " minecraft:air", 2);
            console(ctx, srv, "summon minecraft:tnt " + x + ".5 300 " + z + ".5 {fuse:2}", 40);
            left = Math.max(0, filled(console(ctx, srv, "fill " + box + " minecraft:glass replace minecraft:stone", 2)));
            console(ctx, srv, "fill " + box + " minecraft:air replace minecraft:glass", 2);
        } else {
            console(ctx, srv, "fill " + box + " minecraft:air replace minecraft:structure_void", 2);
        }
        if (!loaded) console(ctx, srv, "forceload remove " + x + " " + z, 2);
        return left;
    }

    /**
     * -Pconsole: the commands the community server's console sends (bisect1612.py claim), from the server's own command
     * source like the console. The claim of the spawn area for the server (blocks 416..511 x 208..303 = chunks 26..31 x
     * 13..18, far from the player: "anyway") run as the op that is online, then the check the console can do itself:
     * TNT in a stone cube high above the spawn breaks nothing, while the same blast outside does. A data pack cannot make
     * the claim: functions are parsed on a worker thread, where OPAC's "server" literal does not load ("Failed to load
     * function"), and OPAC wants the player who runs it to be an op (level 2) or to have its permission node.
     */
    static void runConsole(ClientGameTestContext ctx) {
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
            String name = srv.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getScoreboardName());
            log("player {} at {} (chunk {},{}), the spawn area is chunks 26..31 x 13..18", name, p, p.getX() >> 4, p.getZ() >> 4);
            TreeMap<String, Integer> before = owners(srv, 26, 31, 13, 18);
            check("before the claim the spawn area is free", before.equals(new TreeMap<>(java.util.Map.of("free", 36))), before.toString());

            int chat = CHAT.size();
            List<String> answer = console(ctx, srv, "execute as " + name + " run oclaims server claim 416 208 511 303 anyway", 100);
            log("OPAC in the player's chat: {}", CHAT.subList(chat, CHAT.size()));
            TreeMap<String, Integer> after = owners(srv, 26, 31, 13, 18);
            check("the console claims all 36 chunks of the spawn area for the server (op online, far away)",
                    after.equals(new TreeMap<>(java.util.Map.of(SERVER_ID, 36))), after + ", console: " + answer);
            TreeMap<String, Integer> around = new TreeMap<>();
            for (int[] c : new int[][]{{25, 15}, {32, 15}, {28, 12}, {28, 19}})
                around.merge(srv.computeOnServer(s -> owner(s, c[0], c[1])), 1, Integer::sum);
            check("the chunks right next to the area stay free", around.equals(new TreeMap<>(java.util.Map.of("free", 4))), around.toString());

            int in = consoleBlast(ctx, srv, 470, 262);
            int out = consoleBlast(ctx, srv, 600, 262);
            check("console check: TNT high above the spawn breaks nothing inside the claim", in == 26, in + " of 26 stone left");
            check("console check: the same blast outside the claim breaks stone (control)", out >= 0 && out < 26, out + " of 26 stone left");
            int glass = srv.computeOnServer(s -> {
                int g = 0;
                for (int[] c : new int[][]{{470, 262}, {600, 262}})
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dy = -1; dy <= 1; dy++)
                            for (int dz = -1; dz <= 1; dz++)
                                if (!s.overworld().getBlockState(new BlockPos(c[0] + dx, 300 + dy, c[1] + dz)).isAir()) g++;
                return g;
            });
            check("console check: the test cubes are gone again", glass == 0, glass + " blocks left");

            List<String> undo = console(ctx, srv, "execute as " + name + " run oclaims server unclaim 416 208 511 303 anyway", 100);
            TreeMap<String, Integer> freed = owners(srv, 26, 31, 13, 18);
            check("the console unclaims it again", freed.equals(new TreeMap<>(java.util.Map.of("free", 36))), freed + ", console: " + undo);
            ctx.takeScreenshot("spawnclaim_console");
        }
        long failed = CHECKS.stream().filter(c -> c.startsWith("FAIL")).count();
        log("RESULT {} {}/{} failed: {}", failed == 0 ? "PASS" : "FAIL", CHECKS.size() - failed, CHECKS.size(),
                CHECKS.stream().filter(c -> c.startsWith("FAIL")).map(c -> c.substring(5)).toList());
    }
}
