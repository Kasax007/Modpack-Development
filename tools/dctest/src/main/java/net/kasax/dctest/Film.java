package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.Difficulty;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Footage for the Dreamcraft short: every shot is filmed frame by frame in portrait (1080x1920,
 * 30 fps of game time, rendered between ticks) plus one landscape still for the descriptions.
 * Shots: -Pscene=film -Pshots=a,b,c -Pout=DIR; "name@24" films a shot at render distance 24.
 *
 * <p>Filming (since TikTok v3, ported from the Beach Craft harness): between two filmed frames the game runs its ticks
 * without drawing (NoRenderMixin), the world stands still while a frame is read back from the GPU (HoldWorldMixin),
 * the shader clock runs at 1/30 s per frame (IrisClockMixin), frames are saved as JPEG in the background (-Ddc.jpg,
 * default on) and a free camera (FilmCam, FreeCamMixin) can fly around the player. Settling at a new place waits for
 * the server's chunks first (no frames) and then lets the client mesh them (a frame at most every second).
 */
final class Film {
    private final ClientGameTestContext ctx;
    final Path out;
    private TestSingleplayerContext sp;

    Film(ClientGameTestContext ctx, Path out) {
        this.ctx = ctx;
        this.out = out;
    }

    /** Runs a command; block, summon and relative commands run at the player's position. */
    void cmd(String c) {
        String first = c.split(" ")[0];
        boolean global = List.of("execute", "tp", "gamerule", "time", "weather", "item", "quests", "effect", "kill").contains(first);
        sp.getServer().runCommand(global ? c : "execute as @p at @p run " + c);
    }

    void cmds(String... cs) {
        for (String c : cs) cmd(c);
    }

    static final int RD = Integer.getInteger("dc.rd", 12);
    /** Render distance of the current shot ("name@rd" in the shot list, else -Ddc.rd). */
    int rd = RD;
    /** Name of the current take: the shot spec with "@" replaced by "_r" (cal_vista@24 films into cal_vista_r24). */
    String take = "";

