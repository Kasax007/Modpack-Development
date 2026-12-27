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

    /** the nearest creature with this name that the client knows */
    static net.minecraft.world.entity.Entity named(net.minecraft.client.Minecraft mc, String who) {
        net.minecraft.world.entity.Entity best = null;
        if (mc.level == null || mc.player == null) return null;
        for (var e : mc.level.entitiesForRendering())
            if (e != mc.player && e.getName().getString().equals(who) && (best == null || e.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) best = e;
        return best;
    }

    /** a free place to stand beside a creature with nothing between the two (another one every turn), or null */
    static double[] beside(net.minecraft.client.Minecraft mc, net.minecraft.world.entity.Entity e, int turn) {
        if (e == null) return null;
        List<double[]> out = new ArrayList<>();
        for (double r : new double[]{1.7, 2.2, 1.3}) for (int k = 0; k < 8; k++) for (double up : new double[]{0, .5, -.5, 1, -1}) {
            double x = e.getX() + Math.sin(k * Math.PI / 4) * r, y = Math.round((e.getY() + up) * 16) / 16.0, z = e.getZ() + Math.cos(k * Math.PI / 4) * r;
            var box = mc.player.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(x, y + .01, z);
            if (!mc.level.noCollision(mc.player, box) || mc.level.noCollision(mc.player, box.move(0, -.3, 0))) continue;
            var eye = new net.minecraft.world.phys.Vec3(x, y + 1.62, z);
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, e.getBoundingBox().getCenter(),
                    net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) { out.add(new double[]{Math.round(x * 100) / 100.0, y, Math.round(z * 100) / 100.0}); break; }
        }
        return out.isEmpty() ? null : out.get(turn % out.size());
    }

    /** points on a block that the player can see from where they stand (checked with the game's own ray) */
    static List<net.minecraft.world.phys.Vec3> aimPoints(net.minecraft.client.Minecraft mc, net.minecraft.core.BlockPos pos) {
        List<net.minecraft.world.phys.Vec3> out = new ArrayList<>();
        if (mc.player == null || mc.level == null) return out;
        var eye = mc.player.getEyePosition();
        double[] part = {.5, .8, .2};
        for (var b : mc.level.getBlockState(pos).getShape(mc.level, pos, net.minecraft.world.phys.shapes.CollisionContext.of(mc.player)).toAabbs())
            for (double fy : part) for (double fx : part) for (double fz : part) {
                var p = new net.minecraft.world.phys.Vec3(pos.getX() + b.minX + (b.maxX - b.minX) * fx, pos.getY() + b.minY + (b.maxY - b.minY) * fy, pos.getZ() + b.minZ + (b.maxZ - b.minZ) * fz);
                if (p.distanceTo(eye) > mc.player.blockInteractionRange() - .1) continue;
                var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(p.subtract(eye).scale(1.05)),
                        net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
                if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) out.add(p);
            }
        return out;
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

    /** How many crafting recipes JEI knows for an item; its page about them is opened. By reflection: the test has no JEI to compile against. */
    private static String jeiRecipes(String id) {
        try {
            Object rt = Class.forName("mezz.jei.common.Internal").getMethod("getJeiRuntime").invoke(null);
            Class<?> runtime = Class.forName("mezz.jei.api.runtime.IJeiRuntime"), role = Class.forName("mezz.jei.api.recipe.RecipeIngredientRole");
            Class<?> type = Class.forName("mezz.jei.api.ingredients.IIngredientType"), manager = Class.forName("mezz.jei.api.recipe.IRecipeManager");
            Class<?> lookup = Class.forName("mezz.jei.api.recipe.IRecipeLookup"), gui = Class.forName("mezz.jei.api.runtime.IRecipesGui");
            Object factory = Class.forName("mezz.jei.api.helpers.IJeiHelpers").getMethod("getFocusFactory").invoke(runtime.getMethod("getJeiHelpers").invoke(rt));
            Object stack = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id)));
            Object focus = Class.forName("mezz.jei.api.recipe.IFocusFactory").getMethod("createFocus", role, type, Object.class)
                    .invoke(factory, role.getField("OUTPUT").get(null), Class.forName("mezz.jei.api.constants.VanillaTypes").getField("ITEM_STACK").get(null), stack);
            Object recipes = manager.getMethod("createRecipeLookup", Class.forName("mezz.jei.api.recipe.types.IRecipeType"))
                    .invoke(runtime.getMethod("getRecipeManager").invoke(rt), Class.forName("mezz.jei.api.constants.RecipeTypes").getField("CRAFTING").get(null));
            recipes = lookup.getMethod("limitFocus", java.util.Collection.class).invoke(recipes, List.of(focus));
            long n = ((java.util.stream.Stream<?>) lookup.getMethod("get").invoke(recipes)).count();
            if (n > 0) gui.getMethod("show", List.class).invoke(runtime.getMethod("getRecipesGui").invoke(rt), List.of(focus));
            return Long.toString(n);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "error " + (e.getCause() != null ? e.getCause() : e);
        }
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
        } else if (st.has("open")) {
            // right click until a screen is open: after a menu the first click may only grab the mouse
            for (int i = 0; i < 4 && ctx.computeOnClient(mc -> mc.gui.screen() == null); i++) { ctx.getInput().pressKey(o -> o.keyUse); ctx.waitTicks(ticks); }
            String is = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName());
            check(st.has("name") ? st.get("name").getAsString() : "opens " + st.get("open").getAsString(), Pattern.compile(st.get("open").getAsString()).matcher(is).find(), is);
        } else if (st.has("holduse")) {
            ctx.getInput().holdKey(o -> o.keyUse);
            ctx.waitTicks(st.get("holduse").getAsInt());
            ctx.getInput().releaseKey(o -> o.keyUse);
            ctx.waitTicks(5);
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
        } else if (st.has("flying")) {
            // start flying (jump twice), climb a little, then watch for N ticks whether the flight ends by itself
            int n = st.get("flying").getAsInt(), drops = 0, last = -1;
            StringBuilder when = new StringBuilder();
            startFlying(ctx);
            ctx.getInput().holdKey(o -> o.keyJump);
            ctx.waitTicks(25);
            ctx.getInput().releaseKey(o -> o.keyJump);
            boolean began = ctx.computeOnClient(mc -> mc.player.getAbilities().flying);
            for (int i = 0; i < n; i++) {
                ctx.waitTicks(1);
                if (!ctx.computeOnClient(mc -> mc.player.getAbilities().flying)) {
                    drops++;
                    when.append(i).append(' ');
                    startFlying(ctx);
                    ctx.getInput().holdKey(o -> o.keyJump);
                    ctx.waitTicks(10);
                    ctx.getInput().releaseKey(o -> o.keyJump);
                    i += 16;
                }
            }
            check(st.has("name") ? st.get("name").getAsString() : "the flight goes on", began && (st.has("drops") ? drops > 0 : drops == 0),
                    "started " + began + ", ended by itself " + drops + " times in " + n + " ticks, at " + when);
        } else if (st.has("path")) {
            // follow the player for N ticks: where does it touch the ground, how high does it get? All figures are relative to the
            // start. "fling": T holds the use key for T ticks first (bow, slingshot), "fwd": T walks forward for up to T ticks, until it falls.
            // "touch": [[number, dx, dz, radius], ...] (1 = first touch), "rise": [min, max], "bounce": [min, max] = how high above the
            // first touch it gets afterwards, "health": least health at the end
            int n = st.get("path").getAsInt();
            double[] a = pos(ctx);
            if (st.has("fling")) {
                ctx.getInput().holdKey(o -> o.keyUse);
                ctx.waitTicks(st.get("fling").getAsInt());
                ctx.getInput().releaseKey(o -> o.keyUse);
            }
            if (st.has("fwd")) {
                ctx.getInput().holdKey(o -> o.keyUp);
                for (int i = 0; i < st.get("fwd").getAsInt() && pos(ctx)[1] > a[1] - 0.1; i++) ctx.waitTicks(1);
                ctx.getInput().releaseKey(o -> o.keyUp);
            }
            List<double[]> touch = new ArrayList<>();
            double[] last = pos(ctx);
            double top = last[1], before = 0, bounce = 0;
            boolean wet = last[3] > 0;
            for (int i = 0; i < n; i++) {
                ctx.waitTicks(1);
                double[] q = pos(ctx);
                double dy = q[1] - last[1];
                if (before < -0.15 && dy > -0.02 || q[3] > 0 && !wet) touch.add(new double[]{i, q[0] - a[0], last[1] - a[1], q[2] - a[2], q[3]});
                wet = q[3] > 0;
                top = Math.max(top, q[1]);
                if (!touch.isEmpty()) bounce = Math.max(bounce, q[1] - a[1] - touch.get(0)[2]);
                before = dy;
                last = q;
            }
            StringBuilder sb = new StringBuilder(String.format("highest +%.1f, touches:", top - a[1]));
            for (double[] q : touch) sb.append(String.format(" [%.0f: %.1f %.1f %.1f%s]", q[0], q[1], q[2], q[3], q[4] > 0 ? " water" : ""));
            if (!touch.isEmpty()) sb.append(String.format(", bounced up to %.1f", bounce));
            sb.append(String.format(", ends at %.1f %.1f %.1f, health %.1f", last[0] - a[0], last[1] - a[1], last[2] - a[2], last[4]));
            boolean ok = true;
            if (st.has("touch")) for (JsonElement e : st.getAsJsonArray("touch")) {
                JsonArray w = e.getAsJsonArray();
                int k = w.get(0).getAsInt() - 1;
                ok &= k < touch.size() && touch.get(k)[4] == 0
                        && Math.hypot(touch.get(k)[1] - w.get(1).getAsDouble(), touch.get(k)[3] - w.get(2).getAsDouble()) <= w.get(3).getAsDouble();
            }
            if (st.has("rise")) {
                JsonArray w = st.getAsJsonArray("rise");
                ok &= top - a[1] >= w.get(0).getAsDouble() && top - a[1] <= w.get(1).getAsDouble();
            }
            if (st.has("bounce")) {
                JsonArray w = st.getAsJsonArray("bounce");
                ok &= bounce >= w.get(0).getAsDouble() && bounce <= w.get(1).getAsDouble();
            }
            if (st.has("health")) ok &= last[4] >= st.get("health").getAsDouble();
            if (st.has("name")) check(st.get("name").getAsString(), ok, sb.toString());
            else log("path {}", sb);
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
        } else if (st.has("craft")) {
            // nine ids row by row ("" = empty) for the crafting table that is open, laid with real clicks; "result" ("n id" or "empty") is
            // what the result slot must show, "take": true puts it into the inventory
            JsonArray cells = st.getAsJsonArray("craft");
            for (int i = 0; i < 9; i++) {
                String id = cells.get(i).getAsString();
                if (id.isEmpty()) continue;
                net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id));
                int cell = Crafting.grid(ctx, i);
                // on a slow client a click can be lost, so the piece is laid again until it lies there
                for (int k = 0; k < 4 && cell >= 0 && ctx.computeOnClient(mc -> mc.player.containerMenu.slots.get(cell).getItem().isEmpty()); k++) {
                    if (ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().isEmpty()))
                        Crafting.click(ctx, Crafting.invSlot(ctx, item), com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                    // a single ender chest or shulker box on the cursor: a right click would empty it like a bundle, so the last piece goes by left click
                    int one = ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().getCount());
                    Crafting.click(ctx, cell, one == 1 ? com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT : com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                    ctx.waitTicks(3);
                }
                if (ctx.computeOnClient(mc -> !mc.player.containerMenu.getCarried().isEmpty()))
                    Crafting.click(ctx, Crafting.freeSlot(ctx), com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            }
            ctx.waitTicks(ticks);
            String shown = ctx.computeOnClient(mc -> {
                for (net.minecraft.world.inventory.Slot sl : mc.player.containerMenu.slots)
                    if (sl instanceof net.minecraft.world.inventory.ResultSlot) return Crafting.stack(sl.getItem());
                return "no result slot";
            });
            check(st.has("name") ? st.get("name").getAsString() : "the table gives " + st.get("result").getAsString(), shown.equals(st.get("result").getAsString()), "shows " + shown);
            if (st.has("take") && st.get("take").getAsBoolean()) {
                Crafting.click(ctx, Crafting.result(ctx), com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                Crafting.click(ctx, Crafting.freeSlot(ctx), com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            }
        } else if (st.has("jei")) {
            // id: JEI's page with the recipes for this item is opened; "recipes" = how many it must know in its crafting category
            String id = st.get("jei").getAsString();
            String got = ctx.computeOnClient(mc -> jeiRecipes(id));
            ctx.waitTicks(ticks);
            check(st.has("name") ? st.get("name").getAsString() : "recipes in JEI for " + id, got.equals(st.get("recipes").getAsString()), got);
        } else if (st.has("file")) {
            // a text in a file of the game folder replaced while the world is open: "from" -> "to"
            java.nio.file.Path f = java.nio.file.Path.of(st.get("file").getAsString());
            String res;
            try {
                String text = java.nio.file.Files.readString(f), next = text.replace(st.get("from").getAsString(), st.get("to").getAsString());
                java.nio.file.Files.writeString(f, next);
                res = text.equals(next) ? "nothing to replace" : "replaced";
            } catch (java.io.IOException e) {
                res = e.toString();
            }
            check("the file " + f.getFileName() + " is changed", res.equals("replaced"), res);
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
        } else if (st.has("hud")) {
            // shows or hides everything but the world (like F1)
            boolean on = st.get("hud").getAsBoolean();
            ctx.runOnClient(mc -> { if (mc.gui.hud.isHidden() == on) mc.gui.hud.toggle(); });
            ctx.waitTicks(3);
        } else if (st.has("rd")) {
            int n = st.get("rd").getAsInt();
            ctx.runOnClient(mc -> { mc.options.renderDistance().set(n); mc.options.simulationDistance().set(Math.min(n, 8)); });
            ctx.waitTicks(ticks);
        } else if (st.has("drawn")) {
            waitDrawn(ctx);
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
            // "y": [min, max] checks the height too
            JsonArray h = st.has("y") ? st.getAsJsonArray("y") : null;
            boolean high = h == null || p[1] >= h.get(0).getAsDouble() && p[1] <= h.get(1).getAsDouble();
            check(st.has("name") ? st.get("name").getAsString() : "distance", high && d >= a.get(2).getAsDouble() && d <= a.get(3).getAsDouble(),
                String.format("at %.1f %.1f %.1f, %.0f blocks from %s %s%s", p[0], p[1], p[2], d, a.get(0), a.get(1),
                    square ? " (the larger of x and z)" : ""));
        } else if (st.has("seen")) {
            // a file with "x y z block" per line (as in commands, with [state] if it is not the default one): the client must see all that.
            // Where it sees something else the server is asked: some blocks change their own state as soon as they stand there (Waystones' warp plate)
            List<String> want;
            try {
                want = java.nio.file.Files.readAllLines(java.nio.file.Path.of(st.get("seen").getAsString()));
            } catch (java.io.IOException e) {
                want = List.of("0 0 0 minecraft:barrier");
                log("seen: {}", e.toString());
            }
            List<String> lines = want;
            List<String[]> other = ctx.computeOnClient(mc -> {
                List<String[]> out = new ArrayList<>();
                for (String line : lines) {
                    String[] f = line.split(" ");
                    var pos = new net.minecraft.core.BlockPos(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]));
                    try {
                        var state = net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(
                            net.minecraft.core.registries.BuiltInRegistries.BLOCK, f[3], false).blockState();
                        var sees = mc.level.getBlockState(pos);
                        if (sees != state) out.add(new String[]{f[0] + " " + f[1] + " " + f[2], f[3],
                            net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(sees)});
                    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                        out.add(new String[]{"", f[3], e.getMessage()});
                    }
                }
                return out;
            });
            List<String> wrong = new ArrayList<>(), moved = new ArrayList<>();
            for (String[] o : other) {
                boolean so = !o[0].isEmpty() && moved.size() + wrong.size() < 40
                    && String.join(" ", console(ctx, srv, "execute if block " + o[0] + " " + o[2], 10)).contains("Test passed");
                (so ? moved : wrong).add(o[1] + " looks like " + o[2]);
            }
            moved.forEach(m -> log("changed by itself on the server: {}", m));
            wrong.forEach(w -> log("wrong block: {}", w));
            check(st.has("name") ? st.get("name").getAsString() : "every block is seen as it is", wrong.isEmpty(),
                (lines.size() - wrong.size()) + " of " + lines.size() + " blocks right" + (moved.isEmpty() ? "" : ", " + moved.size() + " of them changed by themselves on the server"));
        } else if (st.has("numbers")) {
            // blocks are sent as numbers: every state of every block must have one that leads back to it
            int[] n = ctx.computeOnClient(mc -> {
                var numbers = net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY;
                int all = 0, lost = 0;
                for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
                    for (var state : block.getStateDefinition().getPossibleStates()) {
                        all++;
                        if (numbers.byId(numbers.getId(state)) != state) lost++;
                    }
                }
                return new int[]{all, lost};
            });
            check(st.has("name") ? st.get("name").getAsString() : "every state of every block has its number", n[1] == 0,
                (n[0] - n[1]) + " of " + n[0] + " states");
        } else if (st.has("meet")) {
            // finds the creature with this name on the client, goes to a free place beside it and looks at it until the crosshair is on it
            String who = st.get("meet").getAsString();
            boolean ok = false;
            String seen = "nobody of this name near";
            for (int n = 0; n < 6 && !ok; n++) {
                int turn = n;
                double[] p = ctx.computeOnClient(mc -> beside(mc, named(mc, who), turn));
                if (p == null) { ctx.waitTicks(15); continue; }
                console(ctx, srv, "tp @p " + p[0] + " " + p[1] + " " + p[2], 8);
                for (int i = 0; i < 4 && !ok; i++) {
                    ctx.runOnClient(mc -> {
                        var e = named(mc, who);
                        if (e == null) return;
                        var d = e.getBoundingBox().getCenter().add(0, e.getBbHeight() * .2, 0).subtract(mc.player.getEyePosition());
                        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
                    });
                    ctx.waitTicks(2);
                    ok = ctx.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult h && h.getEntity() == named(mc, who));
                    seen = ctx.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult h ? h.getEntity().getName().getString()
                            : mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? mc.level.getBlockState(b.getBlockPos()).getBlock().toString() : "nothing");
                }
            }
            check(st.has("name") ? st.get("name").getAsString() : "meet " + who, ok, "the crosshair is on " + seen);
        } else if (st.has("aimat")) {
            // goes to one standing place after the other and turns until the crosshair really is on the wanted block (nothing and nobody in between)
            JsonArray q = st.getAsJsonArray("aimat");
            var pos = new net.minecraft.core.BlockPos(q.get(0).getAsInt(), q.get(1).getAsInt(), q.get(2).getAsInt());
            boolean ok = false;
            String seen = "";
            int tries = 0;
            for (JsonElement e : st.getAsJsonArray("stands")) {
                JsonArray p = e.getAsJsonArray();
                console(ctx, srv, "tp @p " + p.get(0).getAsDouble() + " " + p.get(1).getAsDouble() + " " + p.get(2).getAsDouble(), 14);
                int n = Math.min(5, ctx.computeOnClient(mc -> aimPoints(mc, pos).size()));
                for (int i = 0; i < n && !ok; i++) {
                    int k = i;
                    tries++;
                    ctx.runOnClient(mc -> {
                        var l = aimPoints(mc, pos);
                        if (k >= l.size()) return;
                        var d = l.get(k).subtract(mc.player.getEyePosition());
                        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
                    });
                    ctx.waitTicks(4);
                    seen = ctx.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? mc.level.getBlockState(b.getBlockPos()).getBlock().toString() : String.valueOf(mc.hitResult == null ? null : mc.hitResult.getType()));
                    ok = ctx.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b
                            && b.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && b.getBlockPos().equals(pos));
                }
                if (ok) break;
            }
            check(st.has("name") ? st.get("name").getAsString() : "aim at " + pos.toShortString(), ok, tries + " tries, the crosshair is on " + seen);
        } else if (st.has("clientbe")) {
            // what the client itself knows about block entities: their data, whether the culling mod hides them and whether they would be drawn
            JsonArray a = st.getAsJsonArray("clientbe");
            for (JsonElement e : a) {
                JsonArray q = e.getAsJsonArray();
                var pos = new net.minecraft.core.BlockPos(q.get(0).getAsInt(), q.get(1).getAsInt(), q.get(2).getAsInt());
                String r = ctx.computeOnClient(mc -> {
                    var be = mc.level.getBlockEntity(pos);
                    if (be == null) return "no block entity, block " + mc.level.getBlockState(pos);
                    StringBuilder b = new StringBuilder(be.saveCustomOnly(mc.level.registryAccess()).toString());
                    for (String m : List.of("isCulled", "isForcedVisible", "isOutOfCamera")) try {
                        b.append(' ').append(m).append('=').append(be.getClass().getMethod(m).invoke(be));
                    } catch (Throwable t) { b.append(' ').append(m).append(": ").append(t.getClass().getSimpleName()); }
                    var rd = mc.getBlockEntityRenderDispatcher().getRenderer(be);
                    b.append(" renderer=").append(rd == null ? "none" : rd.getClass().getSimpleName());
                    if (rd != null) b.append(" shouldRender=").append(rd.shouldRender(be, mc.gameRenderer.mainCamera().position())).append(" distance=").append(String.format("%.1f", Math.sqrt(pos.distToCenterSqr(mc.gameRenderer.mainCamera().position()))));
                    return b.toString();
                });
                log("clientbe {}: {}", pos.toShortString(), r);
            }
        } else if (st.has("click")) {
            // a left click on the open screen, in gui units from the middle of the window
            JsonArray a = st.getAsJsonArray("click");
            double[] b = ctx.computeOnClient(mc -> new double[]{mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, mc.getWindow().getGuiScale()});
            ctx.getInput().setCursorPos((b[0] + a.get(0).getAsDouble()) * b[2], (b[1] + a.get(1).getAsDouble()) * b[2]);
            ctx.waitTicks(3);
            ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(ticks);
        } else if (st.has("type")) {
            ctx.getInput().typeChars(st.get("type").getAsString());
            ctx.waitTicks(ticks);
        } else if (st.has("slots")) {
            // the open container shows at least "slots" different items (the player's own slots do not count), among them those of "has"
            List<String> want = new ArrayList<>();
            if (st.has("has")) for (JsonElement e : st.getAsJsonArray("has")) want.add(e.getAsString());
            List<String> ids = ctx.computeOnClient(mc -> {
                List<String> l = new ArrayList<>();
                for (var q : mc.player.containerMenu.slots) if (!(q.container instanceof net.minecraft.world.entity.player.Inventory) && q.hasItem())
                    l.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(q.getItem().getItem()).toString());
                return l;
            });
            List<String> miss = want.stream().filter(w -> !ids.contains(w)).toList();
            check(st.has("name") ? st.get("name").getAsString() : "slots", ids.size() >= st.get("slots").getAsInt() && miss.isEmpty(), ids.size() + " filled slots " + ids + ", missing " + miss);
        } else if (st.has("terminal")) {
            // Tom's Storage: the open terminal lists at least "terminal" different items, among them those of "has"
            List<String> want = new ArrayList<>();
            if (st.has("has")) for (JsonElement e : st.getAsJsonArray("has")) want.add(e.getAsString());
            String[] got = ctx.computeOnClient(mc -> {
                try {
                    Object menu = mc.player.containerMenu;
                    List<?> list = (List<?>) menu.getClass().getField("itemListClient").get(menu);
                    java.util.Set<String> ids = new java.util.HashSet<>();
                    long total = 0;
                    for (Object o : list) {
                        var stack = (net.minecraft.world.item.ItemStack) o.getClass().getMethod("getStack").invoke(o);
                        ids.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                        total += ((Number) o.getClass().getMethod("getQuantity").invoke(o)).longValue();
                    }
                    List<String> missing = want.stream().filter(w -> !ids.contains(w)).toList();
                    return new String[]{String.valueOf(list.size()), String.valueOf(total), missing.toString(), ""};
                } catch (Throwable e) {
                    return new String[]{"0", "0", want.toString(), e.toString()};
                }
            });
            check(st.has("name") ? st.get("name").getAsString() : "terminal",
                Integer.parseInt(got[0]) >= st.get("terminal").getAsInt() && got[2].equals("[]"),
                got[0] + " different items, " + got[1] + " in all, missing " + got[2] + " " + got[3]);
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
        } else if (st.has("poll")) {
            // a command again and again (every second) until its answer fits, at most "max" seconds
            Pattern want = Pattern.compile(st.get("expect").getAsString(), Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
            long t0 = System.currentTimeMillis(), end = t0 + 1000L * st.get("max").getAsInt();
            boolean ok = false;
            String last = "";
            while (!ok && System.currentTimeMillis() < end) {
                last = String.join(" | ", console(ctx, srv, st.get("poll").getAsString(), 20));
                ok = want.matcher(last).find();
            }
            check(st.has("name") ? st.get("name").getAsString() : st.get("poll").getAsString(), ok, "after " + (System.currentTimeMillis() - t0) / 1000 + " s: " + last);
        } else if (st.has("until")) {
            // waits for a chat line (regex), at most "max" seconds; notes the frame rate on the way and a lost connection
            Pattern want = Pattern.compile(st.get("until").getAsString());
            int from = CHAT.size(), low = 9999;
            long end = System.currentTimeMillis() + 1000L * (st.has("max") ? st.get("max").getAsInt() : 60);
            boolean ok = false, lost = false;
            for (int i = 0; System.currentTimeMillis() < end && !ok && !lost; i++) {
                ctx.waitTicks(10);
                lost = ctx.computeOnClient(mc -> mc.level == null || mc.player == null);
                for (int k = from; k < CHAT.size() && !ok; k++) ok = want.matcher(CHAT.get(k)).find();
                int fps = ctx.computeOnClient(mc -> mc.getFps());
                if (i > 4) low = Math.min(low, fps);
                if (i % 20 == 0) log("waiting, fps {}", fps);
                if (st.has("shots") && i % 60 == 30) ctx.takeScreenshot("nm_" + slug(mod) + "_" + st.get("shots").getAsString() + "_" + (i / 60));
            }
            check(st.has("name") ? st.get("name").getAsString() : "chat line", ok && !lost, lost ? "connection lost" : "lowest fps " + low + ", chat: " + new ArrayList<>(CHAT.subList(from, CHAT.size())));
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
                PackTest.leaveServer(ctx);
            }
            // "then": one more plan ({setup, tests}) in a new world of the player, after the server was left
            if (joined && plan.has("then")) {
                log("OWN WORLD");
                try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
                    s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                    s.setAllowCommands(true);
                }).create()) {
                    waitDrawn(ctx);
                    tests(ctx, sp.getServer(), plan.getAsJsonObject("then"));
                }
            }
        }
        long failed = CHECKS.stream().filter(c -> c.startsWith("FAIL")).count();
        log("RESULT {} {}/{} failed: {}", failed == 0 ? "PASS" : "FAIL", CHECKS.size() - failed, CHECKS.size(),
                CHECKS.stream().filter(c -> c.startsWith("FAIL")).map(c -> c.substring(5)).toList());
    }

    /** x, y, z, 1 in water, health. */
    private static double[] pos(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.isInWater() ? 1 : 0, mc.player.getHealth()});
    }

    private static void startFlying(ClientGameTestContext ctx) {
        for (int k = 0; k < 2; k++) {
            ctx.getInput().holdKey(o -> o.keyJump);
            ctx.waitTicks(1);
            ctx.getInput().releaseKey(o -> o.keyJump);
            ctx.waitTicks(2);
        }
    }
}
