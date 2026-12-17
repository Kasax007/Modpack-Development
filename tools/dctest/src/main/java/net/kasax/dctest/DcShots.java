package net.kasax.dctest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Shots of the Dreamcraft TikTok v3 ("The Dream"): one per highlight of the pack, from the first tree to the Dream Star,
 * filmed with the player (skin -Ddc.skin) in every picture. Places are searched once and remembered in a poses file
 * (-Ddc.poses, default out/poses.txt), so a later run with shaders goes straight there. Actions run at fixed game ticks
 * of a take ({@link #film}); frames are 30 fps of game time (3 frames = 2 ticks). The world seed is fixed
 * ("dreamcraft-film"), so every search finds the same place in every run.
 */
final class DcShots {
    static final Set<String> SHOTS = Set.of("wake_vista", "glide", "biome_lavender", "biome_sky", "outro",
            "tree_fall", "questbook", "questbook_gui", "village_walk", "tavern", "kitchen", "farm", "pets_meadow",
            "class_wizard", "class_paladin", "class_archer", "class_rogue", "mutant", "castle_reveal",
            "cave_diamonds", "tech_workshop", "quarry", "nether_portal", "nether_jungle", "ember_pup",
            "end_islands", "dragon", "elytra", "raft_sail", "sharks", "lighthouse", "dive_city", "leviathan",
            "dream_star", "m_backpack", "m_waystone", "m_snail", "m_animals", "m_moobloom", "m_graveyard", "m_wand");

    private final Film f;
    private final ClientGameTestContext ctx;
    private final TestSingleplayerContext sp;

    DcShots(Film f, ClientGameTestContext ctx, TestSingleplayerContext sp) {
        this.f = f;
        this.ctx = ctx;
        this.sp = sp;
    }

    // ------------------------------------------------------------------ remembered places

    private static final Path POSES = Path.of(System.getProperty("dc.poses", System.getProperty("dc.out", ".") + "/poses.txt"));
    private static final Map<String, String> CACHE = load();
    private static final String SUFFIX = System.getProperty("dc.suffix", "");

    private static Map<String, String> load() {
        Map<String, String> m = new LinkedHashMap<>();
        try {
            if (Files.exists(POSES)) {
                for (String l : Files.readAllLines(POSES)) {
                    int t = l.indexOf('\t');
                    if (t > 0) m.put(l.substring(0, t), l.substring(t + 1).trim());
                }
            }
        } catch (IOException e) {
            PackTest.LOG.warn("[dctest] poses {}: {}", POSES, e.toString());
        }
        PackTest.LOG.info("[dctest] {} remembered places in {}", m.size(), POSES);
        return m;
    }

    private static void save() {
        StringBuilder b = new StringBuilder();
        CACHE.forEach((k, v) -> b.append(k).append('\t').append(v).append('\n'));
        try {
            Files.createDirectories(POSES.toAbsolutePath().getParent());
            Files.writeString(POSES, b.toString());
        } catch (IOException e) {
            PackTest.LOG.warn("[dctest] poses {}: {}", POSES, e.toString());
        }
    }

    /** Moves the player to the remembered place {@code key}, or finds it with {@code search} and remembers it. */
    private boolean failed;

    /** A search marks itself failed: its place is not remembered (the next run searches again). */
    private void fail(String what) {
        failed = true;
        PackTest.LOG.warn("[dctest] search failed: {}", what);
    }

    private void spot(String key, Runnable search) {
        String v = CACHE.get(key);
        if (v != null) {
            String[] a = v.split(" ");
            f.cmd("execute in " + a[0] + " run tp @p " + a[1] + " " + a[2] + " " + a[3] + " " + a[4] + " " + a[5]);
            ctx.waitTicks(30);
            PackTest.LOG.info("[dctest] place {} (remembered): {}", key, v);
            return;
        }
        failed = false;
        search.run();
        if (failed) {
            PackTest.LOG.warn("[dctest] place {} not found (not remembered)", key);
            return;
        }
        double[] p = f.pose();
        String val = fmt("%s %.3f %.3f %.3f %.2f %.2f", dim(), p[0], p[1], p[2], p[3], p[4]);
        CACHE.put(key, val);
        save();
        PackTest.LOG.info("[dctest] place {} (found): {}", key, val);
    }

    /** Remembers a value (a position found by a search) under {@code key}. */
    private int[] remember(String key, java.util.function.Supplier<int[]> search) {
        String v = CACHE.get(key);
        if (v != null) {
            String[] a = v.split(" ");
            int[] r = new int[a.length];
            for (int i = 0; i < a.length; i++) r[i] = Integer.parseInt(a[i]);
            return r;
        }
        int[] r = search.get();
        if (r != null) {
            StringBuilder b = new StringBuilder();
            for (int x : r) b.append(b.isEmpty() ? "" : " ").append(x);
            CACHE.put(key, b.toString());
            save();
            PackTest.LOG.info("[dctest] found {}: {}", key, b);
        }
        return r;
    }

    private String dim() {
        return sp.getServer().computeOnServer(server -> {
            String s = player(server).level().dimension().toString();
            int i = s.lastIndexOf(" / ");
            return i >= 0 ? s.substring(i + 3, s.length() - 1) : "minecraft:overworld";
        });
    }

    // ------------------------------------------------------------------ helpers

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static ServerLevel level(MinecraftServer server, String dim) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dim)));
    }

    private static String fmt(String pattern, Object... args) {
        return String.format(Locale.ROOT, pattern, args);
    }

    private void c(String... cs) {
        f.cmds(cs);
    }

    /** Absolute command in the raft dimension. */
    private void r(String... cs) {
        for (String s : cs) f.cmd("execute in raft:raftdim run " + s);
    }

    private void mode(String m) {
        c("gamemode " + m + " @p");
    }

    private void effect(String e, int amp) {
        c("effect give @p minecraft:" + e + " infinite " + amp + " true");
    }

    private void hands(String main, String off) {
        c("item replace entity @p weapon.mainhand with " + main, "item replace entity @p weapon.offhand with " + off);
    }

    private void armor(String head, String chest, String legs, String feet) {
        c("item replace entity @p armor.head with " + head, "item replace entity @p armor.chest with " + chest,
                "item replace entity @p armor.legs with " + legs, "item replace entity @p armor.feet with " + feet);
    }

    private void face(float yaw, float pitch) {
        c(fmt("execute as @p at @p run tp @p ~ ~ ~ %.1f %.1f", yaw, pitch));
        ctx.waitTicks(3);
    }

    /** Teleports the player by (dx, dz) blocks onto the ground there (heightmap of the current dimension). */
    private void move(double dx, double dz, float yaw, float pitch) {
        sp.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            ServerLevel level = (ServerLevel) p.level();
            double x = p.getX() + dx, z = p.getZ() + dz;
            level.getChunk(((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4);
            var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, 0, z));
            p.teleportTo(level, Math.floor(x) + 0.5, top.getY(), Math.floor(z) + 0.5, Set.of(), yaw, pitch, true);
        });
        ctx.waitTicks(10);
    }

    /** Teleports the player to absolute coordinates in its dimension. */
    private void tp(double x, double y, double z, float yaw, float pitch) {
        sp.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            p.teleportTo((ServerLevel) p.level(), x, y, z, Set.of(), yaw, pitch, true);
        });
        ctx.waitTicks(5);
    }

    private void key(Function<Options, KeyMapping> k, boolean down) {
        if (down) ctx.getInput().holdKey(k);
        else ctx.getInput().releaseKey(k);
    }

    private void slotKey(int n, boolean down) {
        if (down) ctx.getInput().holdKey(InputConstants.KEY_1 + n);
        else ctx.getInput().releaseKey(InputConstants.KEY_1 + n);
    }

    private void lookAt(BlockPos b) {
        ctx.getInput().lookAt(b);
    }

    /** Before every shot: creative, no effects, empty inventory, camera behind, no flying, no HUD. */
    private void begin() {
        c("gamemode creative @p", "effect clear @p", "clear @p", "ride @p dismount", "weather clear");
        f.fly(false);
        f.camera(CameraType.THIRD_PERSON_BACK);
        f.hud(false);
        ctx.runOnClient(mc -> mc.options.autoJump().set(false));
        FilmState.freeCam = null;
        f.portrait();
    }

    /** After every shot: keys up, screens closed, creatures and items around the player gone. */
    private void end() {
        for (Function<Options, KeyMapping> k : List.<Function<Options, KeyMapping>>of(o -> o.keyUp, o -> o.keyUse, o -> o.keyAttack,
                o -> o.keyJump, o -> o.keySprint, o -> o.keyShift, o -> o.keyLeft, o -> o.keyRight)) {
            ctx.getInput().releaseKey(k);
        }
        ctx.getInput().releaseShift();
        ctx.setScreen(() -> null);
        FilmState.freeCam = null;
        c("ride @p dismount", "effect clear @p", "clear @p");
        c("execute at @p run kill @e[type=!minecraft:player,distance=..96]");
        ctx.waitTicks(2);
        c("gamemode creative @p");
    }

    /** Settles at the current place (chunks loaded and meshed) before a take. */
    private void ready() {
        f.portrait();
        f.settle(SETTLE_MAX);
    }

    /** -Ddc.settlemax: the longest wait for a place to settle (scout runs: shorter). */
    private static final int SETTLE_MAX = Integer.getInteger("dc.settlemax", 900);

    /** Films a take into out/name (plus -Ddc.suffix); {@code at} maps a game tick of the take to an action. */
    private void film(String name, int frames, FilmCam cam, Map<Integer, Runnable> at) {
        int[] t = {0};
        f.frames(name + SUFFIX, frames, () -> {
            Runnable a = at.get(t[0]);
            if (a != null) a.run();
            t[0]++;
        }, cam);
    }

    private void film(String name, int frames, FilmCam cam) {
        film(name, frames, cam, Map.of());
    }

    /** Actions at ticks (builder). */
    private static final class At {
        final Map<Integer, Runnable> m = new HashMap<>();

        At at(int tick, Runnable r) {
            Runnable old = m.get(tick);
            m.put(tick, old == null ? r : () -> {
                old.run();
                r.run();
            });
            return this;
        }
    }

    /** A camera orbit around the player: angle a from straight ahead of the player (0) clockwise seen from above. */
    private static FilmCam orbit(double yaw, double r, double h0, double h1, double a0, double a1, double lookDy) {
        FilmCam cam = FilmCam.around(yaw);
        for (int k = 0; k <= 4; k++) {
            double u = k / 4.0, a = Math.toRadians(a0 + (a1 - a0) * u);
            cam.pos(r * Math.sin(a), h0 + (h1 - h0) * u, r * Math.cos(a));
        }
        return cam.lookPlayer(lookDy);
    }

    // ------------------------------------------------------------------ searches

    /**
     * A summit with a deep drop in front (generator heights, nothing generated while searching): rings every 64 blocks
     * up to 3000 around (x, z); from every point at least 140 high it climbs to the local top (steps of 8, 4, 2 blocks),
     * then looks in 16 directions how far the ground falls within 72 blocks (dry ground only). The best of the first
     * twelve summits (drop, then height) wins; a drop of 90 or more ends the search at once. The player stands on it,
     * facing the drop.
     */
    private void findMountain(int x0, int z0) {
        int[] best = sp.getServer().computeOnServer(server -> {
            ServerLevel level = server.overworld();
            var gen = level.getChunkSource().getGenerator();
            var rs = level.getChunkSource().randomState();
            var surf = Heightmap.Types.WORLD_SURFACE_WG;
            var floor = Heightmap.Types.OCEAN_FLOOR_WG;
            java.util.function.BiFunction<Integer, Integer, Integer> hAt = (x, z) -> gen.getBaseHeight(x, z, surf, level, rs);
            Set<Long> seen = new java.util.HashSet<>();
            int[] top = null;
            double topScore = -1;
            int found = 0;
            for (int r = 0; r <= 3000 && found < 12; r += 64) {
                int n = Math.max(1, (int) (2 * Math.PI * r / 64));
                for (int i = 0; i < n && found < 12; i++) {
                    double a = 2 * Math.PI * i / n;
                    int x = x0 + (int) Math.round(Math.cos(a) * r), z = z0 + (int) Math.round(Math.sin(a) * r);
                    int h = hAt.apply(x, z);
                    if (h < 140) continue;
                    // climb to the local top
                    for (int step : new int[]{8, 4, 2}) {
                        for (int guard = 0; guard < 40; guard++) {
                            int bx = x, bz = z, bh = h;
                            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
                                int hh = hAt.apply(x + d[0] * step, z + d[1] * step);
                                if (hh > bh) {
                                    bh = hh;
                                    bx = x + d[0] * step;
                                    bz = z + d[1] * step;
                                }
                            }
                            if (bh == h) break;
                            x = bx;
                            z = bz;
                            h = bh;
                        }
                    }
                    if (!seen.add(((long) (x >> 3) << 32) ^ (z >> 3 & 0xffffffffL))) continue;
                    if (h != gen.getBaseHeight(x, z, floor, level, rs)) continue;
                    int bestK = -1, bestDrop = 0;
                    for (int k = 0; k < 16; k++) {
                        double d = Math.toRadians(k * 22.5);
                        int minH = h;
                        boolean ok = true;
                        for (int s2 = 6; s2 <= 72; s2 += 6) {
                            int xx = x + (int) Math.round(-Math.sin(d) * s2), zz = z + (int) Math.round(Math.cos(d) * s2);
                            int hh = hAt.apply(xx, zz);
                            if (hh != gen.getBaseHeight(xx, zz, floor, level, rs)) ok = false;
                            if (s2 <= 12 && hh > h + 1) ok = false;           // nothing right in front of the view
                            minH = Math.min(minH, hh);
                        }
                        if (ok && h - minH > bestDrop) {
                            bestDrop = h - minH;
                            bestK = k;
                        }
                    }
                    if (bestK < 0 || bestDrop < 50) continue;
                    found++;
                    double score = bestDrop + 0.25 * (h - 140);
                    PackTest.LOG.info("[dctest] summit {} {} {}: drop {} towards yaw {} (score {})", x, h, z, bestDrop, bestK * 22.5, (int) score);
                    if (score > topScore) {
                        topScore = score;
                        top = new int[]{x, h, z, bestK, bestDrop};
                    }
                    if (bestDrop >= 90) found = 12;
                }
            }
            return top;
        });
        if (best == null) {
            PackTest.LOG.warn("[dctest] no mountain found, using a peak");
            f.findLand(List.of("terralith:alpine_highlands", "minecraft:jagged_peaks", "minecraft:meadow"), 30);
            f.peak(48);
            f.vantage(8);
            return;
        }
        PackTest.LOG.info("[dctest] mountain at {} {} {}, drop {} towards yaw {}", best[0], best[1], best[2], best[4], best[3] * 22.5);
        c(fmt("execute in minecraft:overworld run tp @p %d %d %d", best[0], best[1] + 20, best[2]));
        ctx.waitTicks(40);
        float yaw = best[3] * 22.5f;
        sp.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            var top = p.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.blockPosition());
            p.teleportTo((ServerLevel) p.level(), top.getX() + 0.5, top.getY(), top.getZ() + 0.5, Set.of(), yaw, 8, true);
        });
        ctx.waitTicks(20);
    }

    /** A flat meadow for the sets (flowers if possible). */
    private void meadow() {
        spot("meadow", () -> {
            c("execute in minecraft:overworld run tp @p 240 200 -240");
            if (!f.findLand(List.of("minecraft:flower_forest", "minecraft:meadow", "terralith:lavender_valley", "terralith:blooming_valley",
                    "minecraft:sunflower_plains"), 2) && !f.findLand(Film.FLAT, 2)) {
                fail("meadow");
            }
            face(0, 0);
        });
    }

    static final List<String> FLOWERS = List.of("minecraft:flower_forest", "minecraft:meadow", "terralith:lavender_valley",
            "terralith:blooming_valley", "minecraft:sunflower_plains");

    /**
     * A flat place for a set near the meadow: the nearest land within one block of flat (8 blocks around) seen from the
     * meadow plus (dx, dz), in one of the biomes (else any flat biome). Remembered under its own key.
     */
    private void place(String key, int dx, int dz, List<String> biomes) {
        spot(key, () -> {
            meadow();
            double[] m = f.pose();
            for (int attempt = 0; attempt < 4; attempt++) {
                c(fmt("execute in minecraft:overworld run tp @p %.1f 200 %.1f", m[0] + dx + attempt * 70, m[2] + dz + attempt * 30));
                ctx.waitTicks(10);
                if (!f.findLand(biomes, 1) && !f.findLand(Film.FLAT, 1)) {
                    fail(key);
                    return;
                }
                double[] q = f.pose();
                boolean taken = false;
                for (Map.Entry<String, String> e : CACHE.entrySet()) {
                    if (!e.getKey().startsWith("set_") || e.getKey().equals(key)) continue;
                    String[] a = e.getValue().split(" ");
                    if (Math.hypot(Double.parseDouble(a[1]) - q[0], Double.parseDouble(a[3]) - q[2]) < 32) taken = true;
                }
                if (!taken) break;
                PackTest.LOG.info("[dctest] place {}: {} {} is taken by another set, searching on", key, (int) q[0], (int) q[2]);
            }
            face(0, 0);
        });
        // no tree may stand between the camera and the set
        clearTrees(12, 10, 14, 22, true);
    }

    /** Removes leaves (with logs: whole trees) in the box ~-r ~-2 ~-back .. ~r ~up ~front around the player (world axes). */
    private void clearTrees(int r, int back, int front, int up, boolean logs) {
        c(fmt("fill ~-%d ~-2 ~-%d ~%d ~%d ~%d minecraft:air replace #minecraft:leaves", r, back, r, up, front));
        if (logs) c(fmt("fill ~-%d ~-2 ~-%d ~%d ~%d ~%d minecraft:air replace #minecraft:logs", r, back, r, up, front));
    }

    /**
     * Clears every block from the player's feet up in (2r+1)-cubes along a path of points relative to the player
     * ({right, up, forward} at the given yaw, as in {@link FilmCam#around}): the corridor a drone flies through and
     * looks along, so foliage cannot fill the frame. Nothing below the player's feet is touched.
     */
    private void clearAlong(double yaw, int r, double[]... keys) {
        double[] p = f.pose();
        double a = Math.toRadians(yaw);
        double fx = -Math.sin(a), fz = Math.cos(a), rx = -Math.cos(a), rz = -Math.sin(a);
        int bx = (int) Math.floor(p[0]), by = (int) Math.floor(p[1]), bz = (int) Math.floor(p[2]);
        Set<String> done = new java.util.HashSet<>();
        for (int k = 0; k + 1 < keys.length; k++) {
            double[] u = keys[k], v = keys[k + 1];
            int n = (int) Math.ceil(Math.sqrt(Math.pow(v[0] - u[0], 2) + Math.pow(v[1] - u[1], 2) + Math.pow(v[2] - u[2], 2))) + 1;
            for (int i = 0; i <= n; i++) {
                double t = (double) i / n;
                double rr = u[0] + (v[0] - u[0]) * t, uu = u[1] + (v[1] - u[1]) * t, ff = u[2] + (v[2] - u[2]) * t;
                int x = (int) Math.floor(p[0] + rx * rr + fx * ff) - bx, y = (int) Math.floor(p[1] + uu) - by;
                int z = (int) Math.floor(p[2] + rz * rr + fz * ff) - bz;
                if (!done.add(x + "," + y + "," + z)) continue;
                c(fmt("fill ~%d ~%d ~%d ~%d ~%d ~%d minecraft:air", x - r, Math.max(0, y - r), z - r, x + r, y + r, z + r));
            }
        }
    }

    /** Nearest structure of the given ids from (x, z) in a dimension: {x, z} of its start chunk's middle, or null. */
    private int[] locate(String dim, List<String> ids, int x, int z, int radiusChunks) {
        return sp.getServer().computeOnServer(server -> {
            ServerLevel level = level(server, dim);
            if (level == null) return null;
            var reg = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            List<net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> hs = new ArrayList<>();
            for (String id : ids) {
                reg.get(ResourceKey.create(Registries.STRUCTURE, Identifier.parse(id))).ifPresent(hs::add);
            }
            if (hs.isEmpty()) return null;
            var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(hs),
                    new BlockPos(x, 64, z), radiusChunks, false);
            if (found == null) return null;
            BlockPos p = found.getFirst();
            PackTest.LOG.info("[dctest] located {} at {} {}", found.getSecond().unwrapKey().map(Object::toString).orElse("?"), p.getX(), p.getZ());
            return new int[]{p.getX(), p.getZ()};
        });
    }

    /** Bounding box {minX, minY, minZ, maxX, maxY, maxZ} of a structure start in the chunk at (x, z), or null. */
    private int[] box(String dim, List<String> ids, int x, int z) {
        return sp.getServer().computeOnServer(server -> {
            ServerLevel level = level(server, dim);
            var chunk = level.getChunk(x >> 4, z >> 4);
            var reg = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            for (String id : ids) {
                var h = reg.get(ResourceKey.create(Registries.STRUCTURE, Identifier.parse(id)));
                if (h.isEmpty()) continue;
                var start = chunk.getStartForStructure(h.get().value());
                if (start != null && start.isValid()) {
                    var bb = start.getBoundingBox();
                    return new int[]{bb.minX(), bb.minY(), bb.minZ(), bb.maxX(), bb.maxY(), bb.maxZ()};
                }
            }
            return null;
        });
    }

    /** The block of the given id nearest to (x, y, z) within r blocks (chunks are generated as needed), or null. */
    private int[] findBlock(String dim, String id, int x, int y, int z, int r, int ry) {
        return sp.getServer().computeOnServer(server -> {
            ServerLevel level = level(server, dim);
            var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
            for (int cx = (x - r) >> 4; cx <= (x + r) >> 4; cx++) {
                for (int cz = (z - r) >> 4; cz <= (z + r) >> 4; cz++) level.getChunk(cx, cz);
            }
            BlockPos best = null;
            double bd = Double.MAX_VALUE;
            var m = new BlockPos.MutableBlockPos();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (int dy = -ry; dy <= ry; dy++) {
                        m.set(x + dx, y + dy, z + dz);
                        if (level.getBlockState(m).is(block)) {
                            double d = dx * dx + dy * dy + dz * dz;
                            if (d < bd) {
                                bd = d;
                                best = m.immutable();
                            }
                        }
                    }
                }
            }
            return best == null ? null : new int[]{best.getX(), best.getY(), best.getZ()};
        });
    }

    /** Open sea in the raft dimension: the nearest spot (rings every 64 blocks) whose floor stays below Y 92 within 48. */
    private int[] sea(int x, int z) {
        return sp.getServer().computeOnServer(server -> {
            ServerLevel level = level(server, "raft:raftdim");
            var gen = level.getChunkSource().getGenerator();
            var rs = level.getChunkSource().randomState();
            for (int r = 0; r <= 3000; r += 64) {
                int n = Math.max(1, (int) (2 * Math.PI * r / 64));
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n;
                    int cx = x + (int) Math.round(Math.cos(a) * r), cz = z + (int) Math.round(Math.sin(a) * r);
                    boolean free = true;
                    for (int dx = -48; free && dx <= 48; dx += 16) {
                        for (int dz = -48; dz <= 48; dz += 16) {
                            if (gen.getBaseHeight(cx + dx, cz + dz, Heightmap.Types.OCEAN_FLOOR_WG, level, rs) > 92) {
                                free = false;
                                break;
                            }
                        }
                    }
                    if (free) return new int[]{cx, cz};
                }
            }
            return new int[]{x, z};
        });
    }

    /**
     * A cave room near the player: columns around it (rings up to 40 blocks), from Y 16 down to -48, a floor with air
     * above whose 9x5x9 box is at least 55% air. Returns the feet position, or null.
     */
    private int[] findCave() {
        return sp.getServer().computeOnServer(server -> {
            ServerPlayer p = player(server);
            ServerLevel level = (ServerLevel) p.level();
            int x0 = p.getBlockX(), z0 = p.getBlockZ();
            int[] best = null;
            int bestAir = 0;
            var m = new BlockPos.MutableBlockPos();
            for (int r = 0; r <= 40; r += 8) {
                int n = Math.max(1, (int) (2 * Math.PI * r / 8));
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n;
                    int x = x0 + (int) Math.round(Math.cos(a) * r), z = z0 + (int) Math.round(Math.sin(a) * r);
                    level.getChunk(x >> 4, z >> 4);
                    for (int y = 16; y >= -48; y--) {
                        m.set(x, y, z);
                        if (!level.getBlockState(m).isAir() || !level.getBlockState(m.above()).isAir()) continue;
                        if (!level.getBlockState(m.below()).isSolid()) continue;
                        if (!level.getFluidState(m.below()).isEmpty()) continue;
                        int air = 0;
                        for (int dx = -4; dx <= 4; dx++) {
                            for (int dz = -4; dz <= 4; dz++) {
                                for (int dy = 0; dy < 5; dy++) {
                                    var q = new BlockPos(x + dx, y + dy, z + dz);
                                    if (level.getBlockState(q).isAir() && level.getFluidState(q).isEmpty()) air++;
                                }
                            }
                        }
                        if (air > bestAir) {
                            bestAir = air;
                            best = new int[]{x, y, z};
                        }
                    }
                }
                if (bestAir >= 225) break;
            }
            PackTest.LOG.info("[dctest] cave {} with {} of 405 air", best == null ? "none" : best[0] + " " + best[1] + " " + best[2], bestAir);
            return best;
        });
    }

    // ------------------------------------------------------------------ shots

    void shot(String name) {
        begin();
        try {
            switch (name) {
                case "wake_vista" -> wakeVista();
                case "glide" -> glide();
                case "outro" -> outro();
                case "biome_lavender" -> lavender();
                case "biome_sky" -> sky();
                case "tree_fall" -> treeFall();
                case "questbook" -> questbook();
                case "questbook_gui" -> questbookGui();
                case "village_walk" -> villageWalk();
                case "tavern" -> tavern();
                case "kitchen" -> kitchen();
                case "farm" -> farm();
                case "pets_meadow" -> petsMeadow();
                case "class_wizard" -> wizard();
                case "class_paladin" -> paladin();
                case "class_archer" -> archer();
                case "class_rogue" -> rogue();
                case "mutant" -> mutant();
                case "castle_reveal" -> castle();
                case "cave_diamonds" -> cave();
                case "tech_workshop" -> tech();
                case "quarry" -> quarry();
                case "nether_portal" -> portal();
                case "nether_jungle" -> netherJungle();
                case "ember_pup" -> emberPup();
                case "end_islands" -> endIslands();
                case "dragon" -> dragon();
                case "elytra" -> elytra();
                case "raft_sail" -> raftSail();
                case "sharks" -> sharks();
                case "lighthouse" -> lighthouse();
                case "dive_city" -> dive();
                case "leviathan" -> leviathan();
                case "dream_star" -> dreamStar();
                case "m_backpack" -> backpack();
                case "m_waystone" -> waystone();
                case "m_snail" -> snail();
                case "m_animals" -> animals();
                case "m_moobloom" -> moobloom();
                case "m_graveyard" -> graveyard();
                case "m_wand" -> wand();
                default -> PackTest.LOG.warn("[dctest] unknown v3 shot {}", name);
            }
        } finally {
            end();
        }
    }

    // ---- EARLY: the world

    private void mountain() {
        spot("summit", () -> findMountain(0, 0));
    }

    /** Sunrise on the mountain: the camera rises from the player's shoulder and pulls back over the valley. */
    private void wakeVista() {
        mountain();
        c("time set 300");
        hands("minecraft:air", "minecraft:air");
        double[] p = f.pose();
        ready();
        FilmCam cam = FilmCam.around(p[3]).pos(0.7, 1.9, -1.8).pos(1.6, 4.0, -5.0).pos(2.4, 7.5, -10.0)
                .look(0.3, 1.2, 10).look(0, -2, 30).look(0, -6, 48);
        film("wake_vista", 95, cam);
    }

    /** From the mountain: the hang glider opens in the air and carries the player down over the valley. */
    private void glide() {
        mountain();
        c("time set 11300");
        double[] p = f.pose();
        ready();
        mode("survival");
        effect("resistance", 4);
        hands("hangglider:hang_glider", "minecraft:air");
        c("execute as @p at @p run tp @p ^ ^5 ^3");
        ctx.waitTicks(1);
        key(o -> o.keyUse, true);
        ctx.waitTicks(2);
        key(o -> o.keyUse, false);
        key(o -> o.keyUp, true);
        FilmCam cam = FilmCam.around(p[3]).pos(0.0, 2.0, -5.0).pos(-1.8, 2.4, -5.4).pos(-3.4, 1.6, -4.2).look(0, 0.4, 4);
        try {
            film("glide", 150, cam);
        } finally {
            key(o -> o.keyUp, false);
        }
    }

    /** Sunset on the mountain with three pets: the camera starts in front and pulls far back over the valley. */
    private void outro() {
        mountain();
        c("time set 12300");
        hands("minecraft:air", "minecraft:air");
        double[] p = f.pose();
        // ^x is to the player's left: the pets stand beside and just behind the player, all facing the valley
        String[][] pets = {{"jungle_dragon", "1.7", "0.3"}, {"frost_penguin", "-1.4", "0.6"}, {"pebble_golem", "-0.9", "-0.8"}};
        for (String[] pt : pets) {
            c(fmt("execute as @p at @p rotated %.1f 0 positioned ^%s ^ ^%s positioned over motion_blocking_no_leaves run summon tamacraft:%s ~ ~ ~ {NoAI:1b,PersistenceRequired:1b,Rotation:[%.1ff,0f]}",
                    p[3], pt[1], pt[2], pt[0], p[3]));
        }
        ready();
        // the drone flies out over the valley, looking back at the player and the pets on the summit
        FilmCam cam = FilmCam.around(p[3]).pos(0.3, 1.6, 3.0).pos(1.2, 3.4, 7.5).pos(2.2, 8.0, 18.0).lookPlayer(1.0);
        film("outro", 210, cam);
    }

    /**
     * Moves the player to a rim: of 16 directions the one where the ground (leaves ignored) first falls more than
     * {@code drop} blocks below the player within 4-40 blocks, without a hill before it; the player stands two blocks
     * before the edge, facing out. Returns false (and stays) when no direction has such an edge.
     */
    private boolean edge(int drop, float pitch) {
        double[] at = sp.getServer().computeOnServer(server -> {
            ServerPlayer pl = player(server);
            ServerLevel level = (ServerLevel) pl.level();
            var hm = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            BlockPos o = pl.blockPosition();
            int y0 = level.getHeight(hm, o.getX(), o.getZ());
            double[] best = null;
            int bestR = 99;
            for (int k = 0; k < 16; k++) {
                double a = Math.toRadians(k * 22.5);
                for (int r = 1; r <= 40; r++) {
                    int x = o.getX() + (int) Math.round(-Math.sin(a) * r), z = o.getZ() + (int) Math.round(Math.cos(a) * r);
                    int h = level.getHeight(hm, x, z);
                    if (h > y0 + 5) break;                                     // a hill in the way
                    if (h < y0 - drop) {
                        if (r >= 4 && r < bestR) {
                            int sx = o.getX() + (int) Math.round(-Math.sin(a) * (r - 2)), sz = o.getZ() + (int) Math.round(Math.cos(a) * (r - 2));
                            bestR = r;
                            best = new double[]{sx + 0.5, level.getHeight(hm, sx, sz), sz + 0.5, k * 22.5};
                        }
                        break;
                    }
                }
            }
            return best;
        });
        if (at == null) {
            PackTest.LOG.warn("[dctest] no edge with a drop of {}", drop);
            return false;
        }
        tp(at[0], at[1], at[2], (float) at[3], pitch);
        PackTest.LOG.info("[dctest] edge at {} {} {} facing {}", at[0], at[1], at[2], at[3]);
        return true;
    }

    /**
     * Lavender Valley (Terralith): flat dry land in the biome, then the nearest clearing beside it; the camera rises
     * from the player's shoulder over the purple flowers towards the lavender trees. Scouts C-E filmed Bryce Canyon
     * instead: the plateau's spruces, then a river at the rim; no canyon was ever in the picture. B5: {@code vantage}
     * put the player on a trunk inside a lavender crown (its heightmap ignores leaves, not logs), so the take showed
     * only leaves.
     */
    private void lavender() {
        spot("lavender_field", () -> {
            spot("lavender", () -> {
                c("execute in minecraft:overworld run tp @p 0 200 0");
                ctx.waitTicks(20);
                boolean ok = false;
                for (String b : List.of("terralith:lavender_valley", "terralith:lavender_forest", "minecraft:cherry_grove")) {
                    if (f.spreadIn("minecraft:overworld", b) && f.findLand(List.of(b), 3)) {
                        ok = true;
                        break;
                    }
                }
                if (!ok) fail("lavender");
            });
            if (!clearing(4, 48)) fail("lavender clearing");
        });
        c("time set 3500");
        hands("minecraft:air", "minecraft:air");
        double[] p = f.pose();
        double[][] path = {{0.7, 1.8, -2.3}, {0.4, 3.0, -3.2}, {0.0, 4.3, -4.0}};
        clearAlong(p[3], 1, path);
        ready();
        FilmCam cam = FilmCam.around(p[3]).pos(path[0][0], path[0][1], path[0][2]).pos(path[1][0], path[1][1], path[1][2])
                .pos(path[2][0], path[2][1], path[2][2]).look(0, 1.2, 10).look(0, 0, 24);
        film("biome_lavender", 75, cam);
    }

    /**
     * Moves the player to the nearest clearing within {@code maxDist} blocks: (2r+1)^2 blocks of dry ground with no
     * leaves overhead, at most one block up or down (a trunk is not ground). The player faces the direction with an
     * open foreground (4-10 blocks) and the most tree crowns 12-30 blocks out (the trees are the picture, not a wall).
     * False (and the player stays) when there is none.
     */
    private boolean clearing(int r, int maxDist) {
        double[] at = sp.getServer().computeOnServer(server -> {
            ServerPlayer pl = player(server);
            ServerLevel level = (ServerLevel) pl.level();
            BlockPos o = pl.blockPosition();
            var hn = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            var hl = Heightmap.Types.MOTION_BLOCKING;
            double[] best = null;
            double bd = Double.MAX_VALUE;
            for (int dx = -maxDist; dx <= maxDist; dx += 2) {
                for (int dz = -maxDist; dz <= maxDist; dz += 2) {
                    double d = dx * dx + dz * dz;
                    if (d >= bd) continue;
                    int x = o.getX() + dx, z = o.getZ() + dz;
                    int h = level.getHeight(hn, x, z);
                    boolean ok = true;
                    for (int ax = -r; ax <= r && ok; ax++) {
                        for (int az = -r; az <= r && ok; az++) {
                            int h1 = level.getHeight(hn, x + ax, z + az);
                            if (level.getHeight(hl, x + ax, z + az) != h1 || Math.abs(h1 - h) > 1
                                    || !level.getFluidState(new BlockPos(x + ax, h1 - 1, z + az)).isEmpty()) ok = false;
                        }
                    }
                    if (ok) {
                        bd = d;
                        best = new double[]{x + 0.5, h, z + 0.5};
                    }
                }
            }
            if (best == null) return null;
            float yaw = 0;
            int bestScore = Integer.MIN_VALUE;
            for (int k = 0; k < 16; k++) {
                double a = Math.toRadians(k * 22.5);
                int rise = 0, crowns = 0;
                for (int rr = 4; rr <= 30; rr += 2) {
                    int x = (int) Math.floor(best[0] - Math.sin(a) * rr), z = (int) Math.floor(best[2] + Math.cos(a) * rr);
                    int h1 = level.getHeight(hn, x, z), h2 = level.getHeight(hl, x, z);
                    if (rr <= 10) rise = Math.max(rise, h2 - (int) best[1]);
                    else if (h2 - h1 >= 2) crowns++;
                }
                int score = (rise <= 2 ? 1000 : -100 * rise) + crowns;
                if (score > bestScore) {
                    bestScore = score;
                    yaw = k * 22.5f;
                }
            }
            return new double[]{best[0], best[1], best[2], yaw};
        });
        if (at == null) {
            PackTest.LOG.warn("[dctest] no clearing within {} blocks", maxDist);
            return false;
        }
        tp(at[0], at[1], at[2], (float) at[3], 6);
        PackTest.LOG.info("[dctest] clearing at {} {} {} facing {}", at[0], at[1], at[2], at[3]);
        return true;
    }

    private void sky() {
        spot("sky_rim", () -> {
            spot("sky", () -> {
                c("execute in minecraft:overworld run tp @p 0 200 0");
                ctx.waitTicks(20);
                boolean ok = false;
                for (String b : List.of("terralith:skylands_summer", "terralith:skylands_spring", "terralith:skylands_autumn", "terralith:skylands_winter")) {
                    if (f.spreadIn("minecraft:overworld", b)) {
                        ok = true;
                        break;
                    }
                }
                if (ok) {
                    f.vantage(25);
                    edge(25, 12);
                } else {
                    fail("skylands");
                }
            });
            // B7: right after the tp the chunks around were not loaded yet (heights read as the world's bottom), so the
            // rim search found nothing; settle first, then search the loaded heights
            ready();
            if (!skyRim()) fail("sky rim");
        });
        c("time set 2000");
        hands("minecraft:air", "minecraft:air");
        double[] p = f.pose();
        // scout E: a drone 9 blocks back sat inside the island's hill; B5: a crane close behind looked at the slope
        // behind the rim; B6: a drone in front showed only a terraced hillside. Now the place is searched for the view
        // (skyRim): flat ground behind and around the player, open air under the rim 3-6 blocks ahead, another island
        // further out; the crane rises from the shoulder and looks out and down past the rim
        double[][] path = {{-0.7, 1.9, -2.5}, {-0.4, 3.3, -3.0}, {-0.1, 4.6, -3.4}};
        clearAlong(p[3], 1, path);
        ready();
        FilmCam cam = FilmCam.around(p[3]).pos(path[0][0], path[0][1], path[0][2]).pos(path[1][0], path[1][1], path[1][2])
                .pos(path[2][0], path[2][1], path[2][2]).look(0, 1.2, 12).look(0, -4, 22);
        film("biome_sky", 75, cam);
    }

    /**
     * A rim on a sky island with something to look at: around the player (rings every 4 blocks up to 128 blocks, the
     * chunks are loaded first), a point on an island top (y 140 or more) with flat ground (+-1) for 1 block around, where
     * in one of 16 directions the ground lies more than 40 blocks lower 3-7 blocks ahead (open air under the rim),
     * nothing behind is more than 2 blocks higher (2-6 blocks back, where the camera goes), and preferably another island
     * top (25 lower to 30 higher) 16-90 blocks further on (else the nearest rim without one). The player stands there
     * facing that way; false (player stays) when there is none.
     */
    private boolean skyRim() {
        double[] at = sp.getServer().computeOnServer(server -> {
            ServerPlayer pl = player(server);
            ServerLevel level = (ServerLevel) pl.level();
            var hm = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            BlockPos o = pl.blockPosition();
            int rmax = 128;
            for (int cx = (o.getX() - rmax - 8) >> 4; cx <= (o.getX() + rmax + 8) >> 4; cx++) {
                for (int cz = (o.getZ() - rmax - 8) >> 4; cz <= (o.getZ() + rmax + 8) >> 4; cz++) level.getChunk(cx, cz);
            }
            double[] plain = null;
            for (int r = 0; r <= rmax; r += 4) {
                int n = Math.max(1, (int) (2 * Math.PI * r / 4));
                for (int i = 0; i < n; i++) {
                    double t = 2 * Math.PI * i / n;
                    int x = o.getX() + (int) Math.round(Math.cos(t) * r), z = o.getZ() + (int) Math.round(Math.sin(t) * r);
                    int h = level.getHeight(hm, x, z);
                    if (h < 140) continue;
                    boolean flat = true;
                    for (int dx = -1; dx <= 1 && flat; dx++) {
                        for (int dz = -1; dz <= 1 && flat; dz++) {
                            if (Math.abs(level.getHeight(hm, x + dx, z + dz) - h) > 1) flat = false;
                        }
                    }
                    if (!flat) continue;
                    for (int k = 0; k < 16; k++) {
                        double a = Math.toRadians(k * 22.5);
                        double fx = -Math.sin(a), fz = Math.cos(a);
                        boolean drop = false, back = true, view = false;
                        for (int st = 3; st <= 7 && !drop; st++) {
                            if (level.getHeight(hm, x + (int) Math.round(fx * st), z + (int) Math.round(fz * st)) < h - 40) drop = true;
                        }
                        if (!drop) continue;
                        for (int st = 2; st <= 6 && back; st++) {
                            if (level.getHeight(hm, x - (int) Math.round(fx * st), z - (int) Math.round(fz * st)) > h + 2) back = false;
                        }
                        if (!back) continue;
                        for (int st = 16; st <= 90 && !view; st += 3) {
                            int hh = level.getHeight(hm, x + (int) Math.round(fx * st), z + (int) Math.round(fz * st));
                            if (hh > h - 25 && hh < h + 30) view = true;
                        }
                        if (view) return new double[]{x + 0.5, h, z + 0.5, k * 22.5, 1};
                        if (plain == null) plain = new double[]{x + 0.5, h, z + 0.5, k * 22.5, 0};
                    }
                }
            }
            return plain;
        });
        if (at == null) {
            PackTest.LOG.warn("[dctest] no sky island rim with a view");
            return false;
        }
        tp(at[0], at[1], at[2], (float) at[3], 8);
        PackTest.LOG.info("[dctest] sky rim at {} {} {} facing {} ({})", at[0], at[1], at[2], at[3], at[4] > 0 ? "island ahead" : "no island ahead");
        return true;
    }

    // ---- EARLY: the first days

    /** A big oak in a forest: one log, and the whole tree comes down (FallingTree), leaves trickling. */
    private void treeFall() {
        spot("forest", () -> {
            c("execute in minecraft:overworld run tp @p -240 200 -240");
            if (!f.findLand(List.of("minecraft:forest", "minecraft:birch_forest", "terralith:temperate_highlands"), 2)) fail("forest");
            face(0, 0);
        });
        c("time set 2500");
        face(0, 6);
        c("fill ~-7 ~ ~-3 ~7 ~20 ~12 minecraft:air replace #minecraft:logs", "fill ~-7 ~ ~-3 ~7 ~20 ~12 minecraft:air replace #minecraft:leaves",
                "fill ~-2 ~-1 ~2 ~2 ~-1 ~4 minecraft:grass_block", "place feature minecraft:fancy_oak ~ ~ ~3");
        ctx.waitTicks(5);
        mode("survival");
        hands("minecraft:iron_axe", "minecraft:air");
        BlockPos trunk = sp.getServer().computeOnServer(server -> player(server).blockPosition().offset(0, 1, 3));
        ready();
        lookAt(trunk);
        FilmCam cam = FilmCam.around(0).pos(7.4, 1.9, -0.9).pos(6.4, 2.2, 0.2).look(0, 3.6, 1.6);
        // the voice says "the whole tree comes down" 3.6-4.3 s into the clip; ticks are 1/20 s of game time: the axe
        // swings from tick 62 (3.1 s), the log breaks about 12 ticks later and the whole tree with it (S2: from tick 90
        // the tree fell at 5.1 s, a second after the words, right before the cut)
        film("tree_fall", 165, cam, new At()
                .at(1, () -> lookAt(trunk))
                .at(58, () -> lookAt(trunk))
                .at(62, () -> key(o -> o.keyAttack, true))
                .at(88, () -> key(o -> o.keyAttack, false)).m);
    }

    /** The player reads the quest book (seen from the front). */
    private void questbook() {
        place("set_questbook", 0, 40, FLOWERS);
        face(0, 20);
        c("time set 11000", "fill ~-4 ~ ~-4 ~4 ~6 ~6 minecraft:air");
        hands("questsicons:quest_book", "minecraft:air");
        ready();
        FilmCam cam = FilmCam.around(0).pos(0.5, 1.6, 2.7).pos(0.25, 1.55, 2.1).lookPlayer(1.35);
        film("questbook", 75, cam);
    }

    /** The quest book itself (the cut floats it as a panel over the reading player). */
    private void questbookGui() {
        place("set_questbook", 0, 40, FLOWERS);
        face(0, 0);
        c("quests complete all @p");
        ctx.waitTicks(10);
        c("quests reset all @p");
        c("quests complete 69EBF5E4D7E44EE2 @p");
        ctx.waitTicks(10);
        ready();
        ctx.getInput().pressKey(InputConstants.KEY_J);
        ctx.waitTicks(20);
        film("questbook_gui", 60, null);
        ctx.setScreen(() -> null);
    }

    /**
     * A real village: the longest straight run of path blocks near its centre, the player walks it towards a camera
     * that moves backwards in front of them.
     */
    private void villageWalk() {
        spot("village", () -> {
            c("execute in minecraft:overworld run tp @p -400 200 400");
            ctx.waitTicks(20);
            Object vp = sp.getServer().computeOnServer(server -> server.overworld().findNearestMapStructure(
                    net.minecraft.tags.StructureTags.VILLAGE, player(server).blockPosition(), 100, false));
            if (!(vp instanceof BlockPos bp)) {
                fail("village");
                return;
            }
            c(fmt("execute in minecraft:overworld run tp @p %d 200 %d", bp.getX(), bp.getZ()));
            ctx.waitTicks(60);
            double[] run = sp.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                Set<BlockPos> path = new java.util.HashSet<>();
                Map<Long, Integer> topY = new HashMap<>();
                for (int dx = -56; dx <= 56; dx++) {
                    for (int dz = -56; dz <= 56; dz++) {
                        int x = bp.getX() + dx, z = bp.getZ() + dz;
                        level.getChunk(x >> 4, z >> 4);
                        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                        BlockPos b = new BlockPos(x, y, z);
                        if (level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.DIRT_PATH)) path.add(b);
                    }
                }
                int best = 0;
                double[] out = null;
                int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (BlockPos b : path) {
                    for (int[] d : dirs) {
                        int n = 0;
                        BlockPos q = b;
                        while (n < 24) {
                            BlockPos nx = q.offset(d[0], 0, d[1]);
                            BlockPos hit = path.contains(nx) ? nx : path.contains(nx.above()) ? nx.above() : path.contains(nx.below()) ? nx.below() : null;
                            if (hit == null) break;
                            q = hit;
                            n++;
                        }
                        if (n > best) {
                            best = n;
                            float yaw = (float) Math.toDegrees(Math.atan2(-d[0], d[1]));
                            out = new double[]{b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5, yaw, n};
                        }
                    }
                }
                return out;
            });
            if (run == null) {
                fail("village path");
                return;
            }
            PackTest.LOG.info("[dctest] village path of {} blocks at {} {} {}", run[4], run[0], run[1], run[2]);
            tp(run[0], run[1], run[2], (float) run[3], 0);
        });
        c("time set 2000");
        hands("minecraft:air", "minecraft:air");
        ctx.runOnClient(mc -> mc.options.autoJump().set(true));
        double[] p = f.pose();
        c("execute at @p run kill @e[type=!minecraft:player,type=!minecraft:villager,type=!minecraft:iron_golem,type=!minecraft:cat,distance=..10]");
        // nobody may stand where the camera flies (left of the player, up to 11 blocks ahead); scout C: a villager walked
        // in front of the lens during the settle, so the villagers around stand still from now on
        c("execute at @p as @e[type=minecraft:villager,distance=..32] run data merge entity @s {NoAI:1b}");
        c(fmt("execute at @p rotated %.1f 0 positioned ^1.4 ^ ^6 run kill @e[type=!minecraft:player,distance=..5]", p[3]));
        ready();
        FilmCam cam = FilmCam.around(p[3]).pos(-1.5, 1.4, 4.8).pos(-1.2, 1.5, 3.8).lookPlayer(1.2);
        key(o -> o.keyUp, true);
        try {
            film("village_walk", 80, cam);
        } finally {
            key(o -> o.keyUp, false);
        }
    }

    /** Taverns by preference: open biomes first (in a forest the trees hide them; scout B found an oak tavern deep in one). */
    private static final List<List<String>> TAVERN_GROUPS = List.of(List.of("nova_structures:tavern_snowy"),
            List.of("nova_structures:tavern_acacia", "nova_structures:tavern_desert"),
            List.of("nova_structures:tavern_cherry", "nova_structures:tavern_oak", "nova_structures:tavern_birch", "ati_structures:tavern"));
    private static final List<String> TAVERNS = TAVERN_GROUPS.stream().flatMap(List::stream).toList();

    /** A tavern at dusk: the player 7 blocks out in front of its door (lantern in hand), a drone coming down behind. */
    private void tavern() {
        int[] t = remember("tavern_box", () -> {
            int[] at = null;
            for (List<String> g : TAVERN_GROUPS) {
                at = locate("minecraft:overworld", g, 300, 300, 100);
                if (at != null) break;
            }
            if (at == null) return null;
            c(fmt("execute in minecraft:overworld run tp @p %d 200 %d", at[0], at[1]));
            ctx.waitTicks(60);
            return box("minecraft:overworld", TAVERNS, at[0], at[1]);
        });
        if (t == null) {
            PackTest.LOG.warn("[dctest] no tavern");
            return;
        }
        double cx = (t[0] + t[3]) / 2.0 + 0.5, cz = (t[2] + t[5]) / 2.0 + 0.5;
        double half = Math.max(t[3] - t[0], t[5] - t[2]) / 2.0;
        int[] door = remember("tavern_door", () -> {
            c(fmt("execute in minecraft:overworld run tp @p %.1f 200 %.1f", cx, cz));
            ctx.waitTicks(60);
            return sp.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                for (int x = t[0] >> 4; x <= t[3] >> 4; x++) {
                    for (int z = t[2] >> 4; z <= t[5] >> 4; z++) level.getChunk(x, z);
                }
                int[] best = null;
                int bestOpen = 0;
                // covered = a solid block above within 12 (leaves do not count: they are cleared before filming;
                // canSeeSky fails under any canopy, so in scout B no door of a forest tavern qualified)
                java.util.function.Predicate<BlockPos> covered = q -> {
                    for (int dy = 1; dy <= 12; dy++) {
                        var s = level.getBlockState(q.above(dy));
                        if (!s.isAir() && !s.is(net.minecraft.tags.BlockTags.LEAVES)) return true;
                    }
                    return false;
                };
                var m = new BlockPos.MutableBlockPos();
                for (int x = t[0]; x <= t[3]; x++) {
                    for (int z = t[2]; z <= t[5]; z++) {
                        for (int y = t[1]; y <= t[4]; y++) {
                            m.set(x, y, z);
                            var st = level.getBlockState(m);
                            if (!st.is(net.minecraft.tags.BlockTags.DOORS) || !st.hasProperty(net.minecraft.world.level.block.DoorBlock.HALF)
                                    || st.getValue(net.minecraft.world.level.block.DoorBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
                                continue;
                            }
                            for (Direction d : Direction.Plane.HORIZONTAL) {
                                // outside: open sky three blocks out, a roof two blocks in
                                if (covered.test(m.relative(d, 3).above()) || !covered.test(m.relative(d.getOpposite(), 2).above())) continue;
                                int open = 0;
                                for (int sd = 1; sd <= 9; sd++) {
                                    BlockPos q = m.relative(d, sd);
                                    if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()
                                            || !level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()) break;
                                    open++;
                                }
                                if (open > bestOpen) {
                                    bestOpen = open;
                                    best = new int[]{x, y, z, d.getStepX(), d.getStepZ(), open};
                                }
                            }
                        }
                    }
                }
                PackTest.LOG.info("[dctest] tavern door {} ({} blocks open)", best == null ? "none" : best[0] + " " + best[1] + " " + best[2], bestOpen);
                return best;
            });
        });
        spot("tavern", () -> {
            if (door == null) {
                c(fmt("execute in minecraft:overworld run tp @p %.1f 200 %.1f", cx, cz - half - 5));
                ctx.waitTicks(40);
                move(0, 0, 0, 0);
                double[] q = f.pose();
                face((float) Math.toDegrees(Math.atan2(-(cx - q[0]), cz - q[2])), 0);
                return;
            }
            int dist = door.length > 5 ? Math.max(4, Math.min(7, door[5])) : 7;
            c(fmt("execute in minecraft:overworld run tp @p %d.5 %d %d.5", door[0] + door[3] * dist, door[1] + 2, door[2] + door[4] * dist));
            ctx.waitTicks(30);
            move(0, 0, (float) Math.toDegrees(Math.atan2(door[3], -door[4])), 0);
        });
        double[] p = f.pose();
        // the drone's corridor: no leaves, no tree trunks (it ends a few blocks before the door, so the tavern itself
        // is never touched)
        int front = door == null ? 3 : Math.max(1, Math.min(3, (int) Math.floor(Math.hypot(door[0] + 0.5 - p[0], door[2] + 0.5 - p[2])) - 3));
        for (String tag : List.of("leaves", "logs")) {
            c(fmt("execute as @p at @p rotated %.1f 0 run fill ^-7 ^-2 ^-10 ^7 ^16 ^%d minecraft:air replace #minecraft:%s", p[3], front, tag));
        }
        c("time set 12500");
        hands("minecraft:lantern", "minecraft:air");
        ready();
        double yaw = Math.toRadians(p[3]);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double lx = door == null ? cx : door[0] + 0.5, lz = door == null ? cz : door[2] + 0.5;
        double ly = door == null ? t[1] + Math.max(4, (t[4] - t[1]) * 0.35) : door[1] + 2.5;
        FilmCam cam = FilmCam.world().pos(p[0] - fx * 7, p[1] + 13, p[2] - fz * 7).pos(p[0] - fx * 4.5, p[1] + 6, p[2] - fz * 4.5)
                .pos(p[0] - fx * 3.2, p[1] + 3.2, p[2] - fz * 3.2).look(lx, ly, lz);
        film("tavern", 70, cam);
    }

    /** A kitchen: lit stoves, a cooking pot and skillet, a feast on the island; the player cuts a cabbage. */
    private void kitchen() {
        place("set_kitchen", 40, 0, Film.FLAT);
        face(0, 30);
        c("time set 6000");
        c("fill ~-6 ~ ~-4 ~6 ~8 ~8 minecraft:air", "fill ~-5 ~-1 ~-3 ~5 ~-1 ~6 minecraft:spruce_planks",
                "fill ~-5 ~ ~5 ~5 ~3 ~5 minecraft:bricks", "fill ~-5 ~4 ~5 ~5 ~4 ~5 minecraft:spruce_slab",
                "setblock ~-4 ~ ~3 cookingforblockheads:counter", "setblock ~-3 ~ ~3 cookingforblockheads:sink",
                "setblock ~-2 ~ ~3 farmersdelight:stove[lit=true]", "setblock ~-2 ~1 ~3 farmersdelight:cooking_pot",
                "setblock ~-1 ~ ~3 farmersdelight:stove[lit=true]", "setblock ~-1 ~1 ~3 farmersdelight:skillet",
                "setblock ~ ~ ~3 cookingforblockheads:counter", "setblock ~ ~1 ~3 farmersdelight:cutting_board",
                "setblock ~1 ~ ~3 cookingforblockheads:cooking_table", "setblock ~2 ~ ~3 cookingforblockheads:counter",
                "setblock ~2 ~1 ~3 cookingforblockheads:toaster", "setblock ~3 ~ ~3 cookingforblockheads:counter",
                "setblock ~3 ~1 ~3 cookingforblockheads:milk_jar", "setblock ~4 ~ ~3 minecraft:campfire[lit=true]",
                "fill ~2 ~ ~1 ~4 ~ ~1 cookingforblockheads:counter", "setblock ~2 ~1 ~1 farmersdelight:roast_chicken_block",
                "setblock ~3 ~1 ~1 farmersdelight:honey_glazed_ham_block", "setblock ~4 ~1 ~1 farmersdelight:shepherds_pie_block",
                "setblock ~5 ~ ~1 farmersdelight:carrot_crate", "setblock ~5 ~ ~2 farmersdelight:tomato_crate",
                "setblock ~5 ~1 ~2 farmersdelight:cabbage_crate", "setblock ~5 ~ ~0 farmersdelight:onion_crate",
                "setblock ~-4 ~3 ~4 minecraft:lantern[hanging=true]", "setblock ~4 ~3 ~4 minecraft:lantern[hanging=true]",
                "fill ~-4 ~4 ~4 ~4 ~4 ~4 minecraft:spruce_slab[type=top]");
        ctx.waitTicks(5);
        mode("survival");
        c("item replace entity @p hotbar.0 with farmersdelight:cabbage", "item replace entity @p hotbar.1 with farmersdelight:iron_knife",
                "item replace entity @p weapon.offhand with minecraft:air");
        BlockPos board = sp.getServer().computeOnServer(server -> player(server).blockPosition().offset(0, 1, 3));
        face(0, 35);
        ready();
        // over the left shoulder: the hands at the cutting board, the stoves with pot and skillet, the feast in front
        FilmCam cam = FilmCam.around(0).pos(-1.6, 2.5, -2.6).pos(-1.3, 2.3, -2.0).look(0.2, 1.1, 2.9);
        film("kitchen", 70, cam, new At()
                .at(1, () -> {
                    slotKey(0, true);
                    lookAt(board);
                })
                .at(2, () -> slotKey(0, false))
                .at(6, () -> key(o -> o.keyUse, true)).at(8, () -> key(o -> o.keyUse, false))
                .at(18, () -> slotKey(1, true)).at(19, () -> slotKey(1, false))
                .at(22, () -> key(o -> o.keyUse, true)).at(24, () -> key(o -> o.keyUse, false)).m);
    }

    /** A field of ripe crops: right-click harvesting (crops drop and replant). */
    private void farm() {
        place("set_farm", 0, 0, Film.FLAT);
        face(0, 40);
        c("time set 3000");
        c("fill ~-5 ~ ~-2 ~5 ~6 ~9 minecraft:air", "fill ~-5 ~-1 ~1 ~5 ~-1 ~8 minecraft:farmland[moisture=7]",
                "fill ~-5 ~-1 ~5 ~5 ~-1 ~5 minecraft:water",
                "fill ~-5 ~ ~1 ~5 ~ ~2 minecraft:wheat[age=7]", "fill ~-5 ~ ~3 ~5 ~ ~3 minecraft:carrots[age=7]",
                "fill ~-5 ~ ~4 ~5 ~ ~4 farmersdelight:cabbages[age=7]", "fill ~-5 ~ ~6 ~5 ~ ~6 minecraft:potatoes[age=7]",
                "fill ~-5 ~ ~7 ~5 ~ ~7 farmersdelight:onions[age=7]", "fill ~-5 ~ ~8 ~5 ~ ~8 minecraft:beetroots[age=3]",
                "fill ~-6 ~-1 ~0 ~6 ~-1 ~0 minecraft:dirt_path", "setblock ~-6 ~ ~4 minecraft:composter", "setblock ~6 ~ ~2 minecraft:lantern");
        mode("survival");
        hands("minecraft:iron_hoe", "minecraft:air");
        BlockPos base = sp.getServer().computeOnServer(server -> player(server).blockPosition());
        ready();
        FilmCam cam = FilmCam.around(0).pos(-2.6, 2.0, 3.8).pos(-2.0, 1.9, 3.3).look(0, 0.8, 1.4);
        At a = new At();
        int[][] crops = {{0, 1}, {1, 1}, {-1, 2}, {0, 3}};
        for (int k = 0; k < crops.length; k++) {
            BlockPos b = base.offset(crops[k][0], 0, crops[k][1]);
            int t0 = 4 + k * 12;
            a.at(t0, () -> lookAt(b)).at(t0 + 2, () -> key(o -> o.keyUse, true)).at(t0 + 4, () -> key(o -> o.keyUse, false));
        }
        film("farm", 70, cam, a.m);
    }

    /** Five of the rare pets around the player on a flower meadow, low orbit. */
    private void petsMeadow() {
        place("set_pets", -40, 0, FLOWERS);
        face(0, 10);
        c("time set 11500", "fill ~-6 ~ ~-4 ~6 ~10 ~8 minecraft:air replace #minecraft:logs", "fill ~-6 ~ ~-4 ~6 ~10 ~8 minecraft:air replace #minecraft:leaves");
        c("fill ~-7 ~ ~0 ~7 ~3 ~9 minecraft:air replace #minecraft:replaceable", "fill ~-7 ~ ~0 ~7 ~3 ~9 minecraft:air replace #minecraft:flowers");
        hands("minecraft:air", "minecraft:air");
        String[][] pets = {{"jungle_dragon", "-2.2", "2.6", "25"}, {"frost_penguin", "-0.8", "1.7", "350"}, {"void_kitten", "0.7", "1.5", "10"},
                {"pebble_golem", "1.9", "2.7", "335"}, {"hex_toad", "2.8", "1.5", "300"}};
        for (String[] pt : pets) {
            c(fmt("execute as @p at @p rotated 0 0 positioned ^%s ^ ^%s positioned over motion_blocking_no_leaves run summon tamacraft:%s ~ ~ ~ {NoAI:1b,PersistenceRequired:1b,Rotation:[%sf,0f]}",
                    pt[1], pt[2], pt[0], pt[3]));
        }
        ready();
        FilmCam cam = FilmCam.around(0).pos(-3.4, 1.3, 4.6).pos(-1.2, 1.4, 5.6).pos(1.4, 1.6, 5.6).pos(3.4, 2.0, 4.4).look(0, 0.9, 1.6);
        film("pets_meadow", 200, cam);
    }

    // ---- MID

    /** The arena for the classes: open meadow, targets 9 blocks ahead. */
    private BlockPos arena(int dx) {
        place("set_arena" + dx, dx, -80, Film.FLAT);
        face(0, 0);
        c("time set 11300", "fill ~-10 ~ ~-6 ~10 ~10 ~14 minecraft:air", "fill ~-10 ~-1 ~-6 ~10 ~-1 ~14 minecraft:grass_block replace #minecraft:dirt");
        return sp.getServer().computeOnServer(server -> player(server).blockPosition());
    }

    private void targets(int dist) {
        // husks: undead that do not catch fire in the sun (only the spells should set them alight)
        c(fmt("summon minecraft:husk ~ ~ ~%d {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f]}", dist),
                fmt("summon minecraft:husk ~2 ~ ~%d {NoAI:1b,PersistenceRequired:1b,Rotation:[200f,0f]}", dist + 1),
                fmt("summon minecraft:husk ~-2 ~ ~%d {NoAI:1b,PersistenceRequired:1b,Rotation:[160f,0f]}", dist + 1));
    }

    /** Fire wizard: robes and fire staff, a real fire blast (Spell Engine: held right mouse button). */
    private void wizard() {
        arena(0);
        armor("wizards:fire_robe_head", "wizards:fire_robe_chest", "wizards:fire_robe_legs", "wizards:fire_robe_feet");
        hands("wizards:staff_fire", "minecraft:air");
        c("give @p runes:fire_stone 64");
        targets(6);
        face(0, 4);
        ready();
        // behind the player's right shoulder: the wizard in the lower left, the fire blast flying to the targets
        FilmCam cam = FilmCam.around(0).pos(1.8, 2.3, -3.6).pos(1.5, 2.0, -2.6).look(-0.4, 1.0, 4.0);
        film("class_wizard", 80, cam, new At().at(3, () -> key(o -> o.keyUse, true)).at(36, () -> key(o -> o.keyUse, false)).m);
    }

    /** Paladin: crusader armor and holy staff, holy shock on an undead. */
    private void paladin() {
        arena(24);
        armor("paladins:crusader_armor_head", "paladins:crusader_armor_chest", "paladins:crusader_armor_legs", "paladins:crusader_armor_feet");
        hands("paladins:holy_staff", "minecraft:air");
        c("give @p runes:healing_stone 64");
        c("summon minecraft:husk ~ ~ ~6 {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f]}");
        face(0, 6);
        ready();
        FilmCam cam = FilmCam.around(0).pos(-1.6, 2.0, -3.6).pos(-1.2, 1.7, -2.7).look(0.4, 1.2, 3.2);
        film("class_paladin", 70, cam, new At().at(2, () -> key(o -> o.keyUse, true)).at(35, () -> key(o -> o.keyUse, false)).m);
    }

    /** Archer: ranger armor and a longbow, drawn and loosed. */
    private void archer() {
        arena(48);
        armor("archers:archer_armor_head", "archers:archer_armor_chest", "archers:archer_armor_legs", "archers:archer_armor_feet");
        hands("archers:composite_longbow", "minecraft:air");
        c("give @p minecraft:arrow 64");
        targets(8);
        face(0, -1);
        ready();
        FilmCam cam = FilmCam.around(0).pos(1.8, 2.2, -3.2).pos(1.5, 2.0, -2.4).look(-0.5, 1.1, 4.0);
        film("class_archer", 60, cam, new At().at(2, () -> key(o -> o.keyUse, true)).at(26, () -> key(o -> o.keyUse, false)).m);
    }

    /** Rogue: assassin armor and two daggers, a combo (Better Combat). */
    private void rogue() {
        arena(72);
        armor("rogues:assassin_armor_head", "rogues:assassin_armor_chest", "rogues:assassin_armor_legs", "rogues:assassin_armor_feet");
        hands("rogues:iron_dagger", "rogues:iron_dagger");
        c("summon minecraft:husk ~ ~ ~2.2 {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f],Health:60f,attributes:[{id:\"minecraft:max_health\",base:60}]}");
        face(0, 12);
        ready();
        FilmCam cam = FilmCam.around(0).pos(-3.4, 1.4, 3.2).pos(-3.0, 1.5, 2.6).look(0, 1.1, 1.1);
        At a = new At();
        for (int k = 0; k < 4; k++) {
            int t0 = 3 + k * 9;
            a.at(t0, () -> key(o -> o.keyAttack, true)).at(t0 + 2, () -> key(o -> o.keyAttack, false));
        }
        film("class_rogue", 70, cam, a.m);
    }

    /** A mutant zombie (with its AI) against the fire wizard: it roars and slams, fire blasts hit it. */
    private void mutant() {
        arena(110);
        mode("survival");
        effect("resistance", 4);
        effect("regeneration", 2);
        armor("wizards:fire_robe_head", "wizards:fire_robe_chest", "wizards:fire_robe_legs", "wizards:fire_robe_feet");
        hands("wizards:staff_fire", "minecraft:air");
        c("give @p runes:fire_stone 64");
        face(0, 0);
        ready();
        c("summon mutantmonsters:mutant_zombie ~ ~ ~10 {PersistenceRequired:1b,Rotation:[180f,0f]}");
        // low behind the wizard: the mutant looms over the player as it charges
        FilmCam cam = FilmCam.around(0).pos(1.7, 0.8, -2.6).pos(1.3, 0.7, -1.9).look(-0.4, 2.4, 5);
        // ticks (1/20 s): 135 frames are 90 ticks, so the second spell must end before tick 90 (it stayed held)
        film("mutant", 135, cam, new At().at(3, () -> key(o -> o.keyUse, true)).at(34, () -> key(o -> o.keyUse, false))
                .at(58, () -> key(o -> o.keyUse, true)).at(86, () -> key(o -> o.keyUse, false)).m);
    }

    /**
     * A castle across a clearing: the player stands 30 blocks out from its walls on the side (N, E, S, W) where the
     * terrain hides least of it, the trees between are cleared, the camera pulls back over the player's shoulder.
     */
    private void castle() {
        List<String> ids = List.of("ati_structures:catalonian_castle");
        int[] b = remember("castle_box", () -> {
            int[] at = locate("minecraft:overworld", ids, 400, -400, 120);
            if (at == null) return null;
            c(fmt("execute in minecraft:overworld run tp @p %d 200 %d", at[0], at[1]));
            ctx.waitTicks(60);
            return box("minecraft:overworld", ids, at[0], at[1]);
        });
        if (b == null) {
            PackTest.LOG.warn("[dctest] no castle found");
            return;
        }
        double cx = (b[0] + b[3]) / 2.0 + 0.5, cz = (b[2] + b[5]) / 2.0 + 0.5;
        double half = Math.max(b[3] - b[0], b[5] - b[2]) / 2.0, dist = half + 30;
        // ground at the castle and the height to look at
        int g = sp.getServer().computeOnServer(server -> server.overworld().getChunkSource().getGenerator().getBaseHeight((int) cx, (int) cz,
                Heightmap.Types.WORLD_SURFACE_WG, server.overworld(), server.overworld().getChunkSource().randomState()));
        double ty = g + Math.max(6, (b[4] - g) * 0.45);
        spot("castle_view", () -> {
            int side = sp.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                var gen = level.getChunkSource().getGenerator();
                var rs = level.getChunkSource().randomState();
                int bestK = 0;
                double bestScore = Double.MAX_VALUE;
                for (int k = 0; k < 4; k++) {
                    double a = Math.toRadians(k * 90), fx = -Math.sin(a), fz = Math.cos(a);
                    int px = (int) Math.floor(cx - fx * dist), pz = (int) Math.floor(cz - fz * dist);
                    int hp = gen.getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, level, rs);
                    double score = hp != gen.getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, level, rs) ? 1000 : 0;
                    double eye = hp + 1.6;
                    for (double sd = 3; sd < dist - half - 2; sd += 3) {
                        int x = (int) Math.floor(cx - fx * (dist - sd)), z = (int) Math.floor(cz - fz * (dist - sd));
                        double line = eye + (ty - eye) * sd / dist;
                        score += Math.max(0, gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, rs) + 1 - line);
                    }
                    score -= 0.05 * hp;
                    PackTest.LOG.info("[dctest] castle side {}: ground {} score {}", k, hp, String.format(Locale.ROOT, "%.1f", score));
                    if (score < bestScore) {
                        bestScore = score;
                        bestK = k;
                    }
                }
                return bestK;
            });
            double a = Math.toRadians(side * 90);
            c(fmt("execute in minecraft:overworld run tp @p %.1f 200 %.1f", cx + Math.sin(a) * dist, cz - Math.cos(a) * dist));
            ctx.waitTicks(40);
            move(0, 0, side * 90, -2);
        });
        double[] p = f.pose();
        // a clearing from the player to the castle (leaves and trunks), 21 wide, 30 high
        int len = (int) Math.max(8, dist - half - 3);
        for (String tag : List.of("#minecraft:leaves", "#minecraft:logs")) {
            c(fmt("execute as @p at @p rotated %.1f 0 run fill ^-10 ^-3 ^-7 ^10 ^26 ^%d minecraft:air replace %s", p[3], len, tag));
        }
        c("time set 11800");
        hands("minecraft:air", "minecraft:air");
        ready();
        double up = Math.max(-10, Math.min(8, (ty - p[1]) * 0.7));        // the player must stay in the frame
        FilmCam cam = FilmCam.around(p[3]).pos(1.1, 2.2, -3.0).pos(0.4, 3.0, -4.4).look(0, up, dist);
        film("castle_reveal", 95, cam);
    }

    /** A cave room: the torch in the off hand lights it, a pickaxe takes a diamond. */
    private void cave() {
        spot("cave", () -> {
            c("execute in minecraft:overworld run tp @p 900 200 900");
            f.findLand(Film.FLAT, 3);
            int[] cv = findCave();
            if (cv == null) {
                fail("cave");
                return;
            }
            tp(cv[0] + 0.5, cv[1], cv[2] + 0.5, 0, 0);
            // face the nearest wall
            float yaw = sp.getServer().computeOnServer(server -> {
                ServerPlayer p = player(server);
                ServerLevel level = (ServerLevel) p.level();
                float best = 0;
                int bd = 99;
                for (int k = 0; k < 16; k++) {
                    double a = Math.toRadians(k * 22.5);
                    for (int s = 2; s <= 6; s++) {
                        BlockPos q = p.blockPosition().offset((int) Math.round(-Math.sin(a) * s), 1, (int) Math.round(Math.cos(a) * s));
                        if (level.getBlockState(q).isSolid()) {
                            if (s < bd && s >= 2) {
                                bd = s;
                                best = k * 22.5f;
                            }
                            break;
                        }
                    }
                }
                return best;
            });
            face(yaw, 10);
        });
        // diamonds in the wall ahead, torches around
        double[] p = f.pose();
        int[] ore = sp.getServer().computeOnServer(server -> {
            ServerPlayer pl = player(server);
            ServerLevel level = (ServerLevel) pl.level();
            double a = Math.toRadians(p[3]);
            for (int s = 1; s <= 6; s++) {
                BlockPos q = pl.blockPosition().offset((int) Math.round(-Math.sin(a) * s), 1, (int) Math.round(Math.cos(a) * s));
                if (level.getBlockState(q).isSolid()) return new int[]{q.getX(), q.getY(), q.getZ()};
            }
            return null;
        });
        if (ore != null) {
            c(fmt("execute in minecraft:overworld run setblock %d %d %d minecraft:deepslate_diamond_ore", ore[0], ore[1], ore[2]),
                    fmt("execute in minecraft:overworld run setblock %d %d %d minecraft:deepslate_diamond_ore", ore[0], ore[1] + 1, ore[2]),
                    fmt("execute in minecraft:overworld run fill %d %d %d %d %d %d minecraft:deepslate_diamond_ore replace #minecraft:base_stone_overworld",
                            ore[0] - 1, ore[1], ore[2] - 1, ore[0] + 1, ore[1] - 1, ore[2] + 1));
        }
        c("setblock ^2 ^ ^-1 minecraft:torch", "setblock ^-2 ^ ^1 minecraft:torch", "setblock ^1 ^ ^-3 minecraft:torch");
        mode("survival");
        hands("minecraft:diamond_pickaxe", "minecraft:torch");
        ready();
        BlockPos ob = ore == null ? null : new BlockPos(ore[0], ore[1], ore[2]);
        double d = ore == null ? 3 : Math.hypot(ore[0] + 0.5 - p[0], ore[2] + 0.5 - p[2]);
        FilmCam cam = FilmCam.around(p[3]).pos(1.1, 2.1, -2.0).pos(0.9, 2.0, -1.7).look(0, 1.3, d);   // scout B: the head hid the ore
        At a = new At();
        if (ob != null) {
            // ticks, not frames: 95 frames are 63 ticks. The pickaxe needs about 17 ticks for deepslate diamond ore, so
            // it swings from tick 31 and the ore breaks at about 2.4 s, on "you find diamonds" (2.3 s into the clip);
            // before, the swing started at tick 48 and the ore broke after the last frame
            a.at(1, () -> lookAt(ob)).at(31, () -> key(o -> o.keyAttack, true)).at(52, () -> key(o -> o.keyAttack, false));
        }
        film("cave_diamonds", 95, cam, a.m);
    }

    /**
     * A workshop of Tech Reborn machines that really run (their fronts light up only while they work): a creative solar
     * panel on top of each powered machine, raw iron in the grinders and furnaces, coal in the generator and the iron
     * furnace. The machines stand on the player's left (world +X), the player walks along them, the camera on the right.
     */
    private void tech() {
        place("set_tech", 80, 0, Film.FLAT);
        face(0, 0);
        c("time set 6000");
        c("fill ~-6 ~ ~-9 ~6 ~8 ~13 minecraft:air", "fill ~-6 ~-1 ~-9 ~6 ~-1 ~13 minecraft:polished_andesite",
                "fill ~4 ~ ~-8 ~4 ~4 ~12 minecraft:polished_deepslate_bricks", "fill ~-6 ~-1 ~-1 ~3 ~-1 ~-1 minecraft:smooth_stone");
        // machine, input slot, input item, powered (solar panel on top)
        String[][] m = {{"solid_fuel_generator", "0", "minecraft:coal", ""}, {"iron_furnace", "0", "minecraft:raw_iron", ""},
                {"electric_furnace", "0", "minecraft:raw_iron", "p"}, {"grinder", "0", "minecraft:raw_iron", "p"},
                {"grinder", "0", "minecraft:raw_gold", "p"}, {"wire_mill", "0", "minecraft:copper_ingot", "p"},
                {"extractor", "", "", "p"}, {"compressor", "", "", "p"}, {"alloy_smelter", "", "", "p"},
                {"electric_furnace", "0", "minecraft:raw_copper", "p"}, {"grinder", "0", "minecraft:raw_iron", "p"},
                {"low_voltage_su", "", "", ""}};
        for (int k = 0; k < m.length; k++) {
            int z = k * 2 - 6;
            c(fmt("setblock ~2 ~ ~%d techreborn:%s[facing=west]", z, m[k][0]));
            if (!m[k][1].isEmpty()) c(fmt("item replace block ~2 ~ ~%d container.%s with %s 64", z, m[k][1], m[k][2]));
            if (m[k][0].equals("iron_furnace")) c(fmt("item replace block ~2 ~ ~%d container.2 with minecraft:coal 64", z));
            if (!m[k][3].isEmpty()) c(fmt("setblock ~2 ~1 ~%d techreborn:creative_solar_panel", z));
            c(fmt("setblock ~2 ~ ~%d techreborn:insulated_copper_cable", z + 1));
            c(fmt("setblock ~3 ~1 ~%d minecraft:lantern", z));
        }
        c("execute as @p at @p run tp @p ~ ~ ~-1 0 4");
        hands("techreborn:basic_drill", "minecraft:air");
        // let the machines start (and light up) before settling
        ctx.waitTicks(40);
        ready();
        // the camera leads the walking player (front right), the lit machine row runs past behind them
        FilmCam cam = FilmCam.around(0).pos(2.2, 1.7, 3.8).pos(1.6, 1.9, 3.2).look(-0.5, 1.1, 0.0);
        key(o -> o.keyUp, true);
        try {
            film("tech_workshop", 90, cam);
        } finally {
            key(o -> o.keyUp, false);
        }
    }

    /** QuarryPlus with a creative generator: the frame stands, the drill head digs the pit. */
    private void quarry() {
        place("set_quarry", 0, 110, Film.FLAT);
        face(0, 0);
        c("time set 6000", "fill ~-14 ~ ~-4 ~14 ~12 ~26 minecraft:air", "fill ~-14 ~-1 ~-4 ~14 ~-1 ~26 minecraft:grass_block replace #minecraft:dirt");
        // QuarryPlus sets the 11x11 dig area (behind its front, so in front of the player) only when someone places it,
        // not on /setblock: place it and call setPlacedBy as the player
        sp.getServer().runOnServer(server -> {
            ServerPlayer pl = player(server);
            ServerLevel level = (ServerLevel) pl.level();
            BlockPos q = pl.blockPosition().offset(0, 0, 3);
            var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse("quarryplus:quarry"));
            var st = block.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.NORTH);
            level.setBlockAndUpdate(q, st);
            // Efficiency V (as a player would enchant it), so the pit gets deep in the warm-up
            try {
                var be = level.getBlockEntity(q);
                var eff = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY);
                var m = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
                m.set(eff, 5);
                be.getClass().getMethod("setEnchantments", net.minecraft.world.item.enchantment.ItemEnchantments.class).invoke(be, m.toImmutable());
            } catch (ReflectiveOperationException | RuntimeException e) {
                PackTest.LOG.warn("[dctest] quarry enchantment: {}", e.toString());
            }
            block.setPlacedBy(level, q, st, pl, new net.minecraft.world.item.ItemStack(block.asItem()));
        });
        c("setblock ~1 ~ ~3 quarryplus:creative_generator", "setblock ~-1 ~ ~3 minecraft:chest");
        // let it build the frame and dig for a while (the server runs ahead; no frames are drawn)
        FilmState.skipFrames = true;
        try {
            ctx.waitTicks(1800);
        } finally {
            FilmState.skipFrames = false;
        }
        hands("minecraft:air", "minecraft:air");
        face(0, 20);
        ready();
        // high behind the player, who watches the drill head dig the pit
        FilmCam cam = FilmCam.around(0).pos(-2.5, 6.5, -5.5).pos(-1.5, 5.5, -4.0).look(0, -1, 9);
        film("quarry", 90, cam);
    }

    // ---- LATE

    /** At night: an obsidian frame, lit, and the player walks into the swirl (survival: no teleport in 1.7 s). */
    private void portal() {
        place("set_portal", -80, -40, Film.FLAT);
        face(0, 0);
        c("time set 14000", "fill ~-4 ~ ~-4 ~4 ~7 ~6 minecraft:air", "fill ~-1 ~-1 ~3 ~2 ~3 ~3 minecraft:obsidian",
                "fill ~ ~ ~3 ~1 ~2 ~3 minecraft:nether_portal[axis=x]");
        c("execute as @p at @p run tp @p ~0.5 ~ ~-2 0 0");
        mode("survival");
        hands("minecraft:flint_and_steel", "minecraft:air");
        ready();
        FilmCam cam = FilmCam.around(0).pos(0.7, 1.8, -3.4).pos(0.5, 1.7, -2.2).look(0, 1.6, 4);
        key(o -> o.keyUp, true);
        try {
            film("nether_portal", 50, cam);
        } finally {
            key(o -> o.keyUp, false);
            c("execute as @p at @p run tp @p ~ ~ ~-5", "execute at @p run fill ~-3 ~ ~ ~3 ~5 ~8 minecraft:air replace minecraft:nether_portal");
        }
    }

    private void netherSpot() {
        spot("nether_jungle", () -> {
            c("execute in minecraft:the_nether run tp @p 0 80 0");
            ctx.waitTicks(40);
            if (!f.spreadIn("minecraft:the_nether", "betternether:nether_jungle")) fail("nether jungle");
            f.openYaw(6);
        });
    }

    private void netherJungle() {
        netherSpot();
        hands("minecraft:air", "minecraft:air");
        double[] p = f.pose();
        // scout B: rising to 6 blocks the drone flew into a glowing canopy; now it stays under it, in a cleared corridor
        clearAlong(p[3], 1, new double[]{0, 1.0, 0}, new double[]{0.8, 1.8, -2.2}, new double[]{1.5, 2.8, -5.0}, new double[]{2.0, 3.8, -8.0});
        ready();
        FilmCam cam = FilmCam.around(p[3]).pos(0.8, 1.8, -2.2).pos(1.5, 2.8, -5.0).pos(2.0, 3.8, -8.0).look(0, 1.5, 8).look(0, 0.5, 16);
        film("nether_jungle", 80, cam);
    }

    private void emberPup() {
        netherSpot();
        hands("minecraft:air", "minecraft:air");
        double[] p = f.pose();
        c(fmt("execute as @p at @p rotated %.1f 0 positioned ^0.7 ^ ^1.6 run summon tamacraft:ember_pup ~ ~ ~ {NoAI:1b,PersistenceRequired:1b,Rotation:[%.1ff,0f]}",
                p[3], p[3] + 25));
        face((float) p[3], 30);
        // scout B: tall nether plants (and a block right at the lens) hid the pup; clear the line camera - pup - player
        clearAlong(p[3], 1, new double[]{2.2, 0.7, 3.8}, new double[]{1.2, 0.8, 3.0}, new double[]{-0.4, 0.5, 1.8}, new double[]{0, 1.0, 0.4});
        ready();
        FilmCam cam = FilmCam.around(p[3]).pos(1.9, 0.7, 3.4).pos(1.2, 0.8, 3.0).look(-0.3, 0.6, 1.3);
        film("ember_pup", 75, cam);
    }

    private void endSpot() {
        spot("end_islands", () -> {
            c("execute in minecraft:the_end run tp @p 1200 120 1200");
            ctx.waitTicks(40);
            if (!f.spreadIn("minecraft:the_end", "betterend:glowing_grasslands")) fail("glowing grasslands");
            f.vantage(10);
        });
    }

    private void endIslands() {
        endSpot();
        hands("minecraft:air", "minecraft:air");
        double[] p = f.pose();
        ready();
        FilmCam cam = FilmCam.around(p[3]).pos(0.9, 1.9, -2.0).pos(1.8, 4.5, -6.0).pos(2.4, 8.0, -11.0).look(0, 1.0, 10).look(0, -3, 26);
        film("end_islands", 90, cam);
    }

    /** The main island: a dragon hovers between the obsidian pillars, the player draws his bow at it. */
    private void dragon() {
        c("execute in minecraft:the_end run tp @p 0 90 70");
        ctx.waitTicks(40);
        move(0, 0, 180, -10);
        hands("minecraft:bow", "minecraft:air");
        ready();
        double[] p = f.pose();
        // scouts B-D: the fight's dragon circled the pillars 70-110 blocks away and was a speck behind a pillar.
        // Now a hovering dragon (phase 10, wings beating) waits 34 blocks ahead and 20 up, facing the player (the
        // dragon's yaw points its tail, so the player's yaw turns its head to him); the fight's dragon is frozen far
        // away so that only one dragon is in the picture.
        c("execute in minecraft:the_end run tp @e[type=minecraft:ender_dragon,tag=!film] 0 170 -420",
                "execute in minecraft:the_end run data merge entity @e[type=minecraft:ender_dragon,tag=!film,limit=1] {NoAI:1b}");
        double yaw = Math.toRadians(p[3]);
        // scout E: 34 ahead and 20 up it filled a fifth of the width; now 24 ahead and 15 up
        double dx = p[0] - Math.sin(yaw) * 24, dz = p[2] + Math.cos(yaw) * 24;
        c(fmt("execute in minecraft:the_end run summon minecraft:ender_dragon %.1f %.1f %.1f {DragonPhase:10,Rotation:[%.1ff,0f],Tags:[\"film\"]}",
                dx, p[1] + 15, dz, p[3]));
        FilmState.skipFrames = true;
        ctx.waitTicks(20);
        FilmState.skipFrames = false;
        Runnable where = () -> {
            String srv = sp.getServer().computeOnServer(server -> {
                StringBuilder b = new StringBuilder();
                for (var e : level(server, "minecraft:the_end").getDragons())
                    b.append(fmt("[%.0f %.0f %.0f yaw %.0f %s] ", e.getX(), e.getY(), e.getZ(), e.getYRot(),
                            e.getPhaseManager().getCurrentPhase().getPhase()));
                return b.isEmpty() ? "none" : b.toString();
            });
            PackTest.LOG.info("[dctest] dragons {}| player {} {} {}", srv, (int) p[0], (int) p[1], (int) p[2]);
        };
        // scout E: from 1.1 to the right and 2.6 back the player slid out at the left edge (the horizontal half-angle is
        // only 25 degrees); now 0.6 to the right and 3 back, the player stays in the lower left
        FilmCam cam = FilmCam.around(p[3]).pos(0.5, 1.5, -3.4).pos(0.6, 1.6, -3.0).look(0, 14, 24);
        key(o -> o.keyUse, true);
        try {
            film("dragon", 80, cam, new At().at(1, where).at(52, where).m);
        } finally {
            key(o -> o.keyUse, false);
        }
    }

    /** Elytra flight over the End islands, a rocket boost, chase camera. */
    private void elytra() {
        endSpot();
        double[] p = f.pose();
        ready();
        mode("survival");
        effect("resistance", 4);
        c("item replace entity @p armor.chest with minecraft:elytra");
        hands("minecraft:firework_rocket[minecraft:fireworks={flight_duration:2}]", "minecraft:air");
        c("give @p minecraft:firework_rocket 16");
        c(fmt("execute as @p at @p run tp @p ~ ~26 ~ %.1f 2", p[3]));   // scout B: from +14 it flew into an island
        ctx.waitTicks(4);
        key(o -> o.keyJump, true);
        ctx.waitTicks(2);
        key(o -> o.keyJump, false);
        ctx.waitTicks(1);
        key(o -> o.keyJump, true);
        ctx.waitTicks(2);
        key(o -> o.keyJump, false);
        FilmCam cam = FilmCam.around(p[3]).pos(-1.2, 1.0, -5.0).pos(-2.4, 0.5, -4.2).pos(-1.0, 1.4, -4.6).look(0, 0.3, 5);
        film("elytra", 150, cam, new At().at(4, () -> key(o -> o.keyUse, true)).at(6, () -> key(o -> o.keyUse, false)).m);
    }

    // ---- LATE: the Endless Sea (Beach Craft)

    private int[] seaSpot() {
        return remember("sea", () -> sea(400, 400));
    }

    /** The expedition raft with sail and lantern at sunset, sailing west, the camera alongside on the water. */
    private void raftSail() {
        int[] s = seaSpot();
        r(fmt("tp @p %d.5 101 %d.5 90 0", s[0], s[1]));
        ctx.waitTicks(60);
        c("time set 12300");
        r(fmt("summon raft:expedition_raft %d.5 99.6 %d.5 {Upgrades:27,Rotation:[90f,0f],Items:[{Slot:54b,id:\"minecraft:coal\",count:32}]}", s[0], s[1]));
        ctx.waitTicks(5);
        c("ride @p mount @e[type=raft:expedition_raft,limit=1,sort=nearest]");
        ctx.waitTicks(5);
        // no face() here: it teleports, and a teleport throws the rider off (scout B filmed the player under the raft);
        // the tp above already set yaw 90
        ready();
        // scout C: the drone ended low beside the raft and a lantern post hid the player at the helm; now it comes down
        // behind the raft and stops high over his shoulder (the lanterns stand at the corners, the mast and sail ahead)
        FilmCam cam = FilmCam.around(90).pos(-3.0, 16.0, -16.0).pos(0.0, 7.0, -9.0).pos(0.6, 3.4, -4.6).pos(0.2, 3.2, -4.0).lookPlayer(0.9);
        key(o -> o.keyUp, true);
        try {
            film("raft_sail", 180, cam);
        } finally {
            key(o -> o.keyUp, false);
        }
    }

    /** Three sharks circle a little raft (their path set every tick), seen from above the water. */
    private void sharks() {
        int[] s = seaSpot();
        int x = s[0] + 48, z = s[1];
        r(fmt("tp @p %d.5 101 %d.5 0 30", x, z));
        ctx.waitTicks(60);
        c("time set 6000");
        r(fmt("fill %d 99 %d %d 99 %d raft:raft_foundation", x - 2, z - 2, x + 2, z + 2), fmt("fill %d 100 %d %d 105 %d minecraft:air", x - 3, z - 3, x + 3, z + 3),
                fmt("tp @p %d.5 100 %d.5 0 30", x, z));
        hands("raft:plastic_hook", "minecraft:air");
        String[] types = {"raft:shark", "raft:hammerhead_shark", "raft:shark"};
        double[] radius = {5.0, 6.2, 7.4}, phase = {0, 2.2, 4.1};
        for (int k = 0; k < 3; k++) {
            r(fmt("summon %s %.2f 99.1 %.2f {NoAI:1b,PersistenceRequired:1b,Tags:[\"film%d\"]}", types[k], x + 0.5 + radius[k], z + 0.5, k));
        }
        int[] t = {0};
        Runnable swim = () -> {
            for (int k = 0; k < 3; k++) {
                double a = phase[k] + t[0] * 0.045 * (k == 1 ? -1 : 1);
                double px = x + 0.5 + Math.cos(a) * radius[k], pz = z + 0.5 + Math.sin(a) * radius[k];
                double yaw = Math.toDegrees(Math.atan2(-(-Math.sin(a)), Math.cos(a))) + (k == 1 ? 180 : 0);
                r(fmt("tp @e[tag=film%d,limit=1] %.3f %.3f %.3f %.1f 0", k, px, 99.35 + 0.12 * Math.sin(a * 2), pz, yaw));   // backs and fins just break the surface (100.0)
            }
            t[0]++;
        };
        for (int i = 0; i < 3; i++) {
            swim.run();
            ctx.waitTick();
        }
        ready();
        FilmCam cam = FilmCam.around(0).pos(-5.2, 3.8, -4.6).pos(-4.0, 3.2, -5.6).look(0, -0.9, 0.5);   // scout B: sharks tiny
        f.frames("sharks" + SUFFIX, 80, swim, cam);
    }

    /** The old lighthouse at dusk, the player at its foot, a drone around the tower. */
    private void lighthouse() {
        int[] lens = remember("lighthouse_lens", () -> {
            int[] at = locate("raft:raftdim", List.of("raft:old_lighthouse"), 0, 0, 100);
            if (at == null) return null;
            r(fmt("tp @p %d 140 %d", at[0], at[1]));
            ctx.waitTicks(60);
            return findBlock("raft:raftdim", "raft:lighthouse_lens", at[0], 120, at[1], 48, 40);
        });
        if (lens == null) {
            PackTest.LOG.warn("[dctest] no lighthouse found");
            return;
        }
        spot("lighthouse", () -> {
            r(fmt("tp @p %d %d %d", lens[0], lens[1] + 4, lens[2]));
            ctx.waitTicks(40);
            double[] foot = sp.getServer().computeOnServer(server -> {
                ServerLevel level = level(server, "raft:raftdim");
                double[] best = null;
                for (int rr = 5; rr <= 14; rr++) {
                    for (int k = 0; k < 24; k++) {
                        double a = 2 * Math.PI * k / 24;
                        int x = lens[0] + (int) Math.round(Math.cos(a) * rr), z = lens[2] + (int) Math.round(Math.sin(a) * rr);
                        for (int y = 101; y < lens[1] - 6; y++) {
                            BlockPos b = new BlockPos(x, y, z);
                            if (level.getBlockState(b.below()).isSolid() && level.getBlockState(b).isAir() && level.getBlockState(b.above()).isAir()) {
                                if (best == null || y < best[1]) {
                                    double yaw = Math.toDegrees(Math.atan2(-(lens[0] - x), lens[2] - z));
                                    best = new double[]{x + 0.5, y, z + 0.5, yaw};
                                }
                                break;
                            }
                        }
                    }
                }
                return best;
            });
            if (foot != null) tp(foot[0], foot[1], foot[2], (float) foot[3], -30);
            else fail("lighthouse foot");
        });
        c("time set 13000");
        hands("minecraft:lantern", "minecraft:air");
        double[] p = f.pose();
        ready();
        // scout B: the camera hung at half the tower's height and the player stood 50 degrees below its view; now it
        // circles low (above the ground there), looking at the lower part of the tower, the lens high in the frame
        double lx = lens[0] + 0.5, lz = lens[2] + 0.5;
        double a0 = Math.atan2(p[2] - lz, p[0] - lx);
        double rp = Math.hypot(p[0] - lx, p[2] - lz), rr = rp + 13;
        double[][] ks = new double[5][];
        for (int k = 0; k <= 4; k++) {
            double a = a0 - Math.toRadians(28) + Math.toRadians(40) * k / 4.0;
            ks[k] = new double[]{lx + Math.cos(a) * rr, 0, lz + Math.sin(a) * rr};
        }
        int ground = sp.getServer().computeOnServer(server -> {
            ServerLevel level = level(server, "raft:raftdim");
            int top = 0;
            for (double[] k : ks) top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(k[0]), (int) Math.floor(k[2])));
            return top;
        });
        double cy = Math.max(p[1] + 2, ground + 2);
        // aim halfway (in angle) between the player's body and the lens, so both stay in the 80 degree high frame
        double e1 = Math.atan2(p[1] + 1 - cy, rr - rp), e2 = Math.atan2(lens[1] + 1 - cy, rr);
        double ly = cy + rr * Math.tan((e1 + e2) / 2);
        PackTest.LOG.info("[dctest] lighthouse camera: radius {}, height {}, player {} deg, lens {} deg", (int) rr, (int) (cy - p[1]),
                (int) Math.toDegrees(e1), (int) Math.toDegrees(e2));
        FilmCam cam = FilmCam.world();
        for (int k = 0; k <= 4; k++) cam.pos(ks[k][0], cy + k * 0.4, ks[k][2]);
        cam.look(lx, ly, lz);
        film("lighthouse", 80, cam);
    }

    /** Port Solace under water: the diver with lamp helmet swims into the drowned city. */
    private void dive() {
        List<String> ids = List.of("raft:port_solace");
        int[] b = remember("solace_box", () -> {
            int[] at = locate("raft:raftdim", ids, 0, 0, 100);
            if (at == null) return null;
            r(fmt("tp @p %d 120 %d", at[0], at[1]));
            ctx.waitTicks(60);
            return box("raft:raftdim", ids, at[0], at[1]);
        });
        if (b == null) {
            PackTest.LOG.warn("[dctest] no Port Solace found");
            return;
        }
        int cx = (b[0] + b[3]) / 2, cz = (b[2] + b[5]) / 2;
        spot("solace", () -> {
            r(fmt("tp @p %d 96 %d", cx, cz));
            ctx.waitTicks(60);
            // a spot in open water 8-12 blocks above the city, looking towards its centre
            double[] w = sp.getServer().computeOnServer(server -> {
                ServerLevel level = level(server, "raft:raftdim");
                for (int rr = 12; rr <= 40; rr += 4) {
                    for (int k = 0; k < 16; k++) {
                        double a = 2 * Math.PI * k / 16;
                        int x = cx + (int) Math.round(Math.cos(a) * rr), z = cz + (int) Math.round(Math.sin(a) * rr);
                        level.getChunk(x >> 4, z >> 4);
                        int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                        if (floor > 92) continue;
                        int y = Math.min(94, floor + 10);
                        boolean open = true;
                        for (int dx = -2; open && dx <= 2; dx++) {
                            for (int dz = -2; dz <= 2; dz++) {
                                for (int dy = -1; dy <= 2; dy++) {
                                    if (!level.getFluidState(new BlockPos(x + dx, y + dy, z + dz)).is(net.minecraft.tags.FluidTags.WATER)) {
                                        open = false;
                                        break;
                                    }
                                }
                            }
                        }
                        if (open) {
                            double yaw = Math.toDegrees(Math.atan2(-(cx - x), cz - z));
                            return new double[]{x + 0.5, y, z + 0.5, yaw};
                        }
                    }
                }
                return null;
            });
            if (w != null) tp(w[0], w[1], w[2], (float) w[3], 20);
            else fail("water above Port Solace");
        });
        c("time set 6000");
        mode("survival");
        effect("night_vision", 0);
        effect("water_breathing", 0);
        effect("conduit_power", 0);
        armor("raft:diving_helmet[raft:diving_lamp={}]", "raft:oxygen_tank", "raft:wetsuit", "raft:flippers");
        hands("raft:sea_scooter", "minecraft:air");
        double[] p = f.pose();
        r(fmt("kill @e[type=minecraft:drowned,x=%.0f,y=%.0f,z=%.0f,distance=..64]", p[0], p[1], p[2]));
        // scout B: at pitch 20 the diver reached the houses after two seconds and the camera crashed into them
        face((float) p[3], 9);
        ready();
        // scout C: during a 5 s settle the diver sank to the floor; back up to the spot before the first frame
        tp(p[0], p[1], p[2], (float) p[3], 9);
        ctx.waitTicks(2);
        FilmCam cam = FilmCam.around(p[3]).pos(-0.7, 1.8, -3.8).pos(-1.0, 1.5, -3.3).look(0, -0.4, 5);
        key(o -> o.keyUp, true);
        key(o -> o.keySprint, true);
        try {
            film("dive_city", 95, cam, new At().at(2, () -> key(o -> o.keyUse, true)).m);
        } finally {
            key(o -> o.keyUse, false);
            key(o -> o.keySprint, false);
            key(o -> o.keyUp, false);
        }
    }

    /** The Abyssal Sanctum: the Tidewarden Key on the altar wakes the Leviathan, which rises from the pool. */
    private void leviathan() {
        List<String> ids = List.of("raft:abyssal_sanctum");
        int[] alt = remember("leviathan_altar", () -> {
            int[] at = locate("raft:raftdim", ids, 0, 0, 120);
            if (at == null) return null;
            r(fmt("tp @p %d 110 %d", at[0], at[1]));
            ctx.waitTicks(60);
            int[] bb = box("raft:raftdim", ids, at[0], at[1]);
            if (bb == null) return findBlock("raft:raftdim", "raft:leviathan_altar", at[0], 70, at[1], 64, 40);
            int x = (bb[0] + bb[3]) / 2, y = (bb[1] + bb[4]) / 2, z = (bb[2] + bb[5]) / 2;
            int rr = Math.max(bb[3] - bb[0], bb[5] - bb[2]) / 2 + 2, ry = (bb[4] - bb[1]) / 2 + 2;
            int[] a = findBlock("raft:raftdim", "raft:leviathan_altar", x, y, z, rr, ry);
            if (a == null) return null;
            // the facing points to the pool
            int fd = sp.getServer().computeOnServer(server -> level(server, "raft:raftdim").getBlockState(new BlockPos(a[0], a[1], a[2]))
                    .getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING).get2DDataValue());
            return new int[]{a[0], a[1], a[2], fd};
        });
        if (alt == null) {
            PackTest.LOG.warn("[dctest] no Leviathan altar found");
            return;
        }
        Direction facing = Direction.from2DDataValue(alt[3]);
        double px = alt[0] + 0.5 - facing.getStepX() * 2.5, pz = alt[2] + 0.5 - facing.getStepZ() * 2.5;
        float yaw = facing.toYRot();
        r(fmt("tp @p %.2f %d %.2f %.1f 15", px, alt[1], pz, yaw));
        ctx.waitTicks(40);
        r(fmt("kill @e[type=raft:leviathan,x=%d,y=%d,z=%d,distance=..80]", alt[0], alt[1], alt[2]));
        r(fmt("setblock %d %d %d raft:leviathan_altar[facing=%s,active=false]", alt[0], alt[1], alt[2], facing.getSerializedName()));
        mode("survival");
        effect("resistance", 4);
        effect("regeneration", 2);
        effect("water_breathing", 0);
        hands("raft:tidewarden_key", "minecraft:air");
        ready();
        BlockPos altar = new BlockPos(alt[0], alt[1], alt[2]);
        // scout C: over the shoulder from 4 blocks back the beast was a small head far out in the pool (1/8 of the
        // frame). Scout E (fov 56, 2.4 back and 2.4 up): the back of the player's head filled the lower middle and hid part
        // of the beast, which took a quarter of the width. Now a long lens (fov 38) from low behind the left shoulder,
        // a slow push in: the beast (about 2 blocks wide, it rises and roars at the pool centre 11.5 blocks ahead)
        // stands left of the middle, the player from the thighs up on the right, both at the same height, facing each other
        FilmCam cam = FilmCam.around(yaw).pos(-0.85, 1.7, -4.4).pos(-0.8, 1.6, -3.9).look(1.2, 2.4, 11.5);
        // 210 frames: the altar wakes (key), bubbles, the rise, the roar (about frame 65), the jaw closes, it dives
        At a = new At().at(1, () -> lookAt(altar))
                .at(5, () -> key(o -> o.keyUse, true)).at(7, () -> key(o -> o.keyUse, false))
                .at(14, () -> ctx.getInput().lookAt(yaw, -6));
        for (int k = 30; k < 210; k += 15) {
            a.at(k, () -> r(fmt("tp @p %.2f %d %.2f", px, alt[1], pz)));
        }
        ctx.runOnClient(mc -> mc.options.fov().set(38));
        try {
            film("leviathan", 210, cam, a.m);
        } finally {
            ctx.runOnClient(mc -> mc.options.fov().set(Integer.getInteger("dc.fov", 80)));
        }
    }

    // ---- END

    /** A dark hall: the player sets the Dream Star on its pedestal; it floats, turns and lights the room. */
    private void dreamStar() {
        place("set_star", 0, 150, Film.FLAT);
        face(0, 0);
        c("time set 18000", "fill ~-6 ~-1 ~-8 ~6 ~7 ~10 minecraft:polished_blackstone_bricks", "fill ~-5 ~ ~-7 ~5 ~6 ~9 minecraft:air",
                "fill ~-5 ~-1 ~-7 ~5 ~-1 ~9 minecraft:polished_blackstone", "fill ~-1 ~ ~-7 ~1 ~ ~3 minecraft:purple_carpet",
                "setblock ~ ~ ~5 questsicons:dream_star_pedestal",
                "setblock ~-4 ~ ~8 minecraft:amethyst_block", "setblock ~-4 ~1 ~8 minecraft:amethyst_cluster",
                "setblock ~4 ~ ~8 minecraft:amethyst_block", "setblock ~4 ~1 ~8 minecraft:amethyst_cluster",
                "setblock ~-5 ~ ~5 minecraft:quartz_pillar", "setblock ~-5 ~1 ~5 minecraft:quartz_pillar", "setblock ~-5 ~2 ~5 minecraft:quartz_pillar",
                "setblock ~5 ~ ~5 minecraft:quartz_pillar", "setblock ~5 ~1 ~5 minecraft:quartz_pillar", "setblock ~5 ~2 ~5 minecraft:quartz_pillar",
                "setblock ~-3 ~5 ~5 minecraft:soul_lantern[hanging=true]", "setblock ~3 ~5 ~5 minecraft:soul_lantern[hanging=true]",
                "setblock ~-4 ~ ~1 minecraft:candle[candles=3,lit=true]", "setblock ~4 ~ ~1 minecraft:candle[candles=3,lit=true]",
                "setblock ~-3 ~5 ~-2 minecraft:soul_lantern[hanging=true]", "setblock ~3 ~5 ~-2 minecraft:soul_lantern[hanging=true]",
                "setblock ~-4 ~ ~-4 minecraft:candle[candles=4,lit=true]", "setblock ~4 ~ ~-4 minecraft:candle[candles=4,lit=true]");
        BlockPos base = sp.getServer().computeOnServer(server -> player(server).blockPosition());
        BlockPos ped = base.offset(0, 0, 5);
        c("execute as @p at @p run tp @p ~ ~ ~-2 0 10");
        hands("questsicons:dream_star", "minecraft:air");
        ready();
        double x = base.getX() + 0.5, y = base.getY(), z = base.getZ() + 0.5;
        FilmCam cam = FilmCam.world().pos(x + 0.8, y + 1.8, z - 4.6).pos(x + 2.0, y + 1.9, z - 0.5).pos(x + 2.9, y + 1.6, z + 3.2).pos(x + 2.6, y + 1.5, z + 6.4)
                .look(x, y + 1.4, z + 1.5).look(x, y + 1.4, z + 4).look(x - 0.2, y + 1.4, z + 4.4).look(x - 0.6, y + 1.3, z + 3.2);
        film("dream_star", 180, cam, new At()
                .at(2, () -> key(o -> o.keyUp, true)).at(18, () -> key(o -> o.keyUp, false))
                .at(22, () -> lookAt(ped)).at(26, () -> key(o -> o.keyUse, true)).at(28, () -> key(o -> o.keyUse, false)).m);
    }

    // ---- "and so much more": one-second clips

    private void backpack() {
        place("set_backpack", 110, 0, FLOWERS);
        face(0, 30);
        c("time set 5000", "fill ~-4 ~ ~-3 ~4 ~6 ~5 minecraft:air", "setblock ~ ~ ~2 travelersbackpack:fox[facing=north]",
                "setblock ~2 ~ ~3 minecraft:campfire[lit=true]");
        BlockPos bp = sp.getServer().computeOnServer(server -> player(server).blockPosition().offset(0, 0, 2));
        mode("survival");
        hands("minecraft:air", "minecraft:air");
        ready();
        FilmCam cam = FilmCam.around(0).pos(2.6, 1.4, 2.8).pos(3.0, 1.5, 0.4).pos(2.2, 1.6, -2.0).lookPlayer(1.1);
        film("m_backpack", 40, cam, new At().at(1, () -> lookAt(bp)).at(4, () -> ctx.getInput().holdShift())
                .at(6, () -> key(o -> o.keyUse, true)).at(8, () -> key(o -> o.keyUse, false)).at(10, () -> ctx.getInput().releaseShift())
                .at(14, () -> ctx.getInput().lookAt(0, 0)).m);
    }

    private void waystone() {
        place("set_waystone", 110, 40, Film.FLAT);
        face(0, 5);
        c("time set 11600", "fill ~-4 ~ ~-3 ~4 ~6 ~5 minecraft:air",
                "setblock ~ ~ ~2 waystones:mossy_andesite_waystone[half=lower,facing=north]",
                "setblock ~ ~1 ~2 waystones:mossy_andesite_waystone[half=upper,facing=north]", "fill ~-2 ~-1 ~1 ~2 ~-1 ~3 minecraft:mossy_cobblestone");
        BlockPos ws = sp.getServer().computeOnServer(server -> player(server).blockPosition().offset(0, 0, 2));
        hands("minecraft:air", "minecraft:air");
        ready();
        FilmCam cam = FilmCam.around(0).pos(3.6, 1.4, 2.2).pos(3.4, 1.6, 1.4).look(0, 1.2, 1.2);
        film("m_waystone", 40, cam, new At().at(1, () -> lookAt(ws)).at(3, () -> key(o -> o.keyUse, true)).at(5, () -> key(o -> o.keyUse, false))
                .at(6, () -> ctx.setScreen(() -> null)).at(7, () -> ctx.setScreen(() -> null)).m);
    }

    private void snail() {
        place("set_snail", 110, 80, FLOWERS);
        face(0, 0);
        c("time set 4000", "fill ~-5 ~ ~-4 ~5 ~6 ~8 minecraft:air replace #minecraft:logs", "fill ~-5 ~ ~-4 ~5 ~6 ~8 minecraft:air replace #minecraft:leaves",
                "fill ~-6 ~ ~-4 ~6 ~3 ~8 minecraft:air replace #minecraft:replaceable",
                "summon lovely_snails:snail ~ ~ ~ {Rotation:[0f,0f],PersistenceRequired:1b,equipment:{saddle:{id:\"minecraft:saddle\",count:1}}}");
        ctx.waitTicks(3);
        c("ride @p mount @e[type=lovely_snails:snail,limit=1,sort=nearest]");
        hands("minecraft:air", "minecraft:air");
        ready();
        FilmCam cam = orbit(0, 3.6, 1.2, 1.5, 50, 95, 0.7);   // scout B: at 5 blocks the snail was tiny
        key(o -> o.keyUp, true);
        try {
            film("m_snail", 40, cam);
        } finally {
            key(o -> o.keyUp, false);
        }
    }

    private void animals() {
        spot("savanna", () -> {
            c("execute in minecraft:overworld run tp @p 1200 200 -300");
            if (!f.findLand(List.of("minecraft:savanna", "minecraft:savanna_plateau", "terralith:savanna_badlands"), 3)) fail("savanna");
            face(0, 0);
        });
        c("time set 10000", "fill ~-8 ~ ~-4 ~8 ~10 ~16 minecraft:air replace #minecraft:logs", "fill ~-8 ~ ~-4 ~8 ~10 ~16 minecraft:air replace #minecraft:leaves",
                "summon naturalist:elephant ~-3 ~ ~9 {Rotation:[200f,0f],PersistenceRequired:1b}", "summon naturalist:elephant ~-6 ~ ~12 {Rotation:[190f,0f],PersistenceRequired:1b,Age:-24000}",
                "summon naturalist:giraffe ~4 ~ ~11 {Rotation:[160f,0f],PersistenceRequired:1b}", "summon naturalist:zebra ~1 ~ ~7 {Rotation:[120f,0f],PersistenceRequired:1b}");
        hands("minecraft:air", "minecraft:air");
        ready();
        FilmCam cam = FilmCam.around(0).pos(1.6, 1.6, -3.0).pos(0.8, 1.9, -3.4).look(0, 2.0, 9);
        key(o -> o.keyUp, true);
        try {
            film("m_animals", 40, cam);
        } finally {
            key(o -> o.keyUp, false);
        }
    }

    private void moobloom() {
        place("set_moobloom", 150, 0, FLOWERS);
        face(0, 10);
        // scout B: the camera (9 blocks out) sat in tall grass; clear plants up to it, keep the low flowers by the herd
        c("time set 7000", "fill ~-6 ~ ~-4 ~6 ~8 ~11 minecraft:air replace #minecraft:logs", "fill ~-6 ~ ~-4 ~6 ~8 ~11 minecraft:air replace #minecraft:leaves",
                "fill ~-6 ~ ~-2 ~6 ~3 ~11 minecraft:air replace #minecraft:replaceable", "fill ~-3 ~ ~-1 ~3 ~2 ~4 minecraft:air replace #minecraft:flowers");
        hands("minecraft:air", "minecraft:air");
        ready();
        // scout E: summoned before the settle, the herd had walked out of the picture by the first frame. Now it comes
        // after the settle and stands still (NoAI). B5: placed 1.7 blocks to the side, the cow was cut by the frame edge
        // (in 9:16 the horizontal half-angle is only 25 degrees); now both stand within 1 block of the middle line,
        // between the player and the camera, which looks straight down that line
        c("summon friendsandfoes:moobloom ~0.9 ~ ~1.6 {Rotation:[345f,0f],NoAI:1b,PersistenceRequired:1b}",
                "summon friendsandfoes:moobloom ~-0.8 ~ ~2.4 {Rotation:[20f,0f],NoAI:1b,PersistenceRequired:1b,Age:-24000}",
                "summon naturalist:butterfly ~-0.5 ~2 ~2.5 {PersistenceRequired:1b}", "summon naturalist:butterfly ~0.6 ~2.3 ~2 {PersistenceRequired:1b}",
                "summon naturalist:butterfly ~0.2 ~1.7 ~3.2 {PersistenceRequired:1b}");
        ctx.waitTicks(4);
        FilmCam cam = FilmCam.around(0).pos(0.15, 1.8, 5.2).pos(0.0, 1.7, 4.7).look(0, 0.8, 1.5);
        film("m_moobloom", 40, cam);
    }

    private void graveyard() {
        place("set_graveyard", 150, 60, Film.FLAT);
        face(0, 0);
        c("time set 13000", "fill ~-10 ~ ~-4 ~10 ~10 ~20 minecraft:air replace #minecraft:logs", "fill ~-10 ~ ~-4 ~10 ~10 ~20 minecraft:air replace #minecraft:leaves",
                "place structure graveyard:small_graveyard ~-4 ~ ~6");
        ctx.waitTicks(10);
        c("summon graveyard:ghoul ~1 ~ ~5 {NoAI:1b,PersistenceRequired:1b,Rotation:[190f,0f]}",
                "summon graveyard:revenant ~-2 ~ ~7 {NoAI:1b,PersistenceRequired:1b,Rotation:[160f,0f]}");
        hands("minecraft:iron_sword", "minecraft:torch");
        ready();
        FilmCam cam = FilmCam.around(0).pos(1.5, 2.0, -3.8).pos(1.2, 1.8, -3.0).look(-0.4, 1.2, 5);
        film("m_graveyard", 40, cam);
    }

    private void wand() {
        place("set_wand", 150, 120, Film.FLAT);
        face(0, 0);
        c("time set 6000", "fill ~-6 ~ ~-3 ~6 ~6 ~7 minecraft:air", "fill ~-4 ~ ~3 ~4 ~ ~3 minecraft:stone_bricks");
        mode("survival");
        hands("constructionwand:diamond_wand", "minecraft:air");
        c("give @p minecraft:stone_bricks 64");
        ready();
        // eye (1.62) to the middle of the row's top face (y 1, 3.5 ahead): about 11.7 degrees down
        FilmCam cam = FilmCam.around(0).pos(1.0, 3.0, -3.0).pos(0.7, 2.8, -2.4).look(0, 0.6, 3);
        film("m_wand", 40, cam, new At().at(1, () -> ctx.getInput().lookAt(0, 11.7f))
                .at(5, () -> key(o -> o.keyUse, true)).at(7, () -> key(o -> o.keyUse, false)).m);
    }
}