    void renderDistance(int r) {
        rd = r;
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(r);
            mc.options.simulationDistance().set(Math.min(r, 12));
            // the server sends chunks only within the view distance the client last reported (at join: dc.rd)
            mc.options.broadcastOptions();
        });
        ctx.waitTicks(2);
    }

    /**
     * Waits (at most maxSeconds) until every chunk within the render distance (minus one) is on the client and all
     * sections are built, so no half-loaded terrain shows up in a shot. First the server generates the chunks around
     * the player without client frames in the way (with shaders a frame takes seconds), then the client meshes and
     * draws them with a frame at most every second.
     */
    void settle(int maxSeconds) {
        long t0 = System.currentTimeMillis(), end = t0 + Math.max(60, maxSeconds) * 1000L;
        FilmState.skipFrames = true;
        int missing = -1, ticks = 0;
        try {
            long log = t0;
            while (System.currentTimeMillis() < end && (missing = serverChunksMissing()) > 0) {
                if (System.currentTimeMillis() - log > 30_000) {
                    log = System.currentTimeMillis();
                    PackTest.LOG.info("[dctest] settle rd {}: server still misses {} chunks after {} s ({} ticks)", rd, missing, (log - t0) / 1000, ticks);
                }
                ctx.waitTicks(20);
                ticks += 20;
            }
        } finally {
            FilmState.skipFrames = false;
        }
        long t1 = System.currentTimeMillis();
        int drawn0 = FilmState.drawn;
        boolean ok = false;
        FilmState.throttleMs = 1000;
        try {
            ctx.waitTicks(10);
            long log = t1;
            while (System.currentTimeMillis() < end) {
                if (clientReady()) {
                    ok = true;
                    break;
                }
                if (System.currentTimeMillis() - log > 30_000) {
                    log = System.currentTimeMillis();
                    PackTest.LOG.info("[dctest] settle rd {}: client not ready after {} s ({} frames drawn): {}", rd, (log - t1) / 1000,
                            FilmState.drawn - drawn0, clientState());
                }
                ctx.waitTicks(10);
            }
        } finally {
            FilmState.throttleMs = 0;
        }
        long t2 = System.currentTimeMillis();
        PackTest.LOG.info("[dctest] SETTLE {} rd {}: {} s (server {} s / {} ticks{}, client {} s, {} frames drawn){} | {}", take, rd, (t2 - t0) / 1000,
                (t1 - t0) / 1000, ticks, missing > 0 ? ", " + missing + " chunks missing" : "", (t2 - t1) / 1000, FilmState.drawn - drawn0,
                ok ? "" : " NOT SETTLED (" + clientState() + ")", mem());
    }

    /** Number of chunks within the render distance (minus one) of the player that the server has not fully loaded. */
    private int serverChunksMissing() {
        int r = rd;
        return sp.getServer().computeOnServer(server -> {
            var pl = server.getPlayerList().getPlayers().getFirst();
            var level = (net.minecraft.server.level.ServerLevel) pl.level();
            int need = Math.max(2, r - 1), miss = 0;
            int cx = pl.chunkPosition().x(), cz = pl.chunkPosition().z();
            for (int dx = -need; dx <= need; dx++) {
                for (int dz = -need; dz <= need; dz++) {
                    if (dx * dx + dz * dz > need * need) continue;
                    if (!level.getChunkSource().hasChunk(cx + dx, cz + dz)) miss++;
                }
            }
            return miss;
        });
    }

    /** Why the client is not ready yet (for the settle log): level loaded, chunks missing, Sodium's build queue. */
    private String clientState() {
        return ctx.computeOnClient(mc -> {
            if (mc.level == null || mc.player == null) return "no level";
            boolean loaded = mc.getConnection() == null || mc.getConnection().hasClientLoaded();
            int need = Math.max(2, mc.options.getEffectiveRenderDistance() - 1), miss = 0;
            int cx = mc.player.chunkPosition().x(), cz = mc.player.chunkPosition().z();
            for (int dx = -need; dx <= need; dx++) {
                for (int dz = -need; dz <= need; dz++) {
                    if (dx * dx + dz * dz <= need * need && !mc.level.getChunkSource().hasChunk(cx + dx, cz + dz)) miss++;
                }
            }
            String sodium;
            try {
                Class<?> c = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
                Object r = c.getMethod("instanceNullable").invoke(null);
                var f = c.getDeclaredField("renderSectionManager");
                f.setAccessible(true);
                Object rsm = r == null ? null : f.get(r);
                Object builder = rsm == null ? null : rsm.getClass().getMethod("getBuilder").invoke(rsm);
                sodium = builder == null ? "no sodium renderer" : "sodium queue " + builder.getClass().getMethod("getScheduledJobCount").invoke(builder)
                        + ", " + c.getMethod("getChunksDebugString").invoke(r);
            } catch (ReflectiveOperationException | RuntimeException e) {
                sodium = "sodium ? " + e;
            }
            return "loaded " + loaded + ", effective rd " + mc.options.getEffectiveRenderDistance() + ", client misses " + miss
                    + " chunks, all sections " + mc.levelRenderer.hasRenderedAllSections() + ", " + sodium;
        });
    }

    private boolean clientReady() {
        return ctx.computeOnClient(mc -> {
            if (mc.level == null || mc.player == null) return true;
            // after a dimension change the player only moves once the client has loaded the level (needs drawn frames)
            if (mc.getConnection() != null && !mc.getConnection().hasClientLoaded()) return false;
            int need = Math.max(2, mc.options.getEffectiveRenderDistance() - 1);
            int cx = mc.player.chunkPosition().x(), cz = mc.player.chunkPosition().z();
            for (int dx = -need; dx <= need; dx++) {
                for (int dz = -need; dz <= need; dz++) {
                    if (dx * dx + dz * dz > need * need) continue;
                    if (!mc.level.getChunkSource().hasChunk(cx + dx, cz + dz)) return false;
                }
            }
            return mc.levelRenderer.hasRenderedAllSections();
        });
    }

    /**
     * Dynamic FPS (in the pack) limits an unfocused window to one frame per second (and an idle one to ten). Under Xvfb
     * the window counts as unfocused, so every tick without a drawn frame (settling, the ticks between filmed frames)
     * waited for that limit. The film scene switches the mod off, like its toggle key does.
     */
    private void noDynamicFps() {
        ctx.runOnClient(mc -> {
            try {
                Class<?> c = Class.forName("dynamic_fps.impl.DynamicFPSMod");
                Object state = c.getMethod("powerState").invoke(null);
                Object target = c.getMethod("targetFrameRate").invoke(null);
                boolean off = (Boolean) c.getMethod("isDisabled").invoke(null);
                if (!off) c.getMethod("toggleDisabled").invoke(null);
                PackTest.LOG.info("[dctest] Dynamic FPS: state {}, target {} fps, was {}, now disabled = {}", state, target,
                        off ? "off" : "on", c.getMethod("isDisabled").invoke(null));
            } catch (ReflectiveOperationException | RuntimeException e) {
                PackTest.LOG.info("[dctest] Dynamic FPS not switched off: {}", e.toString());
            }
        });
    }

    /**
     * Sodium's "flawless frames" (the API video recorders use): before a frame is drawn, every visible section is
     * built, blocking. Without it Sodium only schedules as much building per drawn frame as fits in ~100 ms per worker,
     * so with shader frames seconds apart a fresh view took many minutes to settle, and a moving camera showed holes.
     */
    @SuppressWarnings("unchecked")
    private void flawlessFrames() {
        ctx.runOnClient(mc -> {
            try {
                Class<?> c = Class.forName("net.caffeinemc.mods.sodium.client.util.FlawlessFrames");
                var provider = (java.util.function.Function<String, java.util.function.Consumer<Boolean>>) c.getMethod("getProvider").invoke(null);
                provider.apply("dctest").accept(true);
                FilmState.buildAll = true;
                PackTest.LOG.info("[dctest] Sodium flawless frames: {}", c.getMethod("isActive").invoke(null));
            } catch (ReflectiveOperationException | RuntimeException e) {
                PackTest.LOG.info("[dctest] Sodium flawless frames not available: {}", e.toString());
            }
        });
    }

    /** Resident and peak memory of this JVM (from /proc) and the heap in use. */
    static String mem() {
        StringBuilder b = new StringBuilder();
        try {
            for (String l : Files.readAllLines(Path.of("/proc/self/status"))) {
                if (l.startsWith("VmRSS") || l.startsWith("VmHWM")) b.append(l.replaceAll("\\s+", " ").replace(" kB", "")).append(" kB ");
            }
        } catch (IOException | RuntimeException e) {
            b.append("no /proc ");
        }
        Runtime r = Runtime.getRuntime();
        return b.append("heap ").append((r.totalMemory() - r.freeMemory()) >> 20).append('/').append(r.maxMemory() >> 20).append(" MB").toString();
    }

    void portrait() {
        ctx.getInput().resizeWindow(1080, 1920);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(4);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
    }

    void landscape() {
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(3);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
    }

    void hud(boolean visible) {
        ctx.runOnClient(mc -> {
            if (mc.gui.hud.isHidden() == visible) mc.gui.hud.toggle();
        });
    }

    void camera(CameraType type) {
        ctx.runOnClient(mc -> mc.options.setCameraType(type));
    }

    /** -Ddc.jpg=false keeps the PNG frames (default: JPEG, quality -Ddc.jpgq, default 95). */
    static final boolean JPG = !"false".equals(System.getProperty("dc.jpg"));
    static final float JPG_Q = Integer.getInteger("dc.jpgq", 95) / 100f;
    private final ExecutorService saver = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "dctest-jpeg");
        t.setDaemon(true);
        return t;
    });

    /** -Ddc.step: draw only every N-th frame of a take (scout runs without shaders, for checking the action). */
    static final int STEP = Math.max(1, Integer.getInteger("dc.step", 1));

    /** Films {@code frames} frames at 30 fps of game time into out/shot/f00000.jpg. */
    void frames(String shot, int frames, Runnable perTick) {
        frames(shot, frames, perTick, null);
    }

    /**
     * Films {@code frames} frames at 30 fps of game time into out/shot/f00000.jpg: frame i shows game time i/30 s
     * after the start (ticks run between the frames without drawing, the partial tick of each frame keeps motion
     * smooth). The world stands still while a frame is read back, the shader clock advances 1/30 s per frame, toasts
     * are cleared before every frame and the free camera (if any) is placed right before it.
     */
    void frames(String shot, int frames, Runnable perTick, FilmCam cam) {
        Path dir = out.resolve(shot);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        int tick = 0, safety0 = FilmState.readbackDraws, skipped0 = FilmState.readbackSkipped;
        long t0 = System.nanoTime(), clock0 = FilmState.filmClock ? FilmState.irisNow + FilmState.FRAME_NANOS : System.nanoTime();
        long min = Long.MAX_VALUE, max = 0, inTicks = 0, inShots = 0;
        FilmSound.start(dir, 30, ctx.computeOnClient(mc -> mc.level == null ? 0L : mc.level.getGameTime()));
        try {
            // -Ddc.step=N (scout runs): only every N-th frame is drawn, the game time still runs at 30 fps
            for (int i = 0; i < frames; i += STEP) {
                long f0 = System.nanoTime();
                double t = i * 20.0 / 30.0;
                int whole = (int) Math.floor(t);
                FilmState.skipFrames = true;
                while (tick < whole) {
                    if (perTick != null) perTick.run();
                    ctx.waitTick();
                    tick++;
                }
                long s0 = System.nanoTime();
                inTicks += s0 - f0;
                float delta = (float) (t - whole);
                int fi = i;
                ctx.runOnClient(mc -> {
                    mc.gui.toastManager().clear();
                    if (cam != null) cam.apply(mc, fi, frames, delta);
                });
                FilmState.clockNanos = clock0 + Math.round(i * 1e9 / 30);
                // the framework draws the frame at once, then runs ticks until the GPU has copied it out: hold the
                // world meanwhile (else every frame cost extra game ticks) and draw nothing in those ticks
                FilmState.readbackSince = System.currentTimeMillis();
                FilmState.readback = true;
                FilmState.holdWorld = true;
                Path png;
                try {
                    png = ctx.takeScreenshot(TestScreenshotOptions.of(String.format(Locale.ROOT, "f%05d", i)).withDeltaTicks(delta)
                            .disableCounterPrefix().withDestinationDir(dir));
                } finally {
                    FilmState.holdWorld = false;
                    FilmState.readback = false;
                }
                inShots += System.nanoTime() - s0;
                save(png);
                long df = System.nanoTime() - f0;
                min = Math.min(min, df);
                max = Math.max(max, df);
                if (i % 15 == 14 || (STEP > 1 && i % 15 < STEP && i > 0)) {
                    PackTest.LOG.info("[dctest] {}: {}/{} frames, {} ms per frame", shot, i + 1, frames, (System.nanoTime() - t0) / 1_000_000 / (i + 1));
                }
            }
        } finally {
            FilmState.skipFrames = false;
            FilmState.clockNanos = -1;
            if (cam != null) FilmState.freeCam = null;
            FilmSound.stop();
        }
        try {
            saver.submit(() -> {}).get();
        } catch (Exception e) {
            PackTest.LOG.warn("[dctest] jpeg saver: {}", e.toString());
        }
        int n = Math.max(1, frames);
        PackTest.LOG.info("[dctest] FILMED {} rd {}: {} frames, {} ms per frame (min {}, max {}; ticks {} ms, screenshot {} ms, "
                        + "{} skipped readback ticks per frame){} | {}", shot, rd, frames, (System.nanoTime() - t0) / 1_000_000 / n,
                min / 1_000_000, max / 1_000_000, inTicks / 1_000_000 / n, inShots / 1_000_000 / n,
                String.format(Locale.ROOT, "%.1f", (FilmState.readbackSkipped - skipped0) / (double) n),
                FilmState.readbackDraws > safety0 ? ", readback safety drew " + (FilmState.readbackDraws - safety0) + " frames" : "", mem());
    }

    /** Converts a screenshot to JPEG in the background (and deletes the PNG) while the next frame renders. */
    private void save(Path png) {
        if (!JPG || png == null) return;
        saver.submit(() -> {
            try {
                BufferedImage src = ImageIO.read(png.toFile());
                int w = src.getWidth(), h = src.getHeight();
                BufferedImage rgb = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                int[] row = new int[w];
                for (int y = 0; y < h; y++) {
                    src.getRGB(0, y, w, 1, row, 0, w);
                    rgb.setRGB(0, y, w, 1, row, 0, w);
                }
                String name = png.getFileName().toString();
                Path dst = png.resolveSibling(name.substring(0, name.length() - 4) + ".jpg");
                ImageWriter wr = ImageIO.getImageWritersByFormatName("jpeg").next();
                ImageWriteParam prm = wr.getDefaultWriteParam();
                prm.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                prm.setCompressionQuality(JPG_Q);
                try (ImageOutputStream os = ImageIO.createImageOutputStream(dst.toFile())) {
                    wr.setOutput(os);
                    wr.write(null, new IIOImage(rgb, null, null), prm);
                } finally {
                    wr.dispose();
                }
                Files.delete(png);
            } catch (Exception e) {
                PackTest.LOG.warn("[dctest] jpeg {} failed: {}", png.getFileName(), e.toString());
            }
        });
    }

    void still(String name) {
        ctx.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(out.resolve("stills")));
    }

    /** Portrait frames, then a landscape still of the same view. */
    /** -Ddc.nostills=true: portrait frames only (with shaders every window resize costs native memory). */
    static final boolean NO_STILLS = Boolean.getBoolean("dc.nostills");

    /**
     * -Ddc.stillsonly=true: only one landscape still per shot (pictures for the CurseForge page), no portrait frames.
     * -Ddc.times=shot:time,...: time of day per shot (default noon); -Ddc.fov: field of view (default 80);
     * -Ddc.warm: ticks rendered before a still, so the shader's exposure and anti-aliasing settle (default 30).
     */
    static final boolean STILLS_ONLY = Boolean.getBoolean("dc.stillsonly");
    static final java.util.Map<String, String> TIMES = new java.util.HashMap<>();
    static {
        for (String kv : System.getProperty("dc.times", "").split(",")) {
            String[] a = kv.split(":");
            if (a.length == 2) TIMES.put(a[0].trim(), a[1].trim());
        }
    }
    static final int WARM = Integer.getInteger("dc.warm", 30);

    /** A landscape still only: settle, let the shader settle (running the shot's per-tick action), take the still. */
    void stillOnly(String shot, int settleMax, Runnable perTick) {
        landscape();
        settle(settleMax);
        for (int i = 0; i < WARM; i++) {
            if (perTick != null) perTick.run();
            ctx.waitTick();
        }
        still(shot);
    }

    void shoot(String shot, int frames, Runnable perTick) {
        if (STILLS_ONLY) {
            stillOnly(shot, 900, null);
            return;
        }
        portrait();
        settle(900);
        frames(shot, frames, perTick);
        if (NO_STILLS) return;
        landscape();
        settle(120);
        still(shot);
        portrait();
    }

    void run(List<String> shots) {
        ctx.runOnClient(mc -> {
            var o = mc.options;
            o.renderDistance().set(RD);
            o.simulationDistance().set(Math.min(RD, 12));
            o.fov().set(Integer.getInteger("dc.fov", 80));
            o.bobView().set(false);
            o.showAutosaveIndicator().set(false);
            o.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
            // no frame cap: the vanilla AFK limit (10 fps without input) slowed every tick between filmed frames
            o.framerateLimit().set(260);
            o.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
        });
        if (shots.contains("menu")) {
            portrait();
            ctx.waitTicks(40);
            frames("menu", 45, null);
            landscape();
            ctx.waitTicks(20);
            still("menu");
        }
        noDynamicFps();
        flawlessFrames();
        FilmState.irisNow = System.nanoTime();
        FilmState.filmClock = true;
        long w0 = System.currentTimeMillis();
        PackTest.LOG.info("[dctest] creating the world | {}", mem());
        sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft-film");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.NORMAL);
        }).create();
        PackTest.LOG.info("[dctest] WORLD created in {} s | {}", (System.currentTimeMillis() - w0) / 1000, mem());
        cmds("gamerule advance_time false", "gamerule advance_weather false", "time set 6000", "weather clear",
                "gamerule send_command_feedback false", "gamerule show_advancement_messages false", "gamerule spawn_monsters false");
        ctx.waitTicks(40);
        hud(false);
        for (String spec : shots) {
            int at = spec.indexOf('@');
            String shot = at > 0 ? spec.substring(0, at) : spec;
            take = at > 0 ? shot + "_r" + spec.substring(at + 1) : shot;
            int r = at > 0 ? Integer.parseInt(spec.substring(at + 1)) : RD;
            long s0 = System.currentTimeMillis();
            PackTest.LOG.info("[dctest] shot {} (rd {}) | {}", take, r, mem());
            if (r != rd) renderDistance(r);
            cmd("time set " + TIMES.getOrDefault(take, TIMES.getOrDefault(shot, "6000")));
            try {
                shot(shot);
            } catch (Exception e) {
                PackTest.LOG.warn("[dctest] shot {} failed: {}", take, e.toString());
            }
            FilmState.skipFrames = false;
            FilmState.holdWorld = false;
            FilmState.freeCam = null;
            PackTest.LOG.info("[dctest] SHOT {} done in {} s | {}", take, (System.currentTimeMillis() - s0) / 1000, mem());
        }
        sp.close();
    }

    private void shot(String shot) {
        if (!shot.equals("magic")) {
            cmds("item replace entity @p weapon.offhand with air", "item replace entity @p armor.head with air",
                    "item replace entity @p armor.chest with air", "item replace entity @p armor.legs with air", "item replace entity @p armor.feet with air");
        }
        // TikTok v3 shots first: some names (questbook, kitchen, mutant) are also v2 shots below
        if (DcShots.SHOTS.contains(shot)) {
            new DcShots(this, ctx, sp).shot(shot);
            return;
        }
        switch (shot) {
            case "menu" -> {
            }
            case "shadertest" -> {
                cmds("execute in minecraft:overworld run tp @p 120 200 120");
                findLand(FLAT, 2);
                camera(CameraType.THIRD_PERSON_BACK);
                portrait();
                settle(900);
                frames("shadertest", 8, null);
            }
            case "vista" -> {
                // a Terralith landscape: the player on the highest spot nearby, looking into the open, slow pan
                cmds("execute in minecraft:overworld run tp @p 600 200 600");
                hands("air");
                for (String biome : List.of("terralith:skylands_summer", "terralith:skylands_spring", "terralith:skylands_autumn",
                        "terralith:mirage_isles", "terralith:amethyst_canyon", "terralith:yellowstone", "terralith:painted_mountains",
                        "terralith:bryce_canyon", "terralith:white_cliffs", "terralith:alpine_highlands")) {
                    if (findLand(List.of(biome), 30)) break;
                }
                peak(48);
                vantage(16);
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("vista", 75, () -> cmd("execute as @p at @p run tp @p ~ ~ ~ ~0.35 ~"));
            }
            case "questbook" -> {
                camera(CameraType.FIRST_PERSON);
                cmd("quests complete all @p");
                ctx.waitTicks(10);
                cmd("quests reset all @p");
                cmd("quests complete 69EBF5E4D7E44EE2 @p");
                ctx.waitTicks(10);
                if (STILLS_ONLY) {
                    landscape();
                    ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
                    ctx.waitTicks(30);
                    still("questbook");
                } else {
                    portrait();
                    ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
                    ctx.waitTicks(20);
                    frames("questbook", 40, null);
                    landscape();
                    ctx.waitTicks(10);
                    still("questbook");
                    portrait();
                }
                ctx.setScreen(() -> null);
            }
            case "raft" -> {
                cmds("execute in raft:raftdim run tp @p 0 120 0");
                ctx.waitTicks(60);
                int y = ctx.computeOnClient(mc -> mc.level.getSeaLevel());
                String yy = String.valueOf(y);
                String r = "execute in raft:raftdim run ";
                cmds(r + "fill -5 " + yy + " -6 5 " + yy + " 5 raft:raft_foundation",
                        r + "fill -5 " + (y + 1) + " -6 5 " + (y + 7) + " 5 minecraft:air",
                        // mast with a striped sail and the flag, straight ahead
                        r + "fill 0 " + (y + 1) + " -4 0 " + (y + 6) + " -4 minecraft:stripped_oak_log",
                        r + "fill -2 " + (y + 3) + " -4 2 " + (y + 6) + " -4 raft:sail_canvas_red_striped",
                        r + "setblock 0 " + (y + 7) + " -4 raft:raft_flag",
                        // farm on the left
                        r + "fill -4 " + (y + 1) + " -2 -3 " + (y + 1) + " 1 raft:crop_plot",
                        r + "fill -4 " + (y + 2) + " -2 -3 " + (y + 2) + " 1 minecraft:wheat[age=7]",
                        r + "setblock -4 " + (y + 1) + " 2 raft:scarecrow",
                        // kitchen on the right
                        r + "setblock 3 " + (y + 1) + " -1 raft:water_purifier",
                        r + "setblock 3 " + (y + 1) + " 1 raft:simple_grill",
                        r + "setblock 4 " + (y + 1) + " -3 raft:coconut_lantern",
                        r + "setblock -4 " + (y + 1) + " -4 raft:coconut_lantern",
                        r + "setblock 2 " + (y + 1) + " -3 raft:rope_coil",
                        r + "setblock 0 " + (y + 1) + " -2 raft:ship_wheel",
                        r + "summon raft:shark -3 " + (y - 1) + " -9",
                        r + "summon raft:shark 4 " + (y - 1) + " -10",
                        r + "summon raft:shark -7 " + (y - 1) + " -3",
                        r + "tp @p 0.5 " + (y + 1) + " 3.5 165 12",
                        "item replace entity @p weapon.mainhand with raft:plastic_hook", "item replace entity @p weapon.offhand with air");
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("raft", 75, () -> cmd("execute as @p at @p run tp @p ~0.01 ~ ~-0.025"));
            }
            case "shark" -> {
                // under water next to the raft: Bruce swims straight at the camera
                cmds("execute in raft:raftdim run tp @p 0 120 0");
                ctx.waitTicks(60);
                int y = ctx.computeOnClient(mc -> mc.level.getSeaLevel());
                String r = "execute in raft:raftdim run ";
                cmds(r + "fill -5 " + y + " -6 5 " + y + " 5 raft:raft_foundation",
                        r + "fill -6 " + (y - 12) + " -30 6 " + (y - 1) + " -7 minecraft:water",
                        "effect give @p minecraft:night_vision 999 0 true", "effect give @p minecraft:water_breathing 999 0 true",
                        "item replace entity @p weapon.mainhand with raft:plastic_hook",
                        r + "summon raft:shark 0.5 " + (y - 4) + " -19 {NoAI:1b,NoGravity:1b,Rotation:[0f,0f]}",
                        r + "tp @p 0.5 " + (y - 4) + " -11 180 -4");
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("shark", 60, () -> cmd("execute in raft:raftdim as @e[type=raft:shark,limit=1,sort=nearest] at @s run tp @s ~ ~ ~0.05"));
                cmd("effect clear @p");
            }
            case "nether" -> {
                cmds("execute in minecraft:the_nether run tp @p 0 80 0");
                ctx.waitTicks(40);
                hands("air");
                spreadIn("minecraft:the_nether", "betternether:nether_jungle");
                openYaw(6);
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("nether", 60, () -> cmd("execute as @p at @p run tp @p ~ ~ ~ ~0.3 ~"));
            }
            case "end" -> {
                cmds("execute in minecraft:the_end run tp @p 1200 120 1200");
                ctx.waitTicks(40);
                hands("air");
                spreadIn("minecraft:the_end", "betterend:glowing_grasslands");
                vantage(10);
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("end", 60, () -> cmd("execute as @p at @p run tp @p ~ ~ ~ ~0.35 ~"));
            }
            case "magic" -> {
                // fire wizard: robes, staff, fireballs flying at a few monsters
                cmds("execute in minecraft:overworld run tp @p 40 200 40");
                findLand(FLAT, 2);
                cmds("execute as @p at @p run tp @p ~ ~ ~ 180 4", "item replace entity @p weapon.mainhand with wizards:staff_fire",
                        "item replace entity @p weapon.offhand with air",
                        "item replace entity @p armor.head with wizards:fire_robe_head", "item replace entity @p armor.chest with wizards:fire_robe_chest",
                        "item replace entity @p armor.legs with wizards:fire_robe_legs", "item replace entity @p armor.feet with wizards:fire_robe_feet");
                cmds("summon minecraft:zombie ^ ^ ^9 {NoAI:1b,Rotation:[0f,0f]}", "summon minecraft:zombie ^2 ^ ^10 {NoAI:1b,Rotation:[0f,0f]}",
                        "summon minecraft:skeleton ^-2 ^ ^10 {NoAI:1b,Rotation:[0f,0f]}");
                camera(CameraType.THIRD_PERSON_BACK);
                int[] t = {0};
                Runnable cast = () -> {
                    cmd("particle minecraft:flame ~ ~1 ~ 0.5 0.7 0.5 0.01 4");
                    if (t[0]++ % 9 == 2) {
                        cmd("summon minecraft:small_fireball ^-0.5 ^1.5 ^1.2 {Motion:[0.0,0.0,-0.9],acceleration_power:0.04}");
                        cmd("particle minecraft:lava ^-0.5 ^1.5 ^1 0.2 0.2 0.2 0 4");
                    }
                };
                if (STILLS_ONLY) {
                    stillOnly("magic", 160, cast);
                } else {
                    portrait();
                    settle(160);
                    frames("magic", 75, cast);
                    landscape();
                    settle(30);
                    still("magic");
                    portrait();
                }
                cmd("execute at @p run kill @e[type=!player,distance=..30]");
            }
            case "mutant" -> {
                cmds("execute in minecraft:overworld run tp @p 80 200 80");
                findLand(FLAT, 2);
                cmds("execute as @p at @p run tp @p ~ ~ ~ 180 -14", "fill ~-7 ~ ~-10 ~7 ~14 ~6 minecraft:air", "summon mutantmonsters:mutant_zombie ^ ^ ^5 {NoAI:1b,Rotation:[0f,0f]}",
                        "item replace entity @p weapon.mainhand with minecraft:netherite_sword");
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("mutant", 60, () -> cmd("execute as @p at @p run tp @p ~ ~ ~-0.03"));
                cmd("kill @e[type=mutantmonsters:mutant_zombie]");
            }
            case "kitchen" -> {
                // a little kitchen: stoves with pot and skillet, Cooking for Blockheads counters, crates, food on the island
                cmds("execute in minecraft:overworld run tp @p 120 200 120");
                findLand(FLAT, 2);
                cmds("execute as @p at @p run tp @p ~ ~ ~ 0 0", "fill ~-7 ~ ~-6 ~7 ~14 ~10 minecraft:air", "fill ~-4 ~ ~1 ~4 ~4 ~8 minecraft:air", "fill ~-4 ~-1 ~1 ~4 ~-1 ~7 minecraft:spruce_planks",
                        "fill ~-4 ~ ~7 ~4 ~2 ~7 minecraft:bricks", "fill ~-4 ~3 ~7 ~4 ~3 ~7 minecraft:spruce_slab",
                        "setblock ~-4 ~ ~6 cookingforblockheads:counter", "setblock ~-3 ~ ~6 cookingforblockheads:sink",
                        "setblock ~-2 ~ ~6 cookingforblockheads:counter", "setblock ~-2 ~1 ~6 farmersdelight:cutting_board",
                        "setblock ~-1 ~ ~6 farmersdelight:stove[lit=true]", "setblock ~-1 ~1 ~6 farmersdelight:cooking_pot",
                        "setblock ~0 ~ ~6 farmersdelight:stove[lit=true]", "setblock ~0 ~1 ~6 farmersdelight:skillet",
                        "setblock ~1 ~ ~6 cookingforblockheads:cooking_table", "setblock ~2 ~ ~6 cookingforblockheads:counter",
                        "setblock ~2 ~1 ~6 cookingforblockheads:toaster", "setblock ~3 ~ ~6 cookingforblockheads:counter",
                        "setblock ~3 ~1 ~6 cookingforblockheads:milk_jar", "setblock ~4 ~ ~6 cookingforblockheads:counter",
                        "fill ~-1 ~ ~3 ~1 ~ ~3 cookingforblockheads:counter", "setblock ~-1 ~1 ~3 farmersdelight:roast_chicken_block",
                        "setblock ~0 ~1 ~3 farmersdelight:honey_glazed_ham_block", "setblock ~1 ~1 ~3 farmersdelight:shepherds_pie_block",
                        "setblock ~-4 ~ ~2 farmersdelight:carrot_crate", "setblock ~-4 ~ ~3 farmersdelight:tomato_crate",
                        "setblock ~-4 ~1 ~2 farmersdelight:cabbage_crate", "setblock ~-4 ~ ~4 farmersdelight:onion_crate",
                        "setblock ~-3 ~ ~2 farmersdelight:rice_bale", "setblock ~-4 ~3 ~6 minecraft:lantern", "setblock ~4 ~3 ~6 minecraft:lantern",
                        "item replace entity @p weapon.mainhand with farmersdelight:iron_knife", "execute as @p at @p run tp @p ~3 ~ ~0.5 29 24");
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("kitchen", 45, () -> cmd("execute as @p at @p run tp @p ~ ~ ~ ~-0.15 ~"));
            }
            case "tech" -> {
                // Tech Reborn workshop: a row of machines with cables and solar panels on top, a quarry in front
                cmds("execute in minecraft:overworld run tp @p 160 200 160");
                findLand(FLAT, 2);
                cmds("execute as @p at @p run tp @p ~ ~ ~ 0 0", "fill ~-8 ~ ~-6 ~8 ~14 ~10 minecraft:air", "fill ~-5 ~ ~1 ~5 ~4 ~8 minecraft:air", "fill ~-5 ~-1 ~1 ~5 ~-1 ~7 minecraft:polished_andesite",
                        "fill ~-5 ~-1 ~4 ~5 ~-1 ~4 techreborn:refined_iron_storage_block",
                        "setblock ~-5 ~ ~6 techreborn:solid_fuel_generator", "setblock ~-4 ~ ~6 techreborn:iron_furnace",
                        "setblock ~-3 ~ ~6 techreborn:electric_furnace", "setblock ~-2 ~ ~6 techreborn:grinder",
                        "setblock ~-1 ~ ~6 techreborn:extractor", "setblock ~0 ~ ~6 techreborn:compressor",
                        "setblock ~1 ~ ~6 techreborn:alloy_smelter", "setblock ~2 ~ ~6 techreborn:industrial_centrifuge",
                        "setblock ~3 ~ ~6 techreborn:chemical_reactor", "setblock ~4 ~ ~6 techreborn:assembly_machine",
                        "setblock ~5 ~ ~6 techreborn:low_voltage_su", "fill ~-5 ~1 ~6 ~5 ~1 ~6 techreborn:basic_solar_panel",
                        "fill ~-5 ~ ~5 ~5 ~ ~5 techreborn:insulated_copper_cable", "setblock ~-3 ~ ~3 quarrymod:quarry",
                        "setblock ~5 ~ ~3 techreborn:medium_voltage_su", "setblock ~5 ~1 ~3 techreborn:wind_mill",
                        "item replace entity @p weapon.mainhand with techreborn:basic_drill", "execute as @p at @p run tp @p ~3 ~ ~0.5 29 24");
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("tech", 45, () -> cmd("execute as @p at @p run tp @p ~ ~ ~ ~-0.15 ~"));
            }
            case "castle" -> {
                // aerial view: the player stands on an invisible barrier high above, the camera pans slowly
                cmds("execute in minecraft:overworld run tp @p 400 200 -400");
                findLand(FLAT, 3);
                cmds("place structure ati_structures:catalonian_castle ~ ~ ~20");
                ctx.waitTicks(40);
                cmds("execute as @p at @p run tp @p ~-22 ~22 ~-10 -40 26", "execute as @p at @p run setblock ~ ~-1 ~ minecraft:barrier");
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("castle", 60, () -> cmd("execute as @p at @p run tp @p ~ ~ ~ ~0.3 ~"));
            }
            case "village" -> {
                // the nearest real village (with all the village mods), seen from above on a barrier, slow pan
                cmds("execute in minecraft:overworld run tp @p -400 200 400");
                ctx.waitTicks(20);
                Object vp = sp.getServer().computeOnServer(server -> server.overworld().findNearestMapStructure(
                        net.minecraft.tags.StructureTags.VILLAGE, server.getPlayerList().getPlayers().getFirst().blockPosition(), 100, false));
                if (!(vp instanceof net.minecraft.core.BlockPos bp)) {
                    PackTest.LOG.warn("[dctest] no village found");
                    break;
                }
                PackTest.LOG.info("[dctest] village at {}", bp);
                cmd("execute in minecraft:overworld run tp @p " + (bp.getX() - 16) + " 200 " + (bp.getZ() - 16));
                ctx.waitTicks(60);
                sp.getServer().runOnServer(server -> {
                    var p = server.getPlayerList().getPlayers().getFirst();
                    var top = p.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.blockPosition());
                    p.teleportTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
                });
                ctx.waitTicks(10);
                cmds("execute as @p at @p run tp @p ~ ~20 ~ -45 30", "execute as @p at @p run setblock ~ ~-1 ~ minecraft:barrier");
                camera(CameraType.THIRD_PERSON_BACK);
                shoot("village", 60, () -> cmd("execute as @p at @p run tp @p ~ ~ ~ ~-0.3 ~"));
            }
            case "duel" -> {
                // fire wizard against a mutant zombie: robes, staff, fireballs on their way
                cmds("execute in minecraft:overworld run tp @p 40 200 40");
                findLand(FLAT, 2);
                cmds("execute as @p at @p run tp @p ~ ~ ~ 180 2", "fill ~-8 ~ ~-14 ~8 ~14 ~2 minecraft:air",
                        "item replace entity @p weapon.mainhand with wizards:staff_fire", "item replace entity @p weapon.offhand with air",
                        "item replace entity @p armor.head with wizards:fire_robe_head", "item replace entity @p armor.chest with wizards:fire_robe_chest",
                        "item replace entity @p armor.legs with wizards:fire_robe_legs", "item replace entity @p armor.feet with wizards:fire_robe_feet");
                cmds("execute as @p at @p positioned ^1.5 ^ ^9 positioned over motion_blocking_no_leaves run summon mutantmonsters:mutant_zombie ~ ~ ~ {NoAI:1b,Rotation:[0f,0f]}",
                        "execute as @p at @p positioned ^-3 ^ ^7 positioned over motion_blocking_no_leaves run summon minecraft:zombie ~ ~ ~ {NoAI:1b,Rotation:[20f,0f]}",
                        "execute as @p at @p positioned ^4.5 ^ ^7.5 positioned over motion_blocking_no_leaves run summon minecraft:skeleton ~ ~ ~ {NoAI:1b,Rotation:[-25f,0f]}");
                camera(CameraType.THIRD_PERSON_BACK);
                int[] t = {0};
                Runnable cast = () -> {
                    cmd("particle minecraft:flame ~ ~1 ~ 0.5 0.7 0.5 0.01 4");
                    if (t[0]++ % 7 == 1) {
                        cmd("summon minecraft:small_fireball ^-0.5 ^1.5 ^1.2 {Motion:[0.0,0.0,-0.9],acceleration_power:0.04}");
                        cmd("particle minecraft:lava ^-0.5 ^1.5 ^1 0.2 0.2 0.2 0 4");
                    }
                };
                stillOnly("duel", 160, cast);
                cmd("execute at @p run kill @e[type=!player,distance=..30]");
            }
            case "pets" -> {
                // Tamacraft: six of the rare pets on a meadow in front of the player, facing the camera
                cmds("execute in minecraft:overworld run tp @p 240 200 240");
                findLand(FLAT, 2);
                cmds("execute as @p at @p run tp @p ~ ~ ~ 180 14", "fill ~-8 ~ ~-12 ~8 ~12 ~2 minecraft:air replace #minecraft:logs",
                        "fill ~-8 ~ ~-12 ~8 ~12 ~2 minecraft:air replace #minecraft:leaves");
                hands("air");
                String[][] pets = {{"jungle_dragon", "-3.2", "5.5"}, {"ember_pup", "-1.4", "3.6"}, {"frost_penguin", "0.9", "3.4"},
                        {"void_kitten", "2.6", "4.2"}, {"pebble_golem", "4.4", "6"}, {"hex_toad", "-0.4", "6.2"}};
                for (String[] pt : pets) {
                    cmd("execute as @p at @p positioned ^" + pt[1] + " ^ ^" + pt[2] + " positioned over motion_blocking_no_leaves run summon tamacraft:"
                            + pt[0] + " ~ ~ ~ {NoAI:1b,Rotation:[0f,0f]}");
                }
                camera(CameraType.THIRD_PERSON_BACK);
                stillOnly("pets", 900, null);
                cmd("execute at @p run kill @e[type=!player,distance=..30]");
            }
            case "petsfront" -> {
                // Tamacraft: the player looks into the camera, the pets stand in two rows at the player's right side
                // (screen left in the front view, so text can go on the right), about as far from the camera as the player
                cmds("execute in minecraft:overworld run tp @p 240 200 240");
                findLand(FLAT, 2);
                cmds("execute as @p at @p run tp @p ~ ~ ~ 180 -10", "fill ~-8 ~ ~-10 ~8 ~12 ~4 minecraft:air replace #minecraft:logs",
                        "fill ~-8 ~ ~-10 ~8 ~12 ~4 minecraft:air replace #minecraft:leaves");
                hands("air");
                String[][] pets = {{"frost_penguin", "-1.0", "0.4"}, {"void_kitten", "-1.9", "0.5"}, {"hex_toad", "-2.8", "0.4"},
                        {"ember_pup", "-1.5", "-0.4"}, {"pebble_golem", "-2.5", "-0.5"}, {"jungle_dragon", "-3.6", "-0.6"}};
                for (String[] pt : pets) {
                    cmd("execute as @p at @p positioned ^" + pt[1] + " ^ ^" + pt[2] + " positioned over motion_blocking_no_leaves run summon tamacraft:"
                            + pt[0] + " ~ ~ ~ {NoAI:1b,Rotation:[180f,0f]}");
                }
                camera(CameraType.THIRD_PERSON_FRONT);
                stillOnly("petsfront", 900, null);
                camera(CameraType.THIRD_PERSON_BACK);
                cmd("execute at @p run kill @e[type=!player,distance=..30]");
            }
            case "cal_vista" -> {
                // calibration (TikTok v3): a mountain view with a free camera that rises from the player's shoulder
                // and pulls back over the view; a second take at another render distance films the same spot
                if (calVista == null) {
                    cmds("execute in minecraft:overworld run tp @p 600 200 600");
                    hands("air");
                    for (String biome : List.of("terralith:alpine_highlands", "terralith:painted_mountains", "terralith:white_cliffs",
                            "terralith:yellowstone", "terralith:bryce_canyon", "minecraft:jagged_peaks", "minecraft:meadow")) {
                        if (findLand(List.of(biome), 30)) break;
                    }
                    peak(48);
                    vantage(8);
                    calVista = pose();
                } else {
                    pose(calVista);
                }
                camera(CameraType.THIRD_PERSON_BACK);
                portrait();
                settle(1800);
                FilmCam cam = FilmCam.around(calVista[3]).pos(0.7, 1.9, -1.8).pos(1.6, 4.0, -5.0).pos(2.4, 7.5, -10.0)
                        .look(0.3, 1.2, 10).look(0, -2, 30).look(0, -6, 48);
                frames(take, CAL_FRAMES, null, cam);
            }
            case "cal_walk" -> {
                // calibration: the player walks towards a camera that moves backwards in front of them (follow cam)
                cmds("execute in minecraft:overworld run tp @p 240 200 240");
                if (!findLand(List.of("minecraft:cherry_grove", "terralith:blooming_valley", "terralith:lavender_valley", "minecraft:flower_forest"), 3)) {
                    findLand(FLAT, 2);
                }
                openYaw(0);
                hands("air");
                ctx.runOnClient(mc -> mc.options.autoJump().set(true));
                double[] p = pose();
                camera(CameraType.THIRD_PERSON_BACK);
                portrait();
                settle(1800);
                FilmCam cam = FilmCam.around(p[3]).pos(-1.9, 1.1, 4.4).pos(-1.5, 1.3, 3.4).lookPlayer(1.15);
                ctx.getInput().holdKey(o -> o.keyUp);
                try {
                    frames(take, CAL_FRAMES, null, cam);
                } finally {
                    ctx.getInput().releaseKey(o -> o.keyUp);
                }
            }
            default -> {
                if (DcShots.SHOTS.contains(shot)) new DcShots(this, ctx, sp).shot(shot);
                else if (shot.startsWith("bc_")) new BcShots(this, ctx, sp).shot(shot);
                else PackTest.LOG.warn("[dctest] unknown shot {}", shot);
            }
        }
    }

    /** Frames of a calibration take (-Ddc.calframes, default 60 = 2 s). */
    static final int CAL_FRAMES = Integer.getInteger("dc.calframes", 60);
    private double[] calVista;

    /** The player's position and look {x, y, z, yaw, pitch} on the server. */
    double[] pose() {
        return sp.getServer().computeOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            return new double[]{p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()};
        });
    }

    /** Puts the player back at a pose from {@link #pose()} (same dimension). */
    void pose(double[] a) {
        sp.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            p.teleportTo((net.minecraft.server.level.ServerLevel) p.level(), a[0], a[1], a[2], java.util.Set.of(), (float) a[3], (float) a[4], true);
        });
        ctx.waitTicks(10);
    }

    /** Creative flight on or off, so the camera can hang in the air for aerial shots. */
    void fly(boolean on) {
        sp.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            p.getAbilities().flying = on;
            p.onUpdateAbilities();
        });
        ctx.waitTicks(2);
    }

    /** Main hand item (or air), empty off hand (the starter kit's shield hides the player). */
    void hands(String main) {
        cmds("item replace entity @p weapon.mainhand with " + main, "item replace entity @p weapon.offhand with air");
    }

    /** Turns the player towards the direction with the most free space at eye level (caves, the Nether). */
    void openYaw(float pitch) {
        sp.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            var level = (net.minecraft.server.level.ServerLevel) p.level();
            var o = p.blockPosition();
            float bestYaw = p.getYRot();
            int best = -1;
            for (int k = 0; k < 16; k++) {
                double a = Math.toRadians(k * 22.5);
                int free = 0;
                for (int r = 1; r <= 14; r++) {
                    var b = o.offset((int) Math.round(-Math.sin(a) * r), 1, (int) Math.round(Math.cos(a) * r));
                    if (level.getBlockState(b).isSolid() || level.getBlockState(b.above()).isSolid()) break;
                    free = r;
                }
                // the camera sits behind the player: it needs room there too
                double back = Math.toRadians(k * 22.5 + 180);
                int behind = 0;
                for (int r = 1; r <= 4; r++) {
                    var b = o.offset((int) Math.round(-Math.sin(back) * r), 1, (int) Math.round(Math.cos(back) * r));
                    if (level.getBlockState(b).isSolid()) break;
                    behind = r;
                }
                int score = free + 3 * behind;
                if (score > best) {
                    best = score;
                    bestYaw = k * 22.5f;
                }
            }
            p.teleportTo(level, p.getX(), p.getY(), p.getZ(), java.util.Set.of(), bestYaw, pitch, true);
        });
        ctx.waitTicks(10);
    }

    /** Moves the player to the highest dry point within {@code radius} blocks (generator heights, overworld). */
    void peak(int radius) {
        Object pos = sp.getServer().computeOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            var level = server.overworld();
            var gen = level.getChunkSource().getGenerator();
            var rs = level.getChunkSource().randomState();
            net.minecraft.core.BlockPos best = null;
            for (int dx = -radius; dx <= radius; dx += 4) {
                for (int dz = -radius; dz <= radius; dz += 4) {
                    int x = p.getBlockX() + dx, z = p.getBlockZ() + dz;
                    int h = gen.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, rs);
                    if (h != gen.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, level, rs)) continue;
                    if (best == null || h > best.getY()) best = new net.minecraft.core.BlockPos(x, h, z);
                }
            }
            return best;
        });
        if (pos instanceof net.minecraft.core.BlockPos bp) {
            PackTest.LOG.info("[dctest] peak at {}", bp);
            cmd("execute in minecraft:overworld run tp @p " + bp.getX() + " " + (bp.getY() + 10) + " " + bp.getZ());
            ctx.waitTicks(40);
            sp.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                var top = p.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.blockPosition());
                p.teleportTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
            });
            ctx.waitTicks(20);
        }
    }

    /** Puts the player on the highest spot within 4 blocks, facing the most open direction (overworld / end). */
    void vantage(float pitch) {
        sp.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            var level = (net.minecraft.server.level.ServerLevel) p.level();
            var hm = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            net.minecraft.core.BlockPos best = null;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    var top = level.getHeightmapPos(hm, p.blockPosition().offset(dx, 0, dz));
                    if (top.getY() > level.getMinY() + 2 && (best == null || top.getY() > best.getY())) best = top;
                }
            }
            if (best == null) return;
            float bestYaw = p.getYRot();
            int bestScore = Integer.MAX_VALUE;
            for (int k = 0; k < 16; k++) {
                double a = Math.toRadians(k * 22.5);
                int score = 0;
                for (int r = 3; r <= 24; r += 3) {
                    int x = best.getX() + (int) Math.round(-Math.sin(a) * r), z = best.getZ() + (int) Math.round(Math.cos(a) * r);
                    int h = level.getHeight(hm, x, z);
                    score = Math.max(score, h <= level.getMinY() + 2 ? 6 : h - best.getY());     // void: a little worse than flat land
                }
                if (score < bestScore) {
                    bestScore = score;
                    bestYaw = k * 22.5f;
                }
            }
            p.teleportTo(level, best.getX() + 0.5, best.getY(), best.getZ() + 0.5, java.util.Set.of(), bestYaw, pitch, true);
        });
        ctx.waitTicks(10);
    }

    static final List<String> FLAT = List.of("minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "terralith:steppe",
            "terralith:shrubland", "terralith:valley_clearing", "terralith:blooming_valley", "terralith:lavender_valley", "minecraft:savanna",
            "minecraft:forest", "minecraft:birch_forest");

    /**
     * Searches the overworld around the player (rings every 40 blocks up to 2400) for dry land in one of the biomes whose
     * surroundings (8 blocks around) are no more than {@code flat} blocks higher or lower, using the generator's base
     * heights (no chunks are generated while searching), then teleports the player onto the real surface there.
     */
    boolean findLand(List<String> biomes, int flat) {
        Object pos = sp.getServer().computeOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            var level = server.overworld();
            var gen = level.getChunkSource().getGenerator();
            var rs = level.getChunkSource().randomState();
            var surfT = net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG;
            var floorT = net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG;
            var keys = biomes.stream().map(b -> net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                    net.minecraft.resources.Identifier.parse(b))).toList();
            int ox = p.getBlockX(), oz = p.getBlockZ(), sea = gen.getSeaLevel();
            for (int r = 0; r <= 2400; r += 40) {
                int n = Math.max(1, (int) (2 * Math.PI * r / 40));
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n;
                    int x = ox + (int) Math.round(Math.cos(a) * r), z = oz + (int) Math.round(Math.sin(a) * r);
                    int surf = gen.getBaseHeight(x, z, surfT, level, rs);
                    if (surf <= sea + 1 || surf != gen.getBaseHeight(x, z, floorT, level, rs)) continue;
                    var biome = level.getUncachedNoiseBiome(net.minecraft.core.QuartPos.fromBlock(x), net.minecraft.core.QuartPos.fromBlock(surf),
                            net.minecraft.core.QuartPos.fromBlock(z));
                    if (keys.stream().noneMatch(biome::is)) continue;
                    boolean ok = true;
                    for (int[] d : new int[][] {{8, 0}, {-8, 0}, {0, 8}, {0, -8}, {8, 8}, {-8, -8}, {8, -8}, {-8, 8}}) {
                        int h = gen.getBaseHeight(x + d[0], z + d[1], surfT, level, rs);
                        if (Math.abs(h - surf) > flat || h != gen.getBaseHeight(x + d[0], z + d[1], floorT, level, rs)) {
                            ok = false;
                            break;
                        }
                    }
                    if (ok) return new net.minecraft.core.BlockPos(x, surf, z);
                }
            }
            return null;
        });
        if (!(pos instanceof net.minecraft.core.BlockPos bp)) {
            PackTest.LOG.warn("[dctest] no dry land in {}", biomes);
            return false;
        }
        PackTest.LOG.info("[dctest] land at {} ({})", bp, biomes.size() == 1 ? biomes.getFirst() : "flat");
        cmd("execute in minecraft:overworld run tp @p " + bp.getX() + " " + (bp.getY() + 20) + " " + bp.getZ());
        ctx.waitTicks(40);
        sp.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            var top = p.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.blockPosition());
            p.teleportTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
        });
        ctx.waitTicks(20);
        return true;
    }

    /** Moves the player to the nearest biome and onto its surface (overworld). */
    void spread(String biome) {
        spreadIn("minecraft:overworld", biome);
    }

    boolean spreadIn(String dim, String biome) {
        // locate the biome from where the player is, then teleport onto the ground there
        Object pos = sp.getServer().computeOnServer(server -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            var level = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(dim)));
            if (level == null) return null;
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, net.minecraft.resources.Identifier.parse(biome));
            var found = level.findClosestBiome3d(h -> h.is(key), p.blockPosition(), 6400, 32, 64);
            return found == null ? null : found.getFirst();
        });
        if (pos instanceof net.minecraft.core.BlockPos bp) {
            cmd("execute in " + dim + " run tp @p " + bp.getX() + " 200 " + bp.getZ());
            ctx.waitTicks(40);
            cmd("execute in " + dim + " as @p at @p run tp @p ~ ~ ~");
            sp.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                var level = p.level();
                var top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.blockPosition());
                if (dim.equals("minecraft:the_nether")) {
                    // nether: find an air pocket above solid ground under the roof
                    int x = p.getBlockX(), z = p.getBlockZ();
                    for (int y = 100; y > 32; y--) {
                        var b = new net.minecraft.core.BlockPos(x, y, z);
                        if (level.getBlockState(b).isAir() && level.getBlockState(b.above()).isAir() && level.getBlockState(b.below()).isSolid()) {
                            top = b;
                            break;
                        }
                    }
                }
                p.teleportTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
            });
        } else {
            PackTest.LOG.warn("[dctest] biome {} not found", biome);
            return false;
        }
        ctx.waitTicks(20);
        return true;
    }
}
