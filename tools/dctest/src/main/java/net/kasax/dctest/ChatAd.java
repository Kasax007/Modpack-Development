package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.timers.TimerQueue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * The chat message of the Dreamcraft community server (data pack tools/community-server/dreamcraft-server-ads,
 * 16.12.2026): a new singleplayer world gets the data pack in its datapacks folder, and then
 * <ol>
 *   <li>/reload finds and enables it, and its load function starts one 45 minute timer (54000 ticks),</li>
 *   <li>/function shows the message: the text, the code, a click anywhere opens the BisectHosting link (the same code
 *       path as a click in the chat: Minecraft's "open this link?" screen with the URL), the hover text,</li>
 *   <li>when the timer runs out, the message comes again on its own and the next 45 minute timer starts. The test
 *       brings the timer forward to 40 ticks: a {@code /tick sprint} over 54000 ticks ran at about 6 ticks per second
 *       with the whole pack loaded (16.12.2026) and would take two and a half hours.</li>
 * </ol>
 * Run: {@code ./dcrun.sh chatad -Pscene=chatad -Pdatapack=DIR}. Log lines "[chatad] CHECK ... PASS|FAIL" and
 * "[chatad] RESULT".
 */
final class ChatAd {
    static final String URL = "https://www.bisecthosting.com/modredirect.php?pid=597&configoption%5B2553%5D=25893"
            + "&configoption%5B29%5D=27187&source=mod&aid=4395";
    static final String TEXT = "[Dreamcraft] Want your own server? Use my code KASAX007 for 25% off your first month! "
            + "[Get your server]";
    static final String FN = "dreamcraft_ads:announce";
    static final long PERIOD = 54000;
    /** The Discord invitation (20.12.2026): every 45 minutes too, the first one half way between two ads. */
    static final String DURL = "https://discord.com/invite/zuZVtVvJaY";
    static final String DTEXT = "[Dreamcraft] Join our Discord for news, help and other players! [Join the Discord]";
    static final String DFN = "dreamcraft_ads:discord";
    static final long HALF = 27000;
    static final List<Component> GOT = new CopyOnWriteArrayList<>();
    static final List<Component> GOT_D = new CopyOnWriteArrayList<>();
    static final List<String> CHECKS = new ArrayList<>();

    static void log(String f, Object... a) { PackTest.LOG.info("[chatad] " + f, a); }

    static void check(String name, boolean ok, String details) {
        CHECKS.add((ok ? "PASS " : "FAIL ") + name);
        log("CHECK {} {}: {}", name, ok ? "PASS" : "FAIL", details);
    }

    /** The timers named FN as (trigger time - game time), in queue order. */
    static List<Long> timers(MinecraftServer server) {
        return timersOf(server, FN);
    }

    /** The timers named fn as (trigger time - game time), in queue order. */
    static List<Long> timersOf(MinecraftServer server, String fn) {
        List<Long> out = new ArrayList<>();
        try {
            Field f = TimerQueue.class.getDeclaredField("queue");
            f.setAccessible(true);
            long now = server.overworld().getGameTime();
            for (Object o : (Iterable<?>) f.get(server.getScheduledEvents())) {
                TimerQueue.Event<?> e = (TimerQueue.Event<?>) o;
                if (e.id().equals(fn)) out.add(e.triggerTime() - now);
            }
        } catch (ReflectiveOperationException e) {
            log("reading the timers failed: {}", e.toString());
        }
        return out;
    }

    static void copyDir(Path from, Path to) throws IOException {
        try (Stream<Path> s = Files.walk(from)) {
            for (Path p : s.toList()) {
                Path t = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(t);
                else Files.copy(p, t);
            }
        }
    }

    static void run(ClientGameTestContext ctx) {
        Path pack = Path.of(System.getProperty("dc.datapack", "")).toAbsolutePath();
        String id = "file/" + pack.getFileName();
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay && msg.getString().contains("KASAX007")) GOT.add(msg);
            if (!overlay && msg.getString().contains("Join our Discord")) GOT_D.add(msg);
        });
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(4);
            mc.options.simulationDistance().set(5);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            s.setAllowCommands(true);
            s.setDifficulty(Difficulty.PEACEFUL);
        }).create()) {
            for (int i = 0; i < 60; i++) {
                ctx.waitTicks(20);
                if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
            }
            TestServerContext srv = sp.getServer();
            String copied = srv.computeOnServer(server -> {
                try {
                    Path to = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(pack.getFileName().toString());
                    copyDir(pack, to);
                    return to.toString();
                } catch (IOException e) {
                    return "copy failed: " + e;
                }
            });
            log("data pack copied to {}", copied);
            srv.runCommand("reload");
            ctx.waitTicks(100);

            // 1. found, enabled, both functions there, one timer of 54000 ticks
            List<String> selected = srv.computeOnServer(s -> new ArrayList<>(s.getPackRepository().getSelectedIds()));
            check("the data pack is found and enabled by /reload", selected.contains(id), id + " in " + selected.size() + " enabled packs");
            boolean fns = srv.computeOnServer(s -> s.getFunctions().get(Identifier.parse(FN)).isPresent()
                    && s.getFunctions().get(Identifier.parse("dreamcraft_ads:load")).isPresent());
            check("both functions load (no parse errors)", fns, FN + ", dreamcraft_ads:load");
            List<Long> t0 = srv.computeOnServer(ChatAd::timers);
            check("loading starts one 45 minute timer", t0.size() == 1 && t0.get(0) > PERIOD - 200 && t0.get(0) <= PERIOD,
                    "ticks left " + t0);
            check("no message right after loading", GOT.isEmpty(), GOT.size() + " messages");
            List<Long> d0 = srv.computeOnServer(s -> timersOf(s, DFN));
            check("loading also starts one Discord timer, half way (22.5 minutes)", d0.size() == 1 && d0.get(0) > HALF - 200 && d0.get(0) <= HALF,
                    "ticks left " + d0);
            check("no Discord invitation right after loading", GOT_D.isEmpty(), GOT_D.size() + " messages");

            // 2. the message itself
            srv.runCommand("function " + FN);
            ctx.waitTicks(20);
            check("the message arrives in the chat", GOT.size() == 1, GOT.size() + " messages");
            if (!GOT.isEmpty()) {
                Component msg = GOT.get(0);
                check("the text", msg.getString().equals(TEXT), "\"" + msg.getString() + "\"");
                List<String> urls = new ArrayList<>();
                List<String> hovers = new ArrayList<>();
                ClickEvent[] first = new ClickEvent[1];
                msg.visit((Style style, String text) -> {
                    if (!text.isEmpty()) {
                        if (first[0] == null) first[0] = style.getClickEvent();
                        urls.add(style.getClickEvent() instanceof ClickEvent.OpenUrl(java.net.URI u) ? u.toString() : "none");
                        hovers.add(style.getHoverEvent() instanceof HoverEvent.ShowText(Component v) ? v.getString() : "none");
                    }
                    return Optional.empty();
                }, Style.EMPTY);
                check("a click anywhere on the message opens the BisectHosting link",
                        !urls.isEmpty() && urls.stream().allMatch(URL::equals), urls.size() + " parts, links " + urls.stream().distinct().toList());
                check("the hover text names the pack and the code", !hovers.isEmpty() && hovers.stream().allMatch(h ->
                        h.contains("Dreamcraft 26.3 preinstalled") && h.contains("KASAX007") && h.contains("25% off")),
                        hovers.stream().distinct().toList().toString());
                ctx.takeScreenshot("chatad_message");
                // the click: the code path of a click in the chat screen, which shows Minecraft's link prompt
                String shown = ctx.computeOnClient(mc -> {
                    ChatScreen chat = new ChatScreen("", false);
                    mc.gui.setScreen(chat);
                    try {
                        ClickEvent ev = first[0];   // the resolved click event of the first visible part
                        Method m = Screen.class.getDeclaredMethod("defaultHandleGameClickEvent", ClickEvent.class, Minecraft.class, Screen.class);
                        m.setAccessible(true);
                        m.invoke(null, ev, mc, chat);
                    } catch (ReflectiveOperationException e) {
                        return "click failed: " + e;
                    }
                    Screen now = mc.gui.screen();
                    return now == null ? "no screen" : now.getClass().getSimpleName() + ": " + now.getNarrationMessage().getString();
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("chatad_click");
                check("the click shows Minecraft's prompt to open exactly this link", shown.startsWith("ConfirmLinkScreen") && shown.contains(URL), shown);
                ctx.setScreen(() -> null);
            }
            List<Long> t1 = srv.computeOnServer(ChatAd::timers);
            check("the message starts the next timer, still only one", t1.size() == 1 && t1.get(0) > PERIOD - 40 && t1.get(0) <= PERIOD,
                    "ticks left " + t1);

            // 3. on its own when the timer runs out (brought forward to 40 ticks, see above)
            srv.runCommand("schedule function " + FN + " 40t replace");
            ctx.waitTicks(2);
            log("timer brought forward: ticks left {}", srv.computeOnServer(ChatAd::timers));
            for (int i = 0; i < 60 && GOT.size() < 2; i++) ctx.waitTicks(10);
            check("when the timer runs out, the message comes again on its own", GOT.size() == 2, GOT.size() + " messages");
            List<Long> t2 = srv.computeOnServer(ChatAd::timers);
            check("and starts the next 45 minute timer, still only one", t2.size() == 1 && t2.get(0) > PERIOD - 200 && t2.get(0) <= PERIOD,
                    "ticks left " + t2);
            int sent = srv.computeOnServer(s -> {
                var board = s.getScoreboard();
                var obj = board.getObjective("dreamcraft_ads");
                if (obj == null) return -1;
                var info = board.getPlayerScoreInfo(net.minecraft.world.scores.ScoreHolder.forNameOnly("#sent"), obj);
                return info == null ? 0 : info.value();
            });
            check("the counter for the console (#sent) counts both messages", sent == 2, "#sent = " + sent);
            ctx.takeScreenshot("chatad_again");

            // 4. the Discord invitation
            srv.runCommand("function " + DFN);
            ctx.waitTicks(20);
            check("the Discord invitation arrives in the chat", GOT_D.size() == 1, GOT_D.size() + " messages");
            if (!GOT_D.isEmpty()) {
                Component msg = GOT_D.get(0);
                check("the Discord text", msg.getString().equals(DTEXT), "\"" + msg.getString() + "\"");
                List<String> urls = new ArrayList<>();
                List<String> hovers = new ArrayList<>();
                ClickEvent[] first = new ClickEvent[1];
                msg.visit((Style style, String text) -> {
                    if (!text.isEmpty()) {
                        if (first[0] == null) first[0] = style.getClickEvent();
                        urls.add(style.getClickEvent() instanceof ClickEvent.OpenUrl(java.net.URI u) ? u.toString() : "none");
                        hovers.add(style.getHoverEvent() instanceof HoverEvent.ShowText(Component v) ? v.getString() : "none");
                    }
                    return Optional.empty();
                }, Style.EMPTY);
                check("a click anywhere on it opens the Discord invite", !urls.isEmpty() && urls.stream().allMatch(DURL::equals),
                        urls.size() + " parts, links " + urls.stream().distinct().toList());
                check("the hover text names the Discord", !hovers.isEmpty() && hovers.stream().allMatch(h -> h.contains("Kasax Lounge")),
                        hovers.stream().distinct().toList().toString());
                ctx.takeScreenshot("chatad_discord");
                String shown = ctx.computeOnClient(mc -> {
                    ChatScreen chat = new ChatScreen("", false);
                    mc.gui.setScreen(chat);
                    try {
                        Method m = Screen.class.getDeclaredMethod("defaultHandleGameClickEvent", ClickEvent.class, Minecraft.class, Screen.class);
                        m.setAccessible(true);
                        m.invoke(null, first[0], mc, chat);
                    } catch (ReflectiveOperationException e) {
                        return "click failed: " + e;
                    }
                    Screen now = mc.gui.screen();
                    return now == null ? "no screen" : now.getClass().getSimpleName() + ": " + now.getNarrationMessage().getString();
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("chatad_discord_click");
                check("the click shows Minecraft's prompt to open exactly the invite", shown.startsWith("ConfirmLinkScreen") && shown.contains(DURL), shown);
                ctx.setScreen(() -> null);
            }
            List<Long> d1 = srv.computeOnServer(s -> timersOf(s, DFN));
            check("the invitation starts its next 45 minute timer, still only one", d1.size() == 1 && d1.get(0) > PERIOD - 40 && d1.get(0) <= PERIOD,
                    "ticks left " + d1);
            List<Long> adTimers = srv.computeOnServer(s -> timersOf(s, FN));
            check("the server ad keeps its own single timer", adTimers.size() == 1, "ticks left " + adTimers);
            int invites = srv.computeOnServer(s -> {
                var board = s.getScoreboard();
                var obj = board.getObjective("dreamcraft_ads");
                if (obj == null) return -1;
                var info = board.getPlayerScoreInfo(net.minecraft.world.scores.ScoreHolder.forNameOnly("#discord"), obj);
                return info == null ? 0 : info.value();
            });
            check("the counter for the console (#discord) counts the invitation", invites == 1, "#discord = " + invites);
        }
        long failed = CHECKS.stream().filter(c -> c.startsWith("FAIL")).count();
        log("RESULT {} {}/{} failed: {}", failed == 0 ? "PASS" : "FAIL", CHECKS.size() - failed, CHECKS.size(),
                CHECKS.stream().filter(c -> c.startsWith("FAIL")).map(c -> c.substring(5)).toList());
    }
}
