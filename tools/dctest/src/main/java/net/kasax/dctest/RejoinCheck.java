package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Release check (-Pscene=rejoin): leave a world and join it again, as a player who goes to the main menu and back
 * (player report, 18.12.2026: after joining again he fell through the world; the blocks were drawn, but he did not stand).
 * <ul>
 *   <li>singleplayer: a new world (survival); save and quit to the title screen and open the same world again, twice, in
 *       the same game; then a trip to new land, quit there and join again;</li>
 *   <li>with -Pserver=host:port the same on a dedicated server: join, disconnect, join again (twice), a trip, join again.</li>
 * </ul>
 * After every join the player must stand: 10 s after the world is drawn he is on the ground and has not fallen more than
 * 2 blocks; the chunk he is in is a real chunk on the client (not a cached stand-in such as Bobby's) and, in
 * singleplayer, loaded and entity-ticking on the server.
 * Every check logs "[rejoin] CHECK name PASS|FAIL: details", at the end "[rejoin] RESULT PASS|FAIL passed/total".
 */
final class RejoinCheck {
    private static final List<String> failed = new ArrayList<>();
    private static int total;

    private RejoinCheck() {
    }

    static void run(ClientGameTestContext ctx) {
        String server = System.getProperty("dc.server", "");
        if (server.isEmpty()) {
            singleplayer(ctx);
        } else {
            dedicated(ctx, server);
        }
        PackTest.LOG.info("[rejoin] RESULT {} {}/{} failed: {}", failed.isEmpty() ? "PASS" : "FAIL", total - failed.size(), total, failed);
    }

    private static void singleplayer(ClientGameTestContext ctx) {
        TestWorldSave save;
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.PEACEFUL);
        }).create()) {
            waitDrawn(ctx, 120);
            stands(ctx, sp, "singleplayer: first join");
            save = sp.getWorldSave();
        }
        for (int i = 1; i <= 2; i++) {
            try (TestSingleplayerContext sp = save.open()) {
                stands(ctx, sp, "singleplayer: main menu and back " + i);
            }
        }
        try (TestSingleplayerContext sp = save.open()) {
            trip(ctx, c -> sp.getServer().runCommand(c), "@a", "singleplayer");
            stands(ctx, sp, "singleplayer: after a trip to new land");
        }
        try (TestSingleplayerContext sp = save.open()) {
            stands(ctx, sp, "singleplayer: main menu and back after the trip");
        }
    }

    private static void dedicated(ClientGameTestContext ctx, String server) {
        if (!join(ctx, server, "server: first join")) return;
        Consumer<String> cmd = c -> ctx.runOnClient(mc -> mc.player.connection.sendCommand(c));
        cmd.accept("gamemode survival @s");
        ctx.waitTicks(60);
        stands(ctx, null, "server: first join");
        for (int i = 1; i <= 2; i++) {
            leave(ctx);
            if (!join(ctx, server, "server: join again " + i)) return;
            stands(ctx, null, "server: disconnect and join again " + i);
        }
        trip(ctx, cmd, "@s", "server");
        stands(ctx, null, "server: after a trip to new land");
        leave(ctx);
        if (!join(ctx, server, "server: join again after the trip")) return;
        stands(ctx, null, "server: disconnect and join again after the trip");
        leave(ctx);
    }

    /** Places to travel to, far from spawn; the first one with dry land near it is taken. */
    private static final int[][] TRIPS = {{1500, -900}, {-1400, 1100}, {1100, 1500}, {-900, -1600}, {2000, 300}, {-2000, -200}};
    private static int[] target = TRIPS[0];

    private static void trip(ClientGameTestContext ctx, Consumer<String> cmd, String who, String where) {
        double[] home = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        cmd.accept("gamemode spectator " + who);
        int[] spot = null;
        for (int[] t : TRIPS) {
            target = t;
            int tx = t[0], tz = t[1];
            cmd.accept("tp " + who + " " + tx + " 250 " + tz);
            for (int i = 0; i < 90; i++) {
                ctx.waitTicks(20);
                if (ctx.computeOnClient(mc -> mc.level != null && mc.level.getChunkSource().hasChunk(tx >> 4, tz >> 4)
                        && mc.level.getChunkSource().hasChunk((tx + 96) >> 4, (tz + 96) >> 4)
                        && mc.level.getChunkSource().hasChunk((tx - 96) >> 4, (tz - 96) >> 4))) break;
            }
            ctx.waitTicks(40);
            spot = ctx.computeOnClient(mc -> dry(mc, tx, tz));
            PackTest.LOG.info("[rejoin] trip to {} / {}: {}", tx, tz, spot == null ? "no dry land" : spot[0] + " " + spot[1] + " " + spot[2]);
            if (spot != null) break;
        }
        if (spot == null) {
            cmd.accept("tp " + who + " " + home[0] + " " + home[1] + " " + home[2]);
            cmd.accept("gamemode survival " + who);
            ctx.waitTicks(60);
            record(where + ": the trip takes the player to new land", false, "no dry land near any of the trip places");
            return;
        }
        cmd.accept("tp " + who + " " + spot[0] + " " + spot[1] + " " + spot[2]);
        cmd.accept("gamemode survival " + who);
        ctx.waitTicks(60);
        moved(ctx, where);
    }

    /** The first spot within 96 blocks of x / z whose top block is solid and not a fluid; null if there is none. */
    private static int[] dry(Minecraft mc, int cx, int cz) {
        for (int r = 0; r <= 96; r += 8) {
            for (int dx = -r; dx <= r; dx += 8) {
                for (int dz = -r; dz <= r; dz += 8) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int x = cx + dx, z = cz + dz;
                    if (!mc.level.getChunkSource().hasChunk(x >> 4, z >> 4)) continue;
                    int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    var top = mc.level.getBlockState(new BlockPos(x, y - 1, z));
                    if (y > mc.level.getMinY() + 1 && top.getFluidState().isEmpty() && !top.isAir()) return new int[]{x, y, z};
                }
            }
        }
        return null;
    }

    /** The trip really took the player to the new land. */
    private static void moved(ClientGameTestContext ctx, String where) {
        double[] xz = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
        record(where + ": the trip takes the player to new land", Math.abs(xz[0] - target[0]) < 120 && Math.abs(xz[1] - target[1]) < 120,
                String.format("at x %.0f, z %.0f (trip to %d, %d)", xz[0], xz[1], target[0], target[1]));
    }

    private static boolean join(ClientGameTestContext ctx, String server, String name) {
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(server),
                new ServerData("dctest", server, ServerData.Type.OTHER), false, null));
        ctx.waitFor(mc -> (mc.player != null && mc.level != null) || mc.gui.screen() instanceof DisconnectedScreen, 20 * 600);
        boolean joined = ctx.computeOnClient(mc -> mc.player != null && mc.level != null);
        if (!joined) {
            record(name, false, "refused, see the disconnect reason in the log");
            return false;
        }
        ctx.waitTicks(40);
        ctx.setScreen(() -> null);
        return true;
    }

    private static void leave(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.disconnect(new TitleScreen(), false));
        ctx.waitFor(mc -> mc.level == null, 20 * 120);
        ctx.waitTicks(40);
    }

    /** The player stands 10 s after the world is drawn: on the ground, not fallen, in a real and loaded chunk. */
    private static void stands(ClientGameTestContext ctx, TestSingleplayerContext sp, String name) {
        boolean drawn = waitDrawn(ctx, 120);
        double y0 = ctx.computeOnClient(mc -> mc.player.getY());
        ctx.waitTicks(200);
        String[] c = ctx.computeOnClient(RejoinCheck::clientState);
        double y1 = Double.parseDouble(c[0]);
        boolean onGround = Boolean.parseBoolean(c[1]);
        boolean hasChunk = Boolean.parseBoolean(c[2]);
        String chunkClass = c[3];
        int chunks = Integer.parseInt(c[4]);
        boolean real = hasChunk && chunkClass.startsWith("net.minecraft.");
        String srv = "";
        boolean serverOk = true;
        if (sp != null) {
            srv = sp.getServer().computeOnServer(server -> {
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                ServerLevel l = (ServerLevel) p.level();
                BlockPos b = p.blockPosition();
                return l.hasChunkAt(b) + "," + l.isPositionEntityTicking(b) + "," + Math.round(p.getY() * 10) / 10.0 + ","
                        + l.getChunkSource().getLoadedChunksCount();
            });
            String[] s = srv.split(",");
            serverOk = Boolean.parseBoolean(s[0]) && Boolean.parseBoolean(s[1]);
        }
        boolean fell = y0 - y1 > 2;
        boolean ok = drawn && onGround && !fell && real && chunks >= 25 && serverOk;
        record(name + ": the player stands", ok, String.format(
                "drawn %s, y %.1f -> %.1f after 10 s, on ground %s, chunk at the player %s (%s), client chunks %d%s",
                drawn, y0, y1, onGround, hasChunk ? "loaded" : "MISSING", chunkClass, chunks,
                sp != null ? ", server: chunk loaded, entity-ticking, y, chunks = " + srv : ""));
        ctx.takeScreenshot("rejoin_" + total);
    }

    private static String[] clientState(Minecraft mc) {
        var p = mc.player;
        int cx = p.getBlockX() >> 4, cz = p.getBlockZ() >> 4;
        boolean has = mc.level.getChunkSource().hasChunk(cx, cz);
        String cls = has ? mc.level.getChunk(cx, cz).getClass().getName() : "none";
        return new String[]{String.valueOf(p.getY()), String.valueOf(p.onGround()), String.valueOf(has), cls,
                String.valueOf(mc.level.getChunkSource().getLoadedChunksCount())};
    }

    private static boolean waitDrawn(ClientGameTestContext ctx, int seconds) {
        for (int i = 0; i < seconds; i++) {
            ctx.waitTicks(20);
            if (i > 3 && ctx.computeOnClient(mc -> mc.level != null && mc.levelRenderer.hasRenderedAllSections())) return true;
        }
        return false;
    }

    private static void record(String name, boolean ok, String details) {
        total++;
        if (!ok) failed.add(name);
        PackTest.LOG.info("[rejoin] CHECK {} {}: {}", name, ok ? "PASS" : "FAIL", details);
    }
}
