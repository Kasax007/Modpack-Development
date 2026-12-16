package net.kasax.dctest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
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
 * ability". Spell Engine puts the spells of the held weapon on a spell hotbar. The first spell goes on the right mouse
 * button when that is free; otherwise, and for every further spell, "Spell Hotbar Slot 1-9" is used. Those key mappings
 * are unbound by default and then fall back to the vanilla hotbar keys 1-9 (client config spell_hotbar_N_defer =
 * HOTBAR_KEY_N), and a hotbar key that belongs to a spell no longer selects its slot.
 *
 * Scenarios: 1) a dagger with a shield in the off hand (the ability moves to key 1), 2) bread or a torch in the off hand,
 * 3) a fire staff with a spell book of three spells. Each with the defaults, and for 1 and 3 with own keys for the Spell
 * Hotbar Slots, the fallback set to NONE and "Bypass Spell Hotbar" (Left Alt) held. It logs the selected hotbar slot
 * and the spell that started after every key press and takes screenshots, also of Controls > Key Binds searched for
 * "spell hotbar" (Controlling). -Pchecks=survey also lists the spell hotbar of every item. Lines start with "[spellkeys]".
 *
 * -Pchecks=cast only runs {@link #castChecks}: keys held for 4 ticks, the ability counted by its projectiles (results
 * 15.12.2026: key 1 casts with a shield in the off hand and keeps the dagger, an own key / Mouse 4 casts and 1 selects
 * the sword again, the mouse wheel always switches, Left Alt opens the Effortless Building radial menu, which releases
 * the bypass key). -Pchecks=book: a spell book adds its spells only in the Trinkets slot "spell/book", not in the off
 * hand (server option spell_container_from_offhand_any = false).
 *
 * -Pchecks=migrated (Dreamcraft V1.6.12): the keys after Quest Icons' key migration (pack_options.json
 * "key_migrations"), nothing bound here. -Pkeysexpect=binding=key,... names the key each binding must have at the
 * title screen; then, unless -Pchecks also has "keysonly", the abilities on the new keys: dagger + shield, X casts and
 * 1 selects the sword; fire staff + spell book, Z, Caps Lock and Mouse 4 cast slots 2-4 and 3 selects slot 3. Lines
 * "[spellkeys] CHECK ... PASS|FAIL" and "[spellkeys] RESULT".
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

    /**
     * Clear all Spell Engine cooldowns of the player (server, synced to the client). reset(null) also clears the group
     * cooldowns ("group:weapon" for the weapon skills), which removing the spell ids alone leaves running.
     */
    static void clearCooldowns(ClientGameTestContext ctx, TestServerContext srv) {
        srv.runOnServer(server -> {
            try {
                for (var p : server.getPlayerList().getPlayers()) {
                    Object cdm = casterCall(p, "getCooldownManager");
                    cdm.getClass().getMethod("reset", net.minecraft.resources.Identifier.class).invoke(cdm, (Object) null);
                }
            } catch (ReflectiveOperationException e) {
                log("clear cooldowns (server): {}", e.toString());
            }
        });
        ctx.waitTicks(5);
    }

    static Object casterCall(Object player, String method) throws ReflectiveOperationException {
        return cls("net.spell_engine.internals.casting.SpellCaster$Player").getMethod(method).invoke(player);
    }

    /** All spells cooling down for the player on the server (the cast really happened there). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static List<String> serverCooling(TestServerContext srv) {
        return srv.computeOnServer(server -> {
            List<String> out = new ArrayList<>();
            try {
                var p = server.getPlayerList().getPlayers().get(0);
                Object cdm = casterCall(p, "getCooldownManager");
                var isCooling = cdm.getClass().getMethod("isCoolingDown", Holder.class);
                for (var r : server.registryAccess().registries().toList()) {
                    if (!r.key().toString().contains("spell_engine:spell")) continue;
                    for (Object h : (Iterable<Object>) ((net.minecraft.core.Registry) r.value()).listElements()::iterator) {
                        if ((Boolean) isCooling.invoke(cdm, h))
                            out.add(((Holder<?>) h).unwrapKey().map(k -> { String t = k.toString(); int i = t.lastIndexOf(" / "); return i >= 0 ? t.substring(i + 3, t.length() - 1) : t; }).orElse("?"));
                    }
                }
            } catch (ReflectiveOperationException e) {
                out.add("ERROR " + e);
            }
            return out;
        });
    }

    static String hudError(Minecraft mc) {
        try {
            Class<?> hm = cls("net.spell_engine.client.gui.HudMessages");
            Object st = hm.getMethod("currentError").invoke(hm.getField("INSTANCE").get(null));
            if (st == null) return "";
            for (var f : st.getClass().getDeclaredFields()) {
                f.setAccessible(true);
                Object v = f.get(st);
                if (v instanceof net.minecraft.network.chat.Component c) return c.getString();
            }
            return String.valueOf(st);
        } catch (ReflectiveOperationException e) {
            return "hud ERROR " + e;
        }
    }

    /** Press a key the way a player taps it, then report which hotbar slot is selected and which spell was cast. */
    static String press(ClientGameTestContext ctx, TestServerContext srv, int key, String label) {
        int before = selected(ctx);
        List<String> coolingBefore = serverCooling(srv);
        ctx.getInput().pressKey(key);
        ctx.waitTicks(2);
        String casting = ctx.computeOnClient(mc -> {
            try {
                return casterCall(mc.player, "getSpellCastProcess") == null ? "" : "casting";
            } catch (ReflectiveOperationException e) {
                return "cast state unknown (" + e.getClass().getSimpleName() + ")";
            }
        });
        String hud = ctx.computeOnClient(SpellKeys::hudError);
        ctx.waitTicks(8);
        List<String> started = new ArrayList<>(serverCooling(srv));
        started.removeAll(coolingBefore);
        int after = selected(ctx);
        String r = label + ": slot " + (before + 1) + " -> " + (after + 1)
                + (started.isEmpty() && casting.isEmpty() ? ", no spell" : ", spell cast: " + casting + " " + started)
                + (hud.isEmpty() ? "" : ", HUD: " + hud);
        log("{}", r);
        if (coolingBefore.stream().anyMatch(x -> x.startsWith("ERROR"))) log("  cooldown check failed: {}", coolingBefore);
        ctx.waitTicks(30); // let a short cast finish before the next press
        return r;
    }

    /** Entity types near the player on the server (spell projectiles such as Fan of Knives show up here). */
    static Map<String, Integer> nearEntities(TestServerContext srv) {
        return srv.computeOnServer(server -> {
            Map<String, Integer> m = new LinkedHashMap<>();
            var p = server.getPlayerList().getPlayers().get(0);
            for (var e : p.level().getEntities(p, p.getBoundingBox().inflate(24))) {
                if (e instanceof net.minecraft.world.entity.item.ItemEntity) continue;
                m.merge(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), 1, Integer::sum);
            }
            return m;
        });
    }

    /**
     * Hold a key (or mouse button) for a few ticks like a quick tap of a player (pressKey releases within the same tick,
     * which Spell Engine never sees, because it casts while the key is down). Reports the slot change, the cast and the
     * spell entities that appeared.
     */
    static String tap(ClientGameTestContext ctx, TestServerContext srv, int key, boolean mouse, int ticks, String label) {
        int before = selected(ctx);
        List<String> coolingBefore = serverCooling(srv);
        Map<String, Integer> entBefore = nearEntities(srv);
        if (mouse) ctx.getInput().holdMouse(key); else ctx.getInput().holdKey(key);
        TreeSet<String> seen = new TreeSet<>();
        boolean casting = false;
        String hud = "";
        for (int t = 0; t < ticks; t++) {
            ctx.waitTicks(1);
            casting |= ctx.computeOnClient(mc -> {
                try {
                    return casterCall(mc.player, "getSpellCastProcess") != null;
                } catch (ReflectiveOperationException e) {
                    return false;
                }
            });
            String h = ctx.computeOnClient(SpellKeys::hudError);
            if (!h.isEmpty()) hud = h;
            nearEntities(srv).forEach((k, v) -> { if (v > entBefore.getOrDefault(k, 0)) seen.add(k); });
        }
        if (mouse) ctx.getInput().releaseMouse(key); else ctx.getInput().releaseKey(key);
        for (int t = 0; t < 8; t++) {
            ctx.waitTicks(1);
            nearEntities(srv).forEach((k, v) -> { if (v > entBefore.getOrDefault(k, 0)) seen.add(k); });
        }
        List<String> started = new ArrayList<>(serverCooling(srv));
        started.removeAll(coolingBefore);
        int after = selected(ctx);
        boolean cast = casting || !started.isEmpty() || !seen.isEmpty();
        String r = label + ": slot " + (before + 1) + " -> " + (after + 1)
                + (cast ? ", ABILITY USED (cooldown " + started + ", entities " + seen + (casting ? ", cast in progress" : "") + ")" : ", no ability")
                + (hud.isEmpty() ? "" : ", HUD: " + hud);
        log("{}", r);
        ctx.waitTicks(30);
        return r;
    }

    /** Which key mappings share a key with another one (the conflicts the Key Binds screen shows in red). */
    static void logKeyOwners(ClientGameTestContext ctx, String... keyNames) {
        ctx.runOnClient(mc -> {
            for (String k : keyNames) {
                List<String> owners = new ArrayList<>();
                for (KeyMapping km : mc.options.keyMappings) if (km.saveString().equals(k)) owners.add(km.getName());
                log("key {} is used by {}", k, owners);
            }
        });
    }

    /**
     * -Pchecks=cast: does the ability really fire on the number key and on an own key, and does the bypass on Left Alt
     * work (holding the keys for a few ticks)?
     */
    static void castChecks(ClientGameTestContext ctx, TestServerContext srv, List<String> results) {
        String weapon = "rogues:iron_dagger";
        logKeyOwners(ctx, "key.keyboard.left.alt", "key.keyboard.right.alt", "key.keyboard.caps.lock", "key.mouse.4", "key.mouse.5",
                "key.keyboard.x", "key.keyboard.z", "key.keyboard.v", "key.keyboard.r", "key.keyboard.g", "key.keyboard.c");
        // baseline: torch in the off hand, the ability is on the right mouse button
        clearCooldowns(ctx, srv);
        setup(ctx, srv, weapon, "minecraft:torch 16");
        log("C torch: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
        results.add(tap(ctx, srv, InputConstants.MOUSE_BUTTON_RIGHT, true, 4, "C1 dagger + torch, right mouse button held 4 ticks"));
        // shield in the off hand: key 1 casts instead of selecting the sword
        clearCooldowns(ctx, srv);
        setup(ctx, srv, weapon, "minecraft:shield");
        log("C shield: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
        results.add(tap(ctx, srv, InputConstants.KEY_1, false, 4, "C2 dagger + shield, default, key 1 held 4 ticks"));
        // the mouse wheel still switches items while 1 is taken by the ability
        clearCooldowns(ctx, srv);
        select(ctx, 1);
        int wb = selected(ctx);
        ctx.getInput().scroll(1.0);
        ctx.waitTicks(5);
        int wa = selected(ctx);
        String wheel = "C7 dagger + shield, default, mouse wheel one step up: slot " + (wb + 1) + " -> " + (wa + 1);
        log("{}", wheel);
        results.add(wheel);
        // Left Alt held, then key 1
        clearCooldowns(ctx, srv);
        select(ctx, 1);
        ctx.getInput().holdKey(InputConstants.KEY_LALT);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            try {
                var screen = mc.gui.screen();
                log("Left Alt held: bypass isDown={}, screen {}", seKey("bypass_spell_hotbar").isDown(), screen == null ? "none" : screen.getClass().getName());
            } catch (ReflectiveOperationException e) {
                log("bypass: {}", e.toString());
            }
        });
        ctx.takeScreenshot("sk_08_left_alt_held");
        results.add(tap(ctx, srv, InputConstants.KEY_1, false, 4, "C3 dagger + shield, Left Alt held, key 1 held 4 ticks"));
        ctx.getInput().releaseKey(InputConstants.KEY_LALT);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            var screen = mc.gui.screen();
            log("Left Alt released: screen {}", screen == null ? "none" : screen.getClass().getName());
        });
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
        // own keys: X casts, 1 selects the sword
        int[] own = {InputConstants.KEY_X, InputConstants.KEY_Z, InputConstants.KEY_CAPSLOCK, InputConstants.KEY_V,
                InputConstants.KEY_B, InputConstants.KEY_N, InputConstants.KEY_M, InputConstants.KEY_COMMA, InputConstants.KEY_PERIOD};
        clearCooldowns(ctx, srv);
        bindSpellKeys(ctx, own);
        select(ctx, 1);
        ctx.waitTicks(5);
        log("C shield, own keys: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
        results.add(tap(ctx, srv, InputConstants.KEY_1, false, 4, "C4 dagger + shield, own keys, key 1 held 4 ticks"));
        clearCooldowns(ctx, srv);
        select(ctx, 1);
        results.add(tap(ctx, srv, InputConstants.KEY_X, false, 4, "C5 dagger + shield, own keys, key X held 4 ticks"));
        // Mouse 4 as Spell Hotbar Slot 1
        clearCooldowns(ctx, srv);
        ctx.runOnClient(mc -> {
            try {
                seKey("spell_hotbar_1").setKey(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_4));
                KeyMapping.resetMapping();
            } catch (ReflectiveOperationException e) {
                log("bind: {}", e.toString());
            }
        });
        select(ctx, 1);
        ctx.waitTicks(5);
        log("C shield, slot 1 on mouse 4: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
        results.add(tap(ctx, srv, InputConstants.MOUSE_BUTTON_4, true, 4, "C6 dagger + shield, Spell Hotbar Slot 1 on Mouse 4, Mouse 4 held 4 ticks"));
        bindSpellKeys(ctx, null);
    }

    /** Select a hotbar slot directly (the client syncs it to the server on the next tick), bypassing the number keys. */
    static void select(ClientGameTestContext ctx, int slot) {
        ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slot));
        ctx.waitTicks(5);
    }

    /** Put a spell book into the Trinkets slot "spell/book" (server side), like a player equips it. */
    static void equipBook(TestServerContext srv, String itemCommandArg) {
        srv.runCommand("item replace entity @p hotbar.8 with " + itemCommandArg);
        srv.runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var stack = p.getInventory().getItem(8).copy();
            p.getInventory().setItem(8, net.minecraft.world.item.ItemStack.EMPTY);
            try {
                Object att = cls("eu.pb4.trinkets.api.TrinketsApi").getMethod("getAttachment", net.minecraft.world.entity.LivingEntity.class).invoke(null, p);
                Object inv = att.getClass().getMethod("getInventory", String.class).invoke(att, "spell/book");
                if (inv == null) {
                    log("book: no trinket inventory spell/book, have {}", att.getClass().getMethod("getInventories").invoke(att));
                    return;
                }
                ((net.minecraft.world.Container) inv).setItem(0, stack);
                log("book: equipped {} with {}", stack, stack.getComponents());
            } catch (ReflectiveOperationException e) {
                log("book: {}", e.toString());
            }
        });
    }

    static void unequipBook(TestServerContext srv) {
        srv.runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().get(0);
            try {
                Object att = cls("eu.pb4.trinkets.api.TrinketsApi").getMethod("getAttachment", net.minecraft.world.entity.LivingEntity.class).invoke(null, p);
                Object inv = att.getClass().getMethod("getInventory", String.class).invoke(att, "spell/book");
                if (inv != null) ((net.minecraft.world.Container) inv).setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
            } catch (ReflectiveOperationException e) {
                log("book: {}", e.toString());
            }
        });
    }

    static void bindSpellKeys(ClientGameTestContext ctx, int[] keys) {
        ctx.runOnClient(mc -> {
            try {
                for (int i = 1; i <= 9; i++)
                    seKey("spell_hotbar_" + i).setKey(keys == null ? InputConstants.UNKNOWN : InputConstants.Type.KEYBOARD.getOrCreate(keys[i - 1]));
                KeyMapping.resetMapping();
            } catch (ReflectiveOperationException e) {
                log("bind: {}", e.toString());
            }
        });
    }

    static void fallback(ClientGameTestContext ctx, boolean none) {
        ctx.runOnClient(mc -> {
            try {
                for (int i = 1; i <= 9; i++) setDefer(i, none ? "NONE" : "HOTBAR_KEY_" + i);
            } catch (ReflectiveOperationException e) {
                log("fallback: {}", e.toString());
            }
        });
    }

    /** The common case of the question: a sword in slot 1, a weapon with an ability in slot 2, something in the off hand. */
    static void setup(ClientGameTestContext ctx, TestServerContext srv, String weapon, String offhand) {
        srv.runCommand("clear @p");
        String[] bar = {"minecraft:iron_sword", weapon, "minecraft:diamond_sword", "minecraft:golden_sword", "minecraft:stone_sword",
                "minecraft:wooden_sword", "minecraft:netherite_sword", "minecraft:iron_axe", "minecraft:torch"};
        for (int i = 0; i < bar.length; i++) srv.runCommand("item replace entity @p hotbar." + i + " with " + bar[i]);
        srv.runCommand("item replace entity @p weapon.offhand with " + (offhand == null ? "minecraft:air" : offhand));
        ctx.waitTicks(10);
        select(ctx, 1);
        ctx.waitTicks(10);
    }

    static final List<String> CHECKS = new ArrayList<>();

    static void check(String name, boolean ok, String details) {
        CHECKS.add((ok ? "PASS " : "FAIL ") + name);
        log("CHECK {} {}: {}", name, ok ? "PASS" : "FAIL", details);
    }

    /** -Pkeysexpect: every named binding has the named key (as in options.txt), in the game and in options.txt on disk. */
    static void keyChecks(ClientGameTestContext ctx) {
        String expect = System.getProperty("dc.keysexpect", "");
        Map<String, String> want = new LinkedHashMap<>();
        for (String pair : expect.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) want.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
        }
        Map<String, String> have = ctx.computeOnClient(mc -> {
            Map<String, String> m = new LinkedHashMap<>();
            for (KeyMapping km : mc.options.keyMappings) m.put(km.getName(), km.saveString());
            return m;
        });
        Map<String, String> onDisk = new LinkedHashMap<>();
        try {
            for (String line : java.nio.file.Files.readAllLines(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("options.txt"))) {
                if (!line.startsWith("key_")) continue;
                int c = line.lastIndexOf(':');
                if (c > 4) onDisk.put(line.substring(4, c), line.substring(c + 1));
            }
        } catch (java.io.IOException e) {
            log("options.txt: {}", e.toString());
        }
        for (var w : want.entrySet()) {
            String now = have.get(w.getKey()), saved = onDisk.get(w.getKey());
            check(w.getKey() + " is on " + w.getValue(), w.getValue().equals(now) && w.getValue().equals(saved),
                    "in the game " + now + ", in options.txt " + saved);
        }
        // no key other than unbound has two bindings outside the F3 combinations, among the keys the migration touches
        for (String k : List.of("key.keyboard.x", "key.keyboard.z", "key.keyboard.caps.lock", "key.mouse.4", "key.keyboard.period",
                "key.keyboard.minus", "key.keyboard.grave.accent", "key.keyboard.left.bracket")) {
            List<String> owners = ctx.computeOnClient(mc -> {
                List<String> o = new ArrayList<>();
                for (KeyMapping km : mc.options.keyMappings)
                    if (km.saveString().equals(k) && km.getCategory() != KeyMapping.Category.DEBUG) o.add(km.getName());
                return o;
            });
            check(k + " has at most one binding", owners.size() <= 1, owners.toString());
        }
        java.nio.file.Path journal = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("questsicons/applied_key_migrations.txt");
        String text;
        try {
            text = java.nio.file.Files.isRegularFile(journal) ? java.nio.file.Files.readString(journal) : "";
        } catch (java.io.IOException e) {
            text = "";
        }
        String id = System.getProperty("dc.keysid", "dreamcraft-spell-keys");
        check("the migration '" + id + "' is recorded as done", text.lines().anyMatch(l -> l.strip().equals(id)), journal + ": " + text.lines().filter(l -> !l.startsWith("#")).toList());
    }

    static void result() {
        long failed = CHECKS.stream().filter(c -> c.startsWith("FAIL")).count();
        log("RESULT {} {}/{} failed: {}", failed == 0 ? "PASS" : "FAIL", CHECKS.size() - failed, CHECKS.size(),
                CHECKS.stream().filter(c -> c.startsWith("FAIL")).map(c -> c.substring(5)).toList());
    }

    /** The abilities on the migrated keys (nothing bound by the test). */
    static void migratedCasts(ClientGameTestContext ctx, TestServerContext srv) {
        clearCooldowns(ctx, srv);
        setup(ctx, srv, "rogues:iron_dagger", "minecraft:shield");
        log("M dagger + shield: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
        ctx.takeScreenshot("sk_m1_dagger_shield");
        String r = tap(ctx, srv, InputConstants.KEY_X, false, 4, "M1 dagger + shield, X");
        check("X casts the dagger's ability (Spell Hotbar Slot 1) and keeps the dagger", r.contains("ABILITY USED") && r.contains("slot 2 -> 2"), r);
        clearCooldowns(ctx, srv);
        select(ctx, 1);
        r = tap(ctx, srv, InputConstants.KEY_1, false, 4, "M2 dagger + shield, key 1");
        check("key 1 selects the sword in slot 1 and casts nothing", r.contains("slot 2 -> 1") && r.contains("no ability"), r);
        clearCooldowns(ctx, srv);
        setup(ctx, srv, "wizards:staff_fire", null);
        // in survival each fire spell of the book costs a fire rune; without one the HUD says "Missing Fire Rune"
        srv.runCommand("item replace entity @p inventory.0 with runes:fire_stone 64");
        equipBook(srv, "spell_engine:spell_book[spell_engine:spell_container={access:\"MAGIC\",pool:\"wizards:fire\",slot:\"spell/book\",max_spell_count:3,spell_ids:[\"wizards:fire_breath\",\"wizards:fire_meteor\",\"wizards:fire_wall\"]}]");
        ctx.waitTicks(20);
        select(ctx, 1);
        ctx.waitTicks(10);
        log("M staff + book: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
        ctx.takeScreenshot("sk_m2_staff_book");
        Object[][] keys = {{InputConstants.KEY_Z, false, "Z", 2}, {InputConstants.KEY_CAPSLOCK, false, "Caps Lock", 3}, {InputConstants.MOUSE_BUTTON_4, true, "Mouse 4", 4}};
        for (Object[] k : keys) {
            clearCooldowns(ctx, srv);
            select(ctx, 1);
            r = tap(ctx, srv, (Integer) k[0], (Boolean) k[1], 4, "M staff + book, " + k[2]);
            check(k[2] + " casts a spell of the book (Spell Hotbar Slot " + k[3] + ") and keeps the staff", r.contains("ABILITY USED") && r.contains("slot 2 -> 2"), r);
        }
        clearCooldowns(ctx, srv);
        select(ctx, 1);
        r = tap(ctx, srv, InputConstants.KEY_3, false, 4, "M staff + book, key 3");
        check("key 3 selects slot 3 and casts nothing", r.contains("slot 2 -> 3") && r.contains("no ability"), r);
        unequipBook(srv);
    }

    static void run(ClientGameTestContext ctx) {
        String checks = System.getProperty("dc.checks", "");
        if (checks.contains("migrated")) {
            ctx.waitTicks(40);
            keyChecks(ctx);
            if (checks.contains("keysonly")) {
                result();
                return;
            }
        }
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
            ctx.runOnClient(mc -> mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN));
            ctx.waitTicks(40);
            ctx.runOnClient(mc -> {
                for (KeyMapping km : mc.options.keyMappings)
                    if (km.getName().startsWith("keybindings.spell_engine"))
                        log("binding {} = {} ({})", km.getName(), km.saveString(), km.getTranslatedKeyMessage().getString());
            });
            if (checks.contains("survey")) survey(ctx, srv);
            List<String> results = new ArrayList<>();
            if (checks.contains("book")) {
                // where does a spell book work: off hand (what two quests of "Paths of Power" say) or the Trinkets slot?
                String book = "spell_engine:spell_book[spell_engine:spell_container={access:\"MAGIC\",pool:\"wizards:fire\",slot:\"spell/book\",max_spell_count:3,spell_ids:[\"wizards:fire_breath\",\"wizards:fire_meteor\",\"wizards:fire_wall\"]}]";
                setup(ctx, srv, "wizards:staff_fire", null);
                log("B staff, no book: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
                srv.runCommand("item replace entity @p weapon.offhand with " + book);
                ctx.waitTicks(20);
                log("B staff, book in the off hand: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
                ctx.takeScreenshot("sk_09_book_offhand");
                srv.runCommand("item replace entity @p weapon.offhand with minecraft:air");
                equipBook(srv, book);
                ctx.waitTicks(20);
                log("B staff, book in the spell book slot: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
                ctx.takeScreenshot("sk_10_book_slot");
                ctx.runOnClient(mc -> mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
                ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
                ctx.waitTicks(15);
                ctx.takeScreenshot("sk_11_inventory");
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);
                unequipBook(srv);
                return;
            }
            if (checks.contains("migrated")) {
                migratedCasts(ctx, srv);
                result();
                ctx.runOnClient(mc -> mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
                return;
            }
            if (checks.contains("cast")) {
                castChecks(ctx, srv, results);
                log("SUMMARY");
                for (String r : results) log("  {}", r);
                ctx.runOnClient(mc -> mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
                return;
            }
            int[] own = {InputConstants.KEY_X, InputConstants.KEY_Z, InputConstants.KEY_CAPSLOCK, InputConstants.KEY_V,
                    InputConstants.KEY_B, InputConstants.KEY_N, InputConstants.KEY_M, InputConstants.KEY_COMMA, InputConstants.KEY_PERIOD};

            // 1) Shield in the off hand: the ability of the dagger moves from the right mouse button to key 1.
            String weapon = "rogues:iron_dagger";
            setup(ctx, srv, weapon, "minecraft:shield");
            log("1 shield: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
            ctx.takeScreenshot("sk_01_dagger_shield");
            results.add(press(ctx, srv, InputConstants.KEY_1, "1 dagger + shield, default, key 1 (sword is in slot 1)"));
            ctx.takeScreenshot("sk_02_dagger_shield_after_key1");
            select(ctx, 1);
            ctx.getInput().holdKey(InputConstants.KEY_LALT);
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> {
                try {
                    log("bypass held: isDown={}, key {}", seKey("bypass_spell_hotbar").isDown(), seKey("bypass_spell_hotbar").saveString());
                } catch (ReflectiveOperationException e) {
                    log("bypass: {}", e.toString());
                }
            });
            results.add(press(ctx, srv, InputConstants.KEY_1, "1 dagger + shield, Left Alt (Bypass Spell Hotbar) held, key 1"));
            ctx.getInput().releaseKey(InputConstants.KEY_LALT);
            ctx.waitTicks(2);
            // the same with the bypass on a letter key (G), to see whether Alt itself is the problem
            ctx.runOnClient(mc -> {
                try {
                    seKey("bypass_spell_hotbar").setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_G));
                    KeyMapping.resetMapping();
                } catch (ReflectiveOperationException e) {
                    log("bypass: {}", e.toString());
                }
            });
            select(ctx, 1);
            ctx.getInput().holdKey(InputConstants.KEY_G);
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> {
                try {
                    log("bypass G held: isDown={}", seKey("bypass_spell_hotbar").isDown());
                } catch (ReflectiveOperationException e) {
                    log("bypass: {}", e.toString());
                }
            });
            results.add(press(ctx, srv, InputConstants.KEY_1, "1 dagger + shield, Bypass Spell Hotbar on G and held, key 1"));
            ctx.getInput().releaseKey(InputConstants.KEY_G);
            ctx.runOnClient(mc -> {
                try {
                    seKey("bypass_spell_hotbar").setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LALT));
                    KeyMapping.resetMapping();
                } catch (ReflectiveOperationException e) {
                    log("bypass: {}", e.toString());
                }
            });
            ctx.waitTicks(2);
            // own key for Spell Hotbar Slot 1..9 (X, Z, Caps Lock, ...)
            clearCooldowns(ctx, srv);
            bindSpellKeys(ctx, own);
            select(ctx, 1);
            ctx.waitTicks(10);
            log("1 shield, own keys: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
            ctx.takeScreenshot("sk_03_dagger_shield_own_keys");
            results.add(press(ctx, srv, InputConstants.KEY_1, "1 dagger + shield, own keys, key 1"));
            select(ctx, 1);
            results.add(press(ctx, srv, InputConstants.KEY_X, "1 dagger + shield, own keys, key X (Spell Hotbar Slot 1)"));
            // fallback NONE, no own keys
            bindSpellKeys(ctx, null);
            fallback(ctx, true);
            clearCooldowns(ctx, srv);
            select(ctx, 1);
            ctx.waitTicks(10);
            log("1 shield, fallback NONE: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
            results.add(press(ctx, srv, InputConstants.KEY_1, "1 dagger + shield, fallback NONE, key 1"));
            fallback(ctx, false);

            // 2) Food in the off hand: same thing.
            clearCooldowns(ctx, srv);
            setup(ctx, srv, weapon, "minecraft:bread 16");
            log("2 bread: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
            results.add(press(ctx, srv, InputConstants.KEY_1, "2 dagger + bread, default, key 1"));
            // nothing usable in the off hand: the ability stays on the right mouse button
            clearCooldowns(ctx, srv);
            setup(ctx, srv, weapon, "minecraft:torch 16");
            log("2 torch: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
            results.add(press(ctx, srv, InputConstants.KEY_1, "2 dagger + torch, default, key 1"));

            // 3) A spell book with three spells and a fire staff: spells 2 and 3 on keys 2 and 3.
            clearCooldowns(ctx, srv);
            setup(ctx, srv, "wizards:staff_fire", null);
            equipBook(srv, "spell_engine:spell_book[spell_engine:spell_container={access:\"MAGIC\",pool:\"wizards:fire\",slot:\"spell/book\",max_spell_count:3,spell_ids:[\"wizards:fire_breath\",\"wizards:fire_meteor\",\"wizards:fire_wall\"]}]");
            ctx.waitTicks(20);
            select(ctx, 1);
            ctx.waitTicks(10);
            log("3 book: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
            ctx.takeScreenshot("sk_04_staff_book");
            results.add(press(ctx, srv, InputConstants.KEY_3, "3 staff + spell book, default, key 3 (diamond sword in slot 3)"));
            clearCooldowns(ctx, srv);
            bindSpellKeys(ctx, own);
            select(ctx, 1);
            ctx.waitTicks(10);
            log("3 book, own keys: hotbar {}", ctx.computeOnClient(SpellKeys::hotbar));
            ctx.takeScreenshot("sk_05_staff_book_own_keys");
            results.add(press(ctx, srv, InputConstants.KEY_3, "3 staff + spell book, own keys, key 3"));
            select(ctx, 1);
            results.add(press(ctx, srv, InputConstants.KEY_Z, "3 staff + spell book, own keys, key Z (Spell Hotbar Slot 2)"));
            bindSpellKeys(ctx, null);
            unequipBook(srv);

            // Controls > Key Binds (Controlling swaps in its own screen with a search box when the screen opens)
            ctx.runOnClient(mc -> mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
            ctx.setScreen(() -> new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(
                    new net.minecraft.client.gui.screens.options.controls.ControlsScreen(null, Minecraft.getInstance().options),
                    Minecraft.getInstance().options));
            ctx.waitTicks(15);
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

    /** Every item that brings spells in the main hand, with its spell hotbar (-Pchecks=survey). */
    static void survey(ClientGameTestContext ctx, TestServerContext srv) {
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
        int shown = 0, numbers = 0;
        for (String id : candidates) {
            srv.runCommand("item replace entity @p weapon.mainhand with " + id);
            ctx.waitTicks(3);
            List<String> bar = ctx.computeOnClient(SpellKeys::hotbar);
            if (bar.isEmpty()) continue;
            shown++;
            if (bar.stream().anyMatch(s -> s.contains("key.hotbar."))) numbers++;
            log("item {}: {}", id, bar);
        }
        log("survey: {} items with spell_engine components, {} show a spell hotbar, {} put spells on number keys", candidates.size(), shown, numbers);
    }
}
