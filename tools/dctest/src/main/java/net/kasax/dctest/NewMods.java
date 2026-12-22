package net.kasax.dctest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.Difficulty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

/**
 * Feature test of mods new in a release (-Pscene=newmods -Pplan=FILE). FILE is a JSON plan made by
 * Archive/dreamcraft/major tools: "setup" (console commands) and "tests" ({mod, steps}). A step is one of
 * c (console command, level 4), p (command typed by the player), w (ticks), shot (screenshot name), tp ([x,y,z,yaw,pitch]),
 * use / attack (presses), sneak (ticks held), jump, inv (opens the inventory), esc (closes the screen), key (key code),
 * screen (regex the class of the open screen must match), modcfg (opens a mod's settings screen through Mod Menu). c and p take "expect" (regex over the answer lines) and
 * "name"; every expectation becomes a [newmods] CHECK line. Ends with [newmods] RESULT.
 */
public class NewMods {
    static final List<String> CHAT = new CopyOnWriteArrayList<>();
    static final List<String> CONSOLE = new CopyOnWriteArrayList<>();
    static final List<String> CHECKS = new ArrayList<>();
    static String mod = "";

    static void log(String f, Object... a) { PackTest.LOG.info("[newmods] " + f, a); }

    static void check(String name, boolean ok, String details) {
        CHECKS.add((ok ? "PASS " : "FAIL ") + mod + ": " + name);
        log("CHECK {}: {} {}: {}", mod, name, ok ? "PASS" : "FAIL", details);
    }

