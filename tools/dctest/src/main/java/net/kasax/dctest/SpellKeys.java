package net.kasax.dctest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.core.Holder;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Spell Engine and the hotbar keys (Discord question, 15.12.2026): "when I try to change to my sword I just use the
 * ability". Spell Engine puts the spells of the held weapon on "Spell Hotbar Slot 1-9". Those key mappings are unbound
 * by default and then fall back to the vanilla hotbar keys 1-9 (client config spell_hotbar_N_defer = HOTBAR_KEY_N),
 * and a hotbar key that belongs to a spell no longer selects its slot.
 *
 * The scene lists every item that brings spells (main hand), then, with one weapon whose spells sit on number keys:
 * A) default: press the number key of a spell slot, B) Spell Hotbar Slot keys bound to own keys, C) fallback set to
 * NONE in the config, D) the "Bypass Spell Hotbar" key held. It logs the selected hotbar slot after every press and
 * takes screenshots, also of Controls > Key Binds at the Spell Engine entries. Lines start with "[spellkeys]".
 */
public class SpellKeys {
    static void log(String f, Object... a) { PackTest.LOG.info("[spellkeys] " + f, a); }

    static Class<?> cls(String n) throws ClassNotFoundException { return Class.forName(n, true, SpellKeys.class.getClassLoader()); }

    /** The current spell hotbar: spell (or item) @ key mapping name = key. */
    static List<String> hotbar(Minecraft mc) {
        List<String> out = new ArrayList<>();
        try {
            Class<?> sh = cls("net.spell_engine.client.input.SpellHotbar");
            Object inst = sh.getField("INSTANCE").get(null);
            List<?> slots = (List<?>) sh.getField("slots").get(inst);
            for (Object slot : slots) {
                Object spell = slot.getClass().getMethod("spell").invoke(slot);
                Object stack = slot.getClass().getMethod("itemStack").invoke(slot);
                Object kb = slot.getClass().getMethod("getKeyBinding", Options.class).invoke(slot, mc.options);
                String what = spell != null ? ((Holder<?>) spell).unwrapKey().map(k -> {
                    String s = k.toString();
                    int i = s.lastIndexOf(" / ");
                    return i >= 0 ? s.substring(i + 3, s.length() - 1) : s;
                }).orElse("?") : "item " + stack;
                String key = kb == null ? "no key" : ((KeyMapping) kb).getName() + "=" + ((KeyMapping) kb).getTranslatedKeyMessage().getString();
                out.add(what + " @ " + key);
            }
        } catch (ReflectiveOperationException e) {
            out.add("ERROR " + e);
        }
        return out;
    }

    static KeyMapping seKey(String field) throws ReflectiveOperationException {
        return (KeyMapping) cls("net.spell_engine.client.input.Keybindings").getField(field).get(null);
    }

