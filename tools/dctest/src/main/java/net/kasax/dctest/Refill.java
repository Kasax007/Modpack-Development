package net.kasax.dctest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Inventory Profiles Next's Auto Refill in the real pack (Discord question of 15.12.2026: the alert when a tool is low
 * and the tool is swapped for another one before it breaks; can a player turn that off?). Wears down an iron pickaxe
 * by mining stone in survival, with a fresh pickaxe in the first inventory slot, and logs what the client shows: the
 * durability left in the hand, the action bar alerts and whether the tool was swapped before breaking or broke and was
 * refilled. Runs: A as the pack ships, B "Replace Tools Before They Break" off, C "Allow Some Non Enchanted Gear to
 * Break" on (plain and enchanted pickaxe), D Left Alt held, E like B but with "Notifications Without Tool Protection"
 * on. M opens IPN's settings the ways a player can (pause menu, Mod Menu's list, the in-game key R+C). Log lines start
 * with "[refill]". Run: {@code ./dcrun.sh refill -Pscene=refill} (all) or with {@code -Pchecks=A,B,E} (some).
 */
final class Refill {
    private static final String ARS = "org.anti_ad.mc.ipnext.config.AutoRefillSettings";
    private static final BlockPos TARGET = new BlockPos(3, 101, 0);   // the block the player looks at
    private static Field barText, barTime, title, subtitle;

    static void log(String f, Object... a) { PackTest.LOG.info("[refill] " + f, a); }

    /** What the client shows: the item in the hand, the first inventory slot, all iron pickaxes and the HUD texts. */
    record State(String hand, int left, String spare, int spareLeft, int picks, String bar, int barTime, String title, String sub) {}