    static List<String> console(ClientGameTestContext ctx, TestServerContext srv, String command, int ticks) {
        if (srv == null) return player(ctx, command, ticks);   // -Pserver: the test player (an operator there) types it
        int n = CONSOLE.size();
        srv.runOnServer(s -> {
            net.minecraft.commands.CommandSource sink = new net.minecraft.commands.CommandSource() {
                @Override public void sendSystemMessage(net.minecraft.network.chat.Component c) { CONSOLE.add(c.getString()); }
                @Override public boolean acceptsSuccess() { return true; }
                @Override public boolean acceptsFailure() { return true; }
                @Override public boolean shouldInformAdmins() { return false; }
            };
            try {
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSource(sink), command);
            } catch (Throwable t) {
                CONSOLE.add("EXCEPTION " + t);
            }
        });
        ctx.waitTicks(ticks);
        List<String> got = new ArrayList<>(CONSOLE.subList(n, CONSOLE.size()));
        log("console> {} -> {}", command, got);
        return got;
    }

    static List<String> player(ClientGameTestContext ctx, String c, int ticks) {
        int n = CHAT.size();
        ctx.runOnClient(mc -> mc.player.connection.sendCommand(c));
        ctx.waitTicks(ticks);
        List<String> got = new ArrayList<>(CHAT.subList(n, CHAT.size()));
        log("player> /{} -> {}", c, got);
        return got;
    }

    static String slug(String s) { return s.toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", ""); }

    static void expect(JsonObject st, String what, List<String> got) {
        if (!st.has("expect")) return;
        Pattern p = Pattern.compile(st.get("expect").getAsString(), Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        String all = String.join(" | ", got);
        boolean ok = p.matcher(all).find();
        if (st.has("not") && st.get("not").getAsBoolean()) ok = !ok;
        check(st.has("name") ? st.get("name").getAsString() : what, ok, all.length() > 300 ? all.substring(0, 300) + "…" : all);
    }

    static net.minecraft.client.KeyMapping mapping(net.minecraft.client.Options o, String name) {
        for (net.minecraft.client.KeyMapping k : o.keyMappings) if (k.getName().equals(name)) return k;
        return null;
    }

    static void step(ClientGameTestContext ctx, TestServerContext srv, JsonObject st) {
        int ticks = st.has("t") ? st.get("t").getAsInt() : 10;
        if (st.has("c")) {
            String c = st.get("c").getAsString();
            expect(st, c, console(ctx, srv, c, ticks));
        } else if (st.has("p")) {
            String c = st.get("p").getAsString();
            expect(st, "/" + c, player(ctx, c, ticks));
        } else if (st.has("w")) {
            ctx.waitTicks(st.get("w").getAsInt());
        } else if (st.has("shot")) {
            ctx.waitTicks(2);
            ctx.takeScreenshot("nm_" + slug(mod) + "_" + st.get("shot").getAsString());
        } else if (st.has("tp")) {
            JsonArray a = st.getAsJsonArray("tp");
            String c = "tp @p " + a.get(0).getAsDouble() + " " + a.get(1).getAsDouble() + " " + a.get(2).getAsDouble()
                    + (a.size() > 3 ? " " + a.get(3).getAsDouble() + " " + a.get(4).getAsDouble() : "");
            console(ctx, srv, c, ticks);
        } else if (st.has("use")) {
            for (int i = 0; i < st.get("use").getAsInt(); i++) { ctx.getInput().pressKey(o -> o.keyUse); ctx.waitTicks(ticks); }
        } else if (st.has("attack")) {
            ctx.getInput().holdKey(o -> o.keyAttack);
            ctx.waitTicks(st.get("attack").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyAttack);
        } else if (st.has("sneak")) {
            ctx.getInput().holdKey(o -> o.keyShift);
            ctx.waitTicks(st.get("sneak").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyShift);
            ctx.waitTicks(5);
        } else if (st.has("sneakattack")) {
            // vein miners: sneak while breaking a block (attack held for N ticks), then let go of both
            ctx.getInput().holdKey(o -> o.keyShift);
            ctx.waitTicks(3);
            ctx.getInput().holdKey(o -> o.keyAttack);
            ctx.waitTicks(st.get("sneakattack").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyAttack);
            ctx.waitTicks(3);
            ctx.getInput().releaseKey(o -> o.keyShift);
            ctx.waitTicks(ticks);
        } else if (st.has("keyattack")) {
            // a mod's own hold key: the key mapping of that name is held while a block is broken (attack held "for" N ticks)
            String name = st.get("keyattack").getAsString();
            boolean there = ctx.computeOnClient(mc -> mapping(mc.options, name) != null);
            if (!there) { check("key mapping " + name, false, "not in the Controls"); return; }
            ctx.getInput().holdKey(o -> mapping(o, name));
            ctx.waitTicks(3);
            ctx.getInput().holdKey(o -> o.keyAttack);
            ctx.waitTicks(st.get("for").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyAttack);
            ctx.waitTicks(3);
            ctx.getInput().releaseKey(o -> mapping(o, name));
            ctx.waitTicks(ticks);
        } else if (st.has("bindkey")) {
            // like the Controls screen: "bindkey" is the key mapping's name, "to" the key's name ("key.keyboard.semicolon")
            String name = st.get("bindkey").getAsString();
            String now = ctx.computeOnClient(mc -> {
                net.minecraft.client.KeyMapping k = mapping(mc.options, name);
                if (k == null) return "missing";
                if (st.has("to")) {
                    k.setKey(InputConstants.getKey(st.get("to").getAsString()));
                    net.minecraft.client.KeyMapping.resetMapping();
                    mc.options.save();
                }
                return k.saveString() + " | " + k.getCategory().label().getString() + " | "
                        + net.minecraft.network.chat.Component.translatable(k.getName()).getString();
            });
            ctx.waitTicks(ticks);
            expect(st, "key " + name, List.of(now));
            log("key {} -> {}", name, now);
        } else if (st.has("keyname")) {
            // a key by its InputConstants name (26.3 runs on SDL, so the numbers are not GLFW's): "KEY_M"
            String name = st.get("keyname").getAsString();
            try {
                ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.class.getField(name).getInt(null));
            } catch (ReflectiveOperationException e) {
                check("key " + name + " exists", false, e.toString());
            }
            ctx.waitTicks(ticks);
        } else if (st.has("sneakuse")) {
            ctx.getInput().holdKey(o -> o.keyShift);
            ctx.waitTicks(3);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(3);
            ctx.getInput().releaseKey(o -> o.keyShift);
            ctx.waitTicks(ticks);
        } else if (st.has("holdjump")) {
            ctx.getInput().holdKey(o -> o.keyJump);
            ctx.waitTicks(st.get("holdjump").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyJump);
            ctx.waitTicks(ticks);
        } else if (st.has("jump")) {
            ctx.getInput().pressKey(o -> o.keyJump);
            ctx.waitTicks(ticks);
        } else if (st.has("call")) {
            // "pkg.Class#method": a static method without arguments, run on the client (e.g. a mod's own "open" for its screen)
            String[] cm = st.get("call").getAsString().split("#");
            String[] res = {"ok"};
            ctx.runOnClient(mc -> {
                try {
                    Class.forName(cm[0]).getMethod(cm[1]).invoke(null);
                } catch (Throwable e) {
                    res[0] = "error " + e;
                }
            });
            ctx.waitTicks(ticks);
            log("call {} -> {}", st.get("call").getAsString(), res[0]);
        } else if (st.has("locatetp")) {
            // "biome ID" or "structure ID": locate it and put the player there, "up" blocks over the ground
            String what = st.get("locatetp").getAsString();
            List<String> got = console(ctx, srv, "locate " + what, ticks);
            java.util.regex.Matcher m = Pattern.compile("\\[(-?\\d+), (?:~|-?\\d+), (-?\\d+)\\]").matcher(String.join(" ", got));
            boolean ok = m.find();
            check(st.has("name") ? st.get("name").getAsString() : what + " is found", ok, String.join(" | ", got));
            if (ok) {
                int up = st.has("up") ? st.get("up").getAsInt() : 15;
                console(ctx, srv, "tp @p " + m.group(1) + " 250 " + m.group(2), 60);
                console(ctx, srv, "execute as @p at @s positioned over motion_blocking run tp @s ~ ~" + up + " ~ 45 35", 100);
            }
        } else if (st.has("fwdjump")) {
            // forward and jump held together (running at an obstacle)
            ctx.getInput().holdKey(o -> o.keyUp);
            ctx.getInput().holdKey(o -> o.keyJump);
            ctx.waitTicks(st.get("fwdjump").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyJump);
            ctx.getInput().releaseKey(o -> o.keyUp);
            ctx.waitTicks(ticks);
        } else if (st.has("forward")) {
            ctx.getInput().holdKey(o -> o.keyUp);
            ctx.waitTicks(st.get("forward").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyUp);
        } else if (st.has("inv")) {
            ctx.getInput().pressKey(o -> o.keyInventory);
            ctx.waitTicks(ticks);
        } else if (st.has("book")) {
            // the quest book: the chapters of "book" at every GUI scale of "scales", then single quests of "open" (hex ids)
            try {
                Class<?> sc = Class.forName("net.kasax.questsicons.client.gui.QuestBookScreen");
                console(ctx, srv, "quests complete 69EBF5E4D7E44EE2 @a", 20);
                ctx.getInput().pressKey(InputConstants.KEY_J);
                ctx.waitTicks(30);
                List<String> want = List.of(st.get("book").getAsString().split(","));
                List<String> names = ctx.computeOnClient(mc -> PackTest.chapterNames());
                for (String w : want) check("the book has the chapter " + w, names.contains(w), names.toString());
                for (String g : st.get("scales").getAsString().split(",")) {
                    int scale = Integer.parseInt(g);
                    ctx.runOnClient(mc -> { mc.options.guiScale().set(scale); mc.resizeGui(); });
                    ctx.waitTicks(10);
                    for (String name : want) {
                        ctx.runOnClient(mc -> PackTest.selectChapter(mc, sc, name));
                        ctx.waitTicks(10);
                        ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                        ctx.takeScreenshot("book_g" + scale + "_" + name);
                    }
                }
                if (st.has("open")) for (String q : st.get("open").getAsString().split(",")) {
                    String[] kv = q.split("=");
                    long id = Long.parseUnsignedLong(kv[1], 16);
                    ctx.runOnClient(mc -> {
                        try { sc.getMethod("openQuest", long.class).invoke(mc.gui.screen(), id); } catch (Exception e) { PackTest.LOG.warn("[dctest] openQuest failed", e); }
                    });
                    ctx.waitTicks(10);
                    ctx.takeScreenshot("quest_" + kv[0]);
                }
            } catch (ClassNotFoundException e) {
                check("quest book screen", false, e.toString());
            }
            ctx.setScreen(() -> null);
            ctx.waitTicks(ticks);
        } else if (st.has("esc")) {
            ctx.setScreen(() -> null);
            ctx.waitTicks(ticks);
        } else if (st.has("key")) {
            ctx.getInput().pressKey(st.get("key").getAsInt());
            ctx.waitTicks(ticks);
        } else if (st.has("f3")) {
            // 26.3 runs on SDL: key codes are not GLFW's any more, so the debug screen key goes by its constant
            ctx.getInput().pressKey(InputConstants.KEY_F3);
            ctx.waitTicks(ticks);
        } else if (st.has("screen")) {
            String cls = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName());
            boolean ok = Pattern.compile(st.get("screen").getAsString()).matcher(cls).find();
            check(st.has("name") ? st.get("name").getAsString() : "screen " + st.get("screen").getAsString(), ok, cls);
        } else if (st.has("window")) {
            JsonArray a = st.getAsJsonArray("window");
            ctx.getInput().resizeWindow(a.get(0).getAsInt(), a.get(1).getAsInt());
            ctx.waitTicks(ticks);
        } else if (st.has("gui")) {
            int g = st.get("gui").getAsInt();
            ctx.runOnClient(mc -> { mc.options.guiScale().set(g); mc.resizeGui(); });
            ctx.waitTicks(ticks);
        } else if (st.has("respawn")) {
            ctx.runOnClient(mc -> { if (mc.player != null && mc.player.isDeadOrDying()) mc.player.respawn(); });
            ctx.waitTicks(ticks);
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
        } else if (st.has("modcfg")) {
            // the mod's settings screen as Mod Menu opens it (for JEI that screen comes from MezzConfig GUI)
            String id = st.get("modcfg").getAsString();
            String[] res = {"null"};
            ctx.setScreen(() -> {
                try {
                    Object scr = Class.forName("com.terraformersmc.modmenu.ModMenu")
                        .getMethod("getConfigScreen", String.class, net.minecraft.client.gui.screens.Screen.class).invoke(null, id, null);
                    res[0] = scr == null ? "null" : scr.getClass().getName();
                    return (net.minecraft.client.gui.screens.Screen) scr;
                } catch (Throwable e) {
                    res[0] = "error " + e;
                    return null;
                }
            });
            ctx.waitTicks(ticks);
            String open = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName());
            check(st.has("name") ? st.get("name").getAsString() : "settings screen of " + id,
                !res[0].equals("null") && !res[0].startsWith("error") && open.equals(res[0]), res[0] + " / open: " + open);
        } else if (st.has("dist")) {
            // [x, z, min, max]: the player's horizontal distance from x/z lies between min and max (no commands needed);
            // "metric": "square" takes the larger of |dx| and |dz|, for places picked per axis (FastRTP) instead of in a circle
            JsonArray a = st.getAsJsonArray("dist");
            boolean square = st.has("metric") && "square".equals(st.get("metric").getAsString());
            double[] p = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
            double dx = Math.abs(p[0] - a.get(0).getAsDouble()), dz = Math.abs(p[2] - a.get(1).getAsDouble());
            double d = square ? Math.max(dx, dz) : Math.hypot(dx, dz);
            check(st.has("name") ? st.get("name").getAsString() : "distance", d >= a.get(2).getAsDouble() && d <= a.get(3).getAsDouble(),
                String.format("at %.1f %.1f %.1f, %.0f blocks from %s %s%s", p[0], p[1], p[2], d, a.get(0), a.get(1),
                    square ? " (the larger of x and z)" : ""));
        } else if (st.has("names")) {
            // every item, block and creature has a name: a text its mod forgot shows as a raw key to the player
            List<String> raw = ctx.computeOnClient(mc -> {
                java.util.Set<String> out = new java.util.TreeSet<>();
                java.util.function.BiConsumer<String, net.minecraft.network.chat.Component> look = (id, n) -> {
                    if (n.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getFallback() == null
                            && !net.minecraft.locale.Language.getInstance().has(t.getKey())) out.add(id + " = " + t.getKey());
                };
                for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM)
                    look.accept("item " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item), new net.minecraft.world.item.ItemStack(item).getHoverName());
                for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK)
                    look.accept("block " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block), block.getName());
                for (var type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE)
                    look.accept("entity " + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type), type.getDescription());
                // the Controls screen: every key and every heading
                for (var key : mc.options.keyMappings) {
                    look.accept("key " + key.getName(), net.minecraft.network.chat.Component.translatable(key.getName()));
                    look.accept("key heading " + key.getCategory().id(), key.getCategory().label());
                }
                return new ArrayList<>(out);
            });
            for (String r : raw) log("no name: {}", r);
            Pattern watch = Pattern.compile(st.get("names").getAsString());
            List<String> bad = raw.stream().filter(r -> watch.matcher(r).find()).toList();
            check(st.has("name") ? st.get("name").getAsString() : "names", bad.isEmpty(), raw.size() + " without a name, of them watched: " + bad);
        } else if (st.has("log")) {
            log("{}", st.get("log").getAsString());
        }
    }

    static void waitDrawn(ClientGameTestContext ctx) {
        for (int i = 0; i < 60; i++) {
            ctx.waitTicks(20);
            if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
        }
    }

    static void tests(ClientGameTestContext ctx, TestServerContext srv, JsonObject plan) {
        mod = "setup";
        for (JsonElement e : plan.getAsJsonArray("setup")) console(ctx, srv, e.getAsString(), 5);
        for (JsonElement t : plan.getAsJsonArray("tests")) {
            JsonObject test = t.getAsJsonObject();
            mod = test.get("mod").getAsString();
            log("MOD {}", mod);
            try {
                for (JsonElement s : test.getAsJsonArray("steps")) step(ctx, srv, s.getAsJsonObject());
            } catch (Throwable ex) {
                check("steps ran", false, ex.toString());
            }
            ctx.setScreen(() -> null);
            ctx.waitTicks(2);
        }
    }

    static void run(ClientGameTestContext ctx) {
        // action-bar messages count too, marked (FastRTP, for example, says "Please wait ..." there)
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> CHAT.add(overlay ? "[action bar] " + msg.getString() : msg.getString()));
        JsonObject plan;
        try {
            plan = JsonParser.parseString(Files.readString(Path.of(System.getProperty("dc.plan")))).getAsJsonObject();
        } catch (Exception e) {
            log("RESULT FAIL no plan: {}", e.toString());
            return;
        }
        String server = System.getProperty("dc.server", "");
        if (server.isEmpty()) {
            net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
            try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
                s.setSeed(System.getProperty("dc.seed", "dreamcraft"));
                s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                s.setAllowCommands(true);
                s.setDifficulty(Difficulty.NORMAL);
            }).create()) {
                waitDrawn(ctx);
                tests(ctx, sp.getServer(), plan);
                save = sp.getWorldSave();
            }
            // "reopen": further plans ({setup, tests}), each run after the world was saved, left and opened again
            if (plan.has("reopen")) for (JsonElement again : plan.getAsJsonArray("reopen")) {
                log("REOPEN");
                try (TestSingleplayerContext sp = save.open()) {
                    waitDrawn(ctx);
                    tests(ctx, sp.getServer(), again.getAsJsonObject());
                }
            }
        } else {
            // a dedicated server (the server pack): the plan's console commands are typed by the test player
            log("joining {}", server);
            ctx.runOnClient(mc -> net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
                    net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(server),
                    new net.minecraft.client.multiplayer.ServerData("dctest", server, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null));
            ctx.waitFor(mc -> (mc.player != null && mc.level != null)
                    || mc.gui.screen() instanceof net.minecraft.client.gui.screens.DisconnectedScreen, 20 * 900);
            mod = "server";
            boolean joined = ctx.computeOnClient(mc -> mc.player != null && mc.level != null);
            check("join " + server, joined, joined ? "in the world" : "refused, see the disconnect reason in the log");
            if (joined) {
                ctx.waitTicks(60);
                ctx.setScreen(() -> null);
                waitDrawn(ctx);
                tests(ctx, null, plan);
                ctx.runOnClient(mc -> mc.disconnect(new net.minecraft.client.gui.screens.TitleScreen(), false));
                ctx.waitFor(mc -> mc.level == null, 20 * 120);
            }
        }
        long failed = CHECKS.stream().filter(c -> c.startsWith("FAIL")).count();
        log("RESULT {} {}/{} failed: {}", failed == 0 ? "PASS" : "FAIL", CHECKS.size() - failed, CHECKS.size(),
                CHECKS.stream().filter(c -> c.startsWith("FAIL")).map(c -> c.substring(5)).toList());
    }
}