    static Object seConfig() throws ReflectiveOperationException {
        return cls("net.spell_engine.client.SpellEngineClient").getField("config").get(null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void setDefer(int slot, String value) throws ReflectiveOperationException {
        Object cfg = seConfig();
        var f = cfg.getClass().getField("spell_hotbar_" + slot + "_defer");
        f.set(cfg, Enum.valueOf((Class) f.getType(), value));
    }

    static int selected(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
    }

    /** The spells of the current spell hotbar that are cooling down on the client. */
    static List<String> cooling(Minecraft mc) {
        List<String> out = new ArrayList<>();
        try {
            Object cdm = mc.player.getClass().getMethod("getCooldownManager").invoke(mc.player);
            var isCooling = cdm.getClass().getMethod("isCoolingDown", Holder.class);
            Class<?> sh = cls("net.spell_engine.client.input.SpellHotbar");
            for (Object slot : (List<?>) sh.getField("slots").get(sh.getField("INSTANCE").get(null))) {
                Object spell = slot.getClass().getMethod("spell").invoke(slot);
                if (spell != null && (Boolean) isCooling.invoke(cdm, spell)) out.add(((Holder<?>) spell).unwrapKey().map(Object::toString).orElse("?"));
            }
        } catch (ReflectiveOperationException e) {
            out.add("ERROR " + e);
        }
        return out;
    }

    static Object identifierOf(Object resourceKey) throws ReflectiveOperationException {
        for (String n : new String[]{"identifier", "location"}) {
            try { return resourceKey.getClass().getMethod(n).invoke(resourceKey); } catch (NoSuchMethodException ignored) { }
        }
        throw new NoSuchMethodException("ResourceKey id");
    }

    /** Clear the Spell Engine cooldowns of all spells (client and server), so the next press can cast again. */
    static void clearCooldowns(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext srv) {
        List<Object> ids = ctx.computeOnClient(mc -> {
            List<Object> l = new ArrayList<>();
            try {
                Object cdm = mc.player.getClass().getMethod("getCooldownManager").invoke(mc.player);
                var remove = cdm.getClass().getMethod("remove", net.minecraft.resources.Identifier.class);
                var reg = mc.player.registryAccess();
                for (var r : reg.registries().toList()) {
                    if (!r.key().toString().contains("spell_engine:spell")) continue;
                    for (var k : r.value().registryKeySet()) {
                        Object id = identifierOf(k);
                        l.add(id);
                        remove.invoke(cdm, id);
                    }
                }
            } catch (ReflectiveOperationException e) {
                log("clear cooldowns (client): {}", e.toString());
            }
            return l;
        });
        srv.runOnServer(server -> {
            try {
                for (var p : server.getPlayerList().getPlayers()) {
                    Object cdm = p.getClass().getMethod("getCooldownManager").invoke(p);
                    var remove = cdm.getClass().getMethod("remove", net.minecraft.resources.Identifier.class);
                    for (Object id : ids) remove.invoke(cdm, id);
                }
            } catch (ReflectiveOperationException e) {
                log("clear cooldowns (server): {}", e.toString());
            }
        });
        ctx.waitTicks(5);
    }

    /** Press a key the way a player taps it, then report which hotbar slot is selected and which spell started. */
    static String press(ClientGameTestContext ctx, int key, String label) {
        int before = selected(ctx);
        List<String> coolingBefore = ctx.computeOnClient(SpellKeys::cooling);
        ctx.getInput().pressKey(key);
        ctx.waitTicks(2);
        String casting = ctx.computeOnClient(mc -> {
            try {
                Object proc = mc.player.getClass().getMethod("getSpellCastProcess").invoke(mc.player);
                return proc == null ? "" : "casting";
            } catch (ReflectiveOperationException e) {
                return "cast state unknown (" + e.getClass().getSimpleName() + ")";
            }
        });
        ctx.waitTicks(6);
        List<String> started = new ArrayList<>(ctx.computeOnClient(SpellKeys::cooling));
        started.removeAll(coolingBefore);
        int after = selected(ctx);
        String r = label + ": slot " + (before + 1) + " -> " + (after + 1)
                + (started.isEmpty() && casting.isEmpty() ? ", no spell" : ", spell: " + casting + " " + started);
        log("{}", r);
        ctx.waitTicks(30); // let a short cast finish before the next press
        return r;
    }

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
            srv.runCommand("tp @p 2.5 100 0.5 -90 0");
            srv.runCommand("clear @p");
            srv.runCommand("effect give @p minecraft:resistance infinite 4 true");
            srv.runCommand("effect give @p minecraft:saturation infinite 1 true");
            ctx.waitTicks(40);

            // Key bindings of the pack: who uses which key (to suggest free keys), and the Spell Engine ones.
            ctx.runOnClient(mc -> {
                TreeSet<String> used = new TreeSet<>();
                for (KeyMapping km : mc.options.keyMappings) {
                    String cur = km.saveString();
                    used.add(cur);
                    if (km.getName().startsWith("keybindings.spell_engine") || km.getName().startsWith("key.hotbar"))
                        log("binding {} = {} ({}), default {}", km.getName(), cur, km.getTranslatedKeyMessage().getString(), km.getDefaultKey().getName());
                }
                List<String> free = new ArrayList<>();
                for (char c = 'a'; c <= 'z'; c++) if (!used.contains("key.keyboard." + c)) free.add(String.valueOf(c));
                for (String m : List.of("key.mouse.4", "key.mouse.5", "key.mouse.middle", "key.keyboard.left.alt", "key.keyboard.caps.lock"))
                    if (!used.contains(m)) free.add(m);
                log("free keys (no binding of any mod): {}", free);
                for (KeyMapping km : mc.options.keyMappings) {
                    String cur = km.saveString();
                    if (cur.matches("key\\.keyboard\\.[a-z]") || cur.startsWith("key.mouse.4") || cur.startsWith("key.mouse.5"))
                        log("used: {} = {}", cur, km.getName());
                }
            });

            // 1) Every item that brings spells in the main hand.
            List<String> candidates = ctx.computeOnClient(mc -> {
                List<String> l = new ArrayList<>();
                for (Item item : BuiltInRegistries.ITEM) {
                    for (TypedDataComponent<?> c : item.components()) {
                        var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(c.type());
                        if (id != null && id.getNamespace().equals("spell_engine")) {
                            l.add(BuiltInRegistries.ITEM.getKey(item).toString());
                            break;
                        }
                    }
                }
                return l;
            });
            log("{} items with spell_engine components", candidates.size());
            Map<String, List<String>> bars = new LinkedHashMap<>();
            String weapon = null;
            int bestNumberKeys = 0;
            for (String id : candidates) {
                srv.runCommand("item replace entity @p weapon.mainhand with " + id);
                ctx.waitTicks(3);
                List<String> bar = ctx.computeOnClient(SpellKeys::hotbar);
                if (bar.isEmpty()) continue;
                bars.put(id, bar);
                long numberKeys = bar.stream().filter(s -> s.contains("key.hotbar.")).count();
                log("item {}: {}", id, bar);
                boolean melee = id.contains("sword") || id.contains("axe") || id.contains("dagger") || id.contains("sickle")
                        || id.contains("glaive") || id.contains("hammer") || id.contains("mace") || id.contains("spear") || id.contains("claymore");
                if (numberKeys > bestNumberKeys || (numberKeys == bestNumberKeys && numberKeys > 0 && melee && weapon != null && !weapon.matches(".*(sword|axe|dagger|sickle|glaive|hammer|mace|spear|claymore).*"))) {
                    bestNumberKeys = (int) numberKeys;
                    weapon = id;
                }
            }
            long onNumbers = bars.values().stream().filter(b -> b.stream().anyMatch(s -> s.contains("key.hotbar."))).count();
            log("{} items show a spell hotbar, {} of them put spells on the number keys", bars.size(), onNumbers);
            if (weapon == null) {
                log("no item puts spells on number keys - nothing to test");
                return;
            }
            log("test weapon {} ({} spells on number keys)", weapon, bestNumberKeys);

            // 2) Hotbar: the weapon in slot 1, swords in slots 2-9.
            srv.runCommand("clear @p");
            ctx.waitTicks(5);
            ctx.getInput().pressKey(InputConstants.KEY_1);
            ctx.waitTicks(5);
            srv.runCommand("item replace entity @p hotbar.0 with " + weapon);
            String[] swords = {"minecraft:iron_sword", "minecraft:diamond_sword", "minecraft:golden_sword", "minecraft:stone_sword",
                    "minecraft:wooden_sword", "minecraft:netherite_sword", "minecraft:iron_axe", "minecraft:bow"};
            for (int i = 0; i < swords.length; i++) srv.runCommand("item replace entity @p hotbar." + (i + 1) + " with " + swords[i]);
            ctx.waitTicks(20);
            log("A) default hotbar with {}: {}", weapon, ctx.computeOnClient(SpellKeys::hotbar));
            ctx.takeScreenshot("sk_01_default_hotbar");
            List<String> results = new ArrayList<>();
            int[] numberKeys = {InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4};
            for (int k = 0; k < numberKeys.length; k++) {
                ctx.getInput().pressKey(InputConstants.KEY_1);
                ctx.waitTicks(5);
                results.add(press(ctx, numberKeys[k], "A) default, key " + (k + 2)));
                if (k == 0) ctx.takeScreenshot("sk_02_default_after_key2");
            }
            // Scroll wheel still switches (it does not go through the hotbar keys).
            ctx.getInput().pressKey(InputConstants.KEY_1);
            ctx.waitTicks(5);
            int s0 = selected(ctx);
            ctx.getInput().scroll(-1);
            ctx.waitTicks(3);
            log("A) default, mouse wheel: slot {} -> {}", s0 + 1, selected(ctx) + 1);

            // D) the Bypass Spell Hotbar key (default key code 226) while pressing 2
            clearCooldowns(ctx, srv);
            ctx.getInput().pressKey(InputConstants.KEY_1);
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> {
                try {
                    KeyMapping bypass = seKey("bypass_spell_hotbar");
                    log("D) bypass key: {} ({}), default {}", bypass.saveString(), bypass.getTranslatedKeyMessage().getString(), bypass.getDefaultKey());
                    bypass.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LALT));
                    KeyMapping.resetMapping();
                } catch (ReflectiveOperationException e) {
                    log("D) bypass key: {}", e.toString());
                }
            });
            ctx.getInput().holdKey(InputConstants.KEY_LALT);
            ctx.waitTicks(2);
            results.add(press(ctx, InputConstants.KEY_2, "D) Bypass Spell Hotbar bound to Left Alt and held, key 2"));
            ctx.getInput().releaseKey(InputConstants.KEY_LALT);
            ctx.waitTicks(2);

            // B) own keys for the Spell Hotbar Slots: R? Combat Roll uses it, so take free letters from the dump (Z X C V B N),
            // set like a player does in Controls > Key Binds.
            ctx.runOnClient(mc -> {
                try {
                    int[] keys = {InputConstants.KEY_Z, InputConstants.KEY_X, InputConstants.KEY_C, InputConstants.KEY_V,
                            InputConstants.KEY_B, InputConstants.KEY_N, InputConstants.KEY_M, InputConstants.KEY_COMMA, InputConstants.KEY_PERIOD};
                    for (int i = 1; i <= 9; i++) seKey("spell_hotbar_" + i).setKey(InputConstants.Type.KEYBOARD.getOrCreate(keys[i - 1]));
                    KeyMapping.resetMapping();
                } catch (ReflectiveOperationException e) {
                    log("B) {}", e.toString());
                }
            });
            clearCooldowns(ctx, srv);
            ctx.getInput().pressKey(InputConstants.KEY_1);
            ctx.waitTicks(20);
            log("B) own keys: {}", ctx.computeOnClient(SpellKeys::hotbar));
            ctx.takeScreenshot("sk_03_own_keys_hotbar");
            for (int k = 0; k < numberKeys.length; k++) {
                ctx.getInput().pressKey(InputConstants.KEY_1);
                ctx.waitTicks(5);
                results.add(press(ctx, numberKeys[k], "B) own keys, key " + (k + 2)));
            }
            ctx.getInput().pressKey(InputConstants.KEY_1);
            ctx.waitTicks(5);
            clearCooldowns(ctx, srv);
            results.add(press(ctx, InputConstants.KEY_X, "B) own keys, key X (Spell Hotbar Slot 2)"));
            ctx.takeScreenshot("sk_04_own_keys_cast_x");
            ctx.getInput().pressKey(InputConstants.KEY_1);
            ctx.waitTicks(5);
            results.add(press(ctx, InputConstants.KEY_C, "B) own keys, key C (Spell Hotbar Slot 3)"));

            // C) no own keys, fallback NONE in the Spell Engine config
            ctx.runOnClient(mc -> {
                try {
                    for (int i = 1; i <= 9; i++) {
                        seKey("spell_hotbar_" + i).setKey(InputConstants.UNKNOWN);
                        setDefer(i, "NONE");
                    }
                    KeyMapping.resetMapping();
                } catch (ReflectiveOperationException e) {
                    log("C) {}", e.toString());
                }
            });
            clearCooldowns(ctx, srv);
            ctx.getInput().pressKey(InputConstants.KEY_1);
            ctx.waitTicks(20);
            log("C) fallback NONE: {}", ctx.computeOnClient(SpellKeys::hotbar));
            ctx.takeScreenshot("sk_05_fallback_none_hotbar");
            for (int k = 0; k < numberKeys.length; k++) {
                ctx.getInput().pressKey(InputConstants.KEY_1);
                ctx.waitTicks(5);
                results.add(press(ctx, numberKeys[k], "C) fallback NONE, key " + (k + 2)));
            }
            // back to the defaults for the screenshots of the menus
            ctx.runOnClient(mc -> {
                try {
                    for (int i = 1; i <= 9; i++) setDefer(i, "HOTBAR_KEY_" + i);
                } catch (ReflectiveOperationException e) {
                    log("reset {}", e.toString());
                }
            });

            // Controls > Key Binds like a player opens it (the Controlling mod replaces that screen and has a search box)
            ctx.setScreen(() -> new net.minecraft.client.gui.screens.options.controls.ControlsScreen(null, Minecraft.getInstance().options));
            ctx.waitTicks(10);
            double[] btn = ctx.computeOnClient(mc -> {
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(mc.gui.screen()))
                    if (w.getMessage().getString().startsWith("Key Binds"))
                        return new double[]{w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0, mc.getWindow().getGuiScale()};
                return null;
            });
            if (btn != null) {
                ctx.getInput().setCursorPos(btn[0] * btn[2], btn[1] * btn[2]);
                ctx.waitTicks(2);
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(15);
            } else {
                log("controls: no Key Binds button");
            }
            double[] box = ctx.computeOnClient(mc -> {
                var screen = mc.gui.screen();
                log("key binds screen {}", screen == null ? "null" : screen.getClass().getName());
                if (screen == null) return null;
                for (var w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen)) {
                    log("key binds widget {} '{}' at {},{}", w.getClass().getSimpleName(), w.getMessage().getString(), w.getX(), w.getY());
                    if (w instanceof net.minecraft.client.gui.components.EditBox)
                        return new double[]{w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0, mc.getWindow().getGuiScale()};
                }
                return null;
            });
            ctx.takeScreenshot("sk_06_key_binds");
            if (box != null) {
                ctx.getInput().setCursorPos(box[0] * box[2], box[1] * box[2]);
                ctx.waitTicks(2);
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(2);
                ctx.getInput().typeChars("spell hotbar");
                ctx.waitTicks(15);
                ctx.takeScreenshot("sk_07_key_binds_search");
            } else {
                log("key binds: no search box");
            }
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
            log("SUMMARY");
            for (String r : results) log("  {}", r);
        }
        log("done");
    }
}