    static void run(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed("dreamcraft");
            s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
            s.setAllowCommands(true);
        }).create()) {
            for (int i = 0; i < 60; i++) {
                ctx.waitTicks(20);
                if (i > 5 && ctx.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) break;
            }
            var srv = sp.getServer();
            srv.runCommand("time set day");
            srv.runCommand("weather clear");
            srv.runCommand("difficulty peaceful");
            srv.runCommand("fill 0 99 -6 12 99 6 minecraft:stone");
            srv.runCommand("fill 0 100 -6 12 106 6 minecraft:air");
            srv.runCommand("kill @e[type=!player,distance=..40]");
            srv.runCommand("tp @p 1.5 100 0.5 -90 0");   // facing east at eye level: the block at 3 101 0
            srv.runCommand("effect give @p minecraft:resistance infinite 4 true");
            srv.runCommand("effect give @p minecraft:saturation infinite 1 true");
            ctx.waitTicks(40);
            log("Inventory Profiles Next {}", FabricLoader.getInstance().getModContainer("inventoryprofilesnext")
                    .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("missing"));
            settings(ctx);
            SpellKeys.logKeyOwners(ctx, "key.keyboard.r", "key.keyboard.c", "key.keyboard.left.alt");

            // -Pchecks=A,B,... picks the runs; the chat is hidden for clean screenshots (the commands below fill it)
            List<String> runs = List.of(System.getProperty("dc.checks", "A,B,C,D,E,M").split(","));
            ctx.runOnClient(mc -> mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN));
            List<String> results = new ArrayList<>();
            if (runs.contains("A"))
                results.add(wear(ctx, srv, "A pack settings, iron pickaxe with 27 left", 223, false, false, "refill_a"));
            if (runs.contains("B")) {
                set(ctx, "REFILL_BEFORE_TOOL_BREAK", false);
                results.add(wear(ctx, srv, "B 'Replace Tools Before They Break' off, iron pickaxe with 27 left", 223, false, false, "refill_b"));
                set(ctx, "REFILL_BEFORE_TOOL_BREAK", true);
            }
            if (runs.contains("C")) {
                set(ctx, "ALLOW_BREAK_FOR_NON_ENCHANTED", true);
                results.add(wear(ctx, srv, "C1 'Allow Some Non Enchanted Gear to Break' on, plain iron pickaxe with 14 left", 236, false, false, "refill_c1"));
                results.add(wear(ctx, srv, "C2 'Allow Some Non Enchanted Gear to Break' on, iron pickaxe with Efficiency I and 14 left", 236, true, false, "refill_c2"));
                set(ctx, "ALLOW_BREAK_FOR_NON_ENCHANTED", false);
            }
            if (runs.contains("D"))   // in Dreamcraft Left Alt also opens Effortless Building's build menu
                results.add(wear(ctx, srv, "D pack settings, Left Alt held while mining, iron pickaxe with 14 left", 236, false, true, "refill_d"));
            if (runs.contains("E")) {
                set(ctx, "REFILL_BEFORE_TOOL_BREAK", false);
                set(ctx, "ALLOW_ALERTS_WITHOUT_TOOL_PROTECTION", true);
                results.add(wear(ctx, srv, "E 'Replace Tools Before They Break' off and 'Notifications Without Tool Protection' on, iron pickaxe with 27 left",
                        223, false, false, "refill_e"));
                set(ctx, "ALLOW_ALERTS_WITHOUT_TOOL_PROTECTION", false);
                set(ctx, "REFILL_BEFORE_TOOL_BREAK", true);
            }
            settings(ctx);
            ctx.runOnClient(mc -> mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
            if (runs.contains("M")) menus(ctx);
            log("SUMMARY");
            for (String r : results) log("  {}", r);
        }
        log("done");
    }

    /**
     * Puts a worn iron pickaxe ({@code damage} of 250) in hotbar slot 1 and a fresh one in the first inventory slot,
     * holds the attack key on the stone block (the server puts it back after every break) and follows the hand tick by
     * tick until the tool was swapped or broke and was refilled.
     */
    private static String wear(ClientGameTestContext ctx, TestServerContext srv, String what, int damage, boolean enchanted,
                               boolean alt, String shot) {
        srv.runCommand("kill @e[type=item]");
        srv.runOnServer(s -> {
            ServerPlayer p = player(s);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, pickaxe(s, damage, enchanted));
            p.getInventory().setItem(9, pickaxe(s, 0, enchanted));
        });
        srv.runCommand("setblock 3 101 0 minecraft:stone");
        ctx.waitTicks(5);
        ctx.getInput().pressKey(o -> o.keyHotbarSlots[0]);
        ctx.waitTicks(10);
        State last = ctx.computeOnClient(Refill::state);
        log("{}: start | hand {} with {} left | first inventory slot {} with {} left", what, last.hand(), last.left(), last.spare(), last.spareLeft());
        if (alt) {
            ctx.getInput().holdKey(InputConstants.KEY_LALT);
            ctx.waitTicks(3);
            log("{}: IPN sees 'Disable Refill for Tools While Holding' pressed: {}", what, ctx.computeOnClient(mc -> pressing("getAUTO_REFILL_TEMP_DISABLE_REFILL_FOR_TOOLS")));
        }
        ctx.getInput().holdKey(o -> o.keyAttack);
        List<String> events = new ArrayList<>();
        StringBuilder trail = new StringBuilder().append(last.left());
        String outcome = "neither swapped nor broken";
        boolean emptied = false, serverWear = false;
        int blocks = 0, shots = 0, end = -1;
        for (int t = 1; t <= 1200 && (end < 0 || t < end); t++) {
            srv.runCommand("kill @e[type=item]");
            if (srv.computeOnServer(s -> s.overworld().getBlockState(TARGET).isAir())) {
                blocks++;
                srv.runCommand("setblock 3 101 0 minecraft:stone");
            }
            if (!serverWear && t == 120 && blocks == 0) {
                serverWear = true;   // holding the key did not mine: wear the tool on the server, IPN sees the same
                events.add("t" + t + " mining did not start, the server wears the tool by 1 every 12 ticks instead");
            }
            if (serverWear && t % 12 == 0) srv.runOnServer(s -> {
                ServerPlayer p = player(s);
                ItemStack h = p.getMainHandItem();
                if (!h.isEmpty()) h.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
            });
            ctx.waitTicks(1);
            State st = ctx.computeOnClient(Refill::state);
            if (st.left() != last.left()) trail.append(' ').append(st.hand().isEmpty() ? "empty" : String.valueOf(st.left()));
            if (st.barTime() > last.barTime() && !st.bar().isEmpty()) {
                events.add("t" + t + " action bar: \"" + st.bar() + "\" (hand " + (st.hand().isEmpty() ? "empty" : st.left() + " left") + ")");
                if (shots < 4) ctx.takeScreenshot(shot + "_" + (++shots) + "_alert");
            }
            if (!st.title().equals(last.title()) && !st.title().isEmpty()) events.add("t" + t + " title: \"" + st.title() + "\"");
            if (!st.sub().equals(last.sub()) && !st.sub().isEmpty()) events.add("t" + t + " subtitle: \"" + st.sub() + "\"");
            if (st.hand().isEmpty() && !last.hand().isEmpty()) {
                emptied = true;
                outcome = "BROKE";
                events.add("t" + t + " BROKE: the hand is empty (the pickaxe had " + last.left() + " left), iron pickaxes left " + st.picks());
                ctx.takeScreenshot(shot + "_broke");
            }
            if (!st.hand().isEmpty() && st.left() > last.left() + 1) {
                if (emptied) {
                    outcome = "BROKE, then a fresh pickaxe was put in the hand";
                    events.add("t" + t + " REFILLED: fresh pickaxe in the hand (" + st.left() + " left), first inventory slot now "
                            + (st.spare().isEmpty() ? "empty" : st.spare()) + ", iron pickaxes " + st.picks());
                } else {
                    outcome = "SWAPPED before breaking, at " + last.left() + " left";
                    events.add("t" + t + " SWAPPED: hand " + last.left() + " -> " + st.left() + " left, the worn pickaxe went to the first inventory slot ("
                            + st.spare() + ", " + st.spareLeft() + " left), iron pickaxes " + st.picks());
                }
                ctx.takeScreenshot(shot + "_after");
                end = t + 40;
            }
            last = st;
        }
        ctx.getInput().releaseKey(o -> o.keyAttack);
        if (alt) ctx.getInput().releaseKey(InputConstants.KEY_LALT);
        ctx.waitTicks(10);
        State fin = ctx.computeOnClient(Refill::state);
        log("{}: blocks mined {}{}", what, blocks, serverWear ? " (worn on the server)" : "");
        log("{}: durability in the hand: {}", what, trail);
        for (String e : events) log("{}:   {}", what, e);
        String r = what + ": " + outcome + " | alerts " + events.stream().filter(e -> e.contains("action bar") || e.contains("title")).count()
                + " | end: hand " + fin.hand() + " " + fin.left() + " left, first inventory slot " + (fin.spare().isEmpty() ? "empty" : fin.spare() + " " + fin.spareLeft() + " left")
                + ", iron pickaxes " + fin.picks();
        log("RESULT {}", r);
        return r;
    }

    private static ItemStack pickaxe(MinecraftServer s, int damage, boolean enchanted) {
        ItemStack st = new ItemStack(Items.IRON_PICKAXE);
        st.setDamageValue(damage);
        if (enchanted) st.enchant(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY), 1);
        return st;
    }

    private static State state(Minecraft mc) {
        Inventory inv = mc.player.getInventory();
        ItemStack h = inv.getSelectedItem(), s9 = inv.getItem(9);
        int picks = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.IRON_PICKAXE)) picks++;
        Hud hud = mc.gui.hud;
        try {
            if (barText == null) {
                barText = field("overlayMessageString");
                barTime = field("overlayMessageTime");
                title = field("title");
                subtitle = field("subtitle");
            }
            return new State(id(h), left(h), id(s9), left(s9), picks, text(barText.get(hud)), barTime.getInt(hud),
                    text(title.get(hud)), text(subtitle.get(hud)));
        } catch (ReflectiveOperationException e) {
            return new State(id(h), left(h), id(s9), left(s9), picks, "hud ERROR " + e, 0, "", "");
        }
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field f = Hud.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static String text(Object c) { return c instanceof Component comp ? comp.getString() : ""; }

    private static String id(ItemStack st) {
        if (st.isEmpty()) return "";
        String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        return st.isEnchanted() ? id + " (enchanted)" : id;
    }

    private static int left(ItemStack st) { return st.isDamageableItem() ? st.getMaxDamage() - st.getDamageValue() : -1; }

    private static ServerPlayer player(MinecraftServer s) { return s.getPlayerList().getPlayers().getFirst(); }

    // ---- IPN's settings, read and changed like the settings screen does ----

    private static Class<?> cls(String name) throws ClassNotFoundException { return Class.forName(name, true, Refill.class.getClassLoader()); }

    private static Object option(String className, String getter) throws ReflectiveOperationException {
        Class<?> c = cls(className);
        return c.getMethod(getter).invoke(c.getField("INSTANCE").get(null));
    }

    private static String value(Object option) {
        try {
            return String.valueOf(option.getClass().getMethod("getValue").invoke(option));
        } catch (ReflectiveOperationException e) {
            try {
                Object kb = option.getClass().getMethod("getMainKeybind").invoke(option);
                return "keys " + kb.getClass().getMethod("getKeyCodes").invoke(kb);
            } catch (ReflectiveOperationException e2) {
                return option.getClass().getSimpleName();
            }
        }
    }

    private static boolean pressing(String getter) {
        try {
            Object o = option(ARS, getter);
            return (boolean) o.getClass().getMethod("isPressing").invoke(o);
        } catch (ReflectiveOperationException e) {
            log("pressing {} ERROR {}", getter, e.toString());
            return false;
        }
    }

    private static void settings(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            try {
                log("setting ENABLE_AUTO_REFILL = {}", value(option("org.anti_ad.mc.ipnext.config.ModSettings", "getENABLE_AUTO_REFILL")));
                for (String n : new String[]{"REFILL_BEFORE_TOOL_BREAK", "TOOL_DAMAGE_THRESHOLD", "THRESHOLD_UNIT", "AUTO_REFILL_WAIT_TICK",
                        "ALLOW_BREAK_FOR_NON_ENCHANTED", "TOOL_MAX_DURABILITY_THRESHOLD", "ALLOW_ALERTS_WITHOUT_TOOL_PROTECTION",
                        "VISUAL_DURABILITY_NOTIFICATION", "TYPE_VISUAL_DURABILITY_NOTIFICATION", "AUDIO_DURABILITY_NOTIFICATION",
                        "NUMBER_OF_NOTIFICATIONS", "NOTIFICATION_STEP", "VISUAL_REPLACE_SUCCESS_NOTIFICATION",
                        "AUDIO_REPLACE_SUCCESS_NOTIFICATION", "DISABLE_FOR_LOYALTY_ITEMS", "AUTO_REFILL_TEMP_DISABLE_REFILL_FOR_TOOLS"})
                    log("setting {} = {}", n, value(option(ARS, "get" + n)));
                log("hotkey OPEN_CONFIG_MENU = {}", value(option("org.anti_ad.mc.ipnext.config.Hotkeys", "getOPEN_CONFIG_MENU")));
            } catch (ReflectiveOperationException e) {
                log("settings ERROR {}", e.toString());
            }
        });
    }

    private static void set(ClientGameTestContext ctx, String name, boolean v) {
        ctx.runOnClient(mc -> {
            try {
                Object o = option(ARS, "get" + name);
                o.getClass().getMethod("setValue", boolean.class).invoke(o, v);
                log("set {} = {}", name, value(o));
            } catch (ReflectiveOperationException e) {
                log("set {} ERROR {}", name, e.toString());
            }
        });
    }

    // ---- where a player finds the settings ----

    private static void menus(ClientGameTestContext ctx) {
        // Esc: the pause menu with Mod Menu's button
        ctx.setScreen(() -> new PauseScreen(true));
        ctx.waitTicks(15);
        ctx.runOnClient(mc -> widgets(mc.gui.screen(), "pause menu"));
        ctx.takeScreenshot("refill_m1_pause_menu");
        // Mods: Mod Menu's list, searched for the mod
        ctx.setScreen(() -> screen("com.terraformersmc.modmenu.gui.ModsScreen", new PauseScreen(true)));
        ctx.waitTicks(15);
        double[] box = ctx.computeOnClient(mc -> {
            Screen s = mc.gui.screen();
            log("mods screen {}", s == null ? "none" : s.getClass().getName());
            if (s == null) return null;
            for (var w : Screens.getWidgets(s))
                if (w instanceof EditBox) return new double[]{w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0, mc.getWindow().getGuiScale()};
            return null;
        });
        if (box != null) {
            ctx.getInput().setCursorPos(box[0] * box[2], box[1] * box[2]);
            ctx.waitTicks(2);
            ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(2);
            ctx.getInput().typeChars("Inventory Profiles");
            ctx.waitTicks(15);
        } else {
            log("mods screen: no search box");
        }
        ctx.runOnClient(mc -> widgets(mc.gui.screen(), "mods screen"));
        ctx.takeScreenshot("refill_m2_mods_list");
        // The mod's settings, opened the way Mod Menu's settings button opens them
        ctx.setScreen(() -> {
            try {
                return (Screen) cls("com.terraformersmc.modmenu.ModMenu").getMethod("getConfigScreen", String.class, Screen.class)
                        .invoke(null, "inventoryprofilesnext", new PauseScreen(true));
            } catch (ReflectiveOperationException e) {
                log("ipn settings ERROR {}", e.toString());
                return null;
            }
        });
        ctx.waitTicks(15);
        ctx.runOnClient(mc -> log("ipn settings screen {}", mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName()));
        ctx.takeScreenshot("refill_m3_ipn_settings");
        int tab = ctx.computeOnClient(mc -> tab(mc.gui.screen(), "Auto Refill"));
        ctx.waitTicks(10);
        ctx.takeScreenshot("refill_m4_auto_refill");
        if (tab >= 0) {
            double[] mid = ctx.computeOnClient(mc -> new double[]{mc.getWindow().getWidth() / 2.0, mc.getWindow().getHeight() * 0.6});
            ctx.getInput().setCursorPos(mid[0], mid[1]);
            for (int i = 1; i <= 4; i++) {
                ctx.getInput().scroll(-4);
                ctx.waitTicks(8);
                ctx.takeScreenshot("refill_m5_auto_refill_scroll" + i);
            }
        }
        ctx.setScreen(() -> null);
        ctx.waitTicks(15);
        // IPN's own key in game: hold R, press C
        ctx.getInput().holdKey(InputConstants.KEY_R);
        ctx.waitTicks(3);
        ctx.getInput().pressKey(InputConstants.KEY_C);
        ctx.waitTicks(3);
        ctx.getInput().releaseKey(InputConstants.KEY_R);
        ctx.waitTicks(15);
        ctx.runOnClient(mc -> log("after holding R and pressing C the screen is {}", mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName()));
        ctx.takeScreenshot("refill_m6_key_r_c");
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
    }

    private static Screen screen(String className, Screen parent) {
        try {
            return (Screen) cls(className).getConstructor(Screen.class).newInstance(parent);
        } catch (ReflectiveOperationException e) {
            log("screen {} ERROR {}", className, e.toString());
            return null;
        }
    }

    private static void widgets(Screen s, String what) {
        if (s == null) {
            log("{}: no screen", what);
            return;
        }
        log("{}: {}", what, s.getClass().getName());
        for (var w : Screens.getWidgets(s))
            log("{} widget {} '{}' at {},{} size {}x{}", what, w.getClass().getSimpleName(), w.getMessage().getString(), w.getX(), w.getY(), w.getWidth(), w.getHeight());
    }

    /** Selects the settings tab with this label in IPN's settings screen; returns its index or -1. */
    private static int tab(Screen s, String label) {
        try {
            Class<?> base = cls("org.anti_ad.mc.common.gui.screen.ConfigScreenBase");
            if (!base.isInstance(s)) {
                log("tab: {} is not IPN's settings screen", s == null ? "none" : s.getClass().getName());
                return -1;
            }
            Field f = base.getDeclaredField("navigationButtonsInfo");
            f.setAccessible(true);
            List<?> info = (List<?>) f.get(s);
            int idx = -1;
            for (int i = 0; i < info.size(); i++) {
                Object name = info.get(i).getClass().getMethod("getFirst").invoke(info.get(i));
                log("settings tab {} '{}'", i, name);
                if (label.equals(String.valueOf(name)) || String.valueOf(name).endsWith("AutoRefillSettings")) idx = i;
            }
            if (idx >= 0) base.getMethod("setSelectedIndex", int.class).invoke(s, idx);
            log("selected tab {}", idx);
            return idx;
        } catch (ReflectiveOperationException e) {
            log("tab ERROR {}", e.toString());
            return -1;
        }
    }
}
