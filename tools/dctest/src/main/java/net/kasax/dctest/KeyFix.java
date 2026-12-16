package net.kasax.dctest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.impl.client.gametest.context.ClientGameTestContextImpl;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Test helper only. The game test snapshots the options when they are loaded and resets the game to that snapshot
 * before the test. Two problems with it:
 * - key mappings whose key had no name at that moment (or that came later) end up as null and the option reset
 *   crashes in InputConstants.getKey(null): fill those gaps with the current value;
 * - keys moved while the client starts (Quest Icons' key migrations run in CLIENT_STARTED) would be moved back in the
 *   game, while options.txt keeps them. A player's game has no such reset, so after every CLIENT_STARTED listener the
 *   snapshot takes the keys as they are then.
 */
public class KeyFix implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(KeyFix::fill);
        Identifier afterMods = Identifier.fromNamespaceAndPath("dctest", "after_mods");
        ClientLifecycleEvents.CLIENT_STARTED.addPhaseOrdering(Event.DEFAULT_PHASE, afterMods);
        ClientLifecycleEvents.CLIENT_STARTED.register(afterMods, KeyFix::takeKeys);
        ScreenEvents.BEFORE_INIT.register((mc, screen, w, h) -> fill(mc));
    }

    @SuppressWarnings("unchecked")
    static void fill(Minecraft mc) {
        try {
            Field f = ClientGameTestContextImpl.class.getDeclaredField("DEFAULT_GAME_OPTIONS");
            f.setAccessible(true);
            Map<String, Object> map = (Map<String, Object>) f.get(null);
            int fixed = 0;
            for (KeyMapping km : mc.options.keyMappings) {
                String k = "key_" + km.getName();
                if (map.get(k) == null) {
                    String v = km.saveString();
                    map.put(k, v != null ? v : "key.keyboard.unknown");
                    fixed++;
                }
            }
            if (fixed > 0) PackTest.LOG.info("[dctest] filled {} missing default key options", fixed);
        } catch (Exception e) {
            PackTest.LOG.warn("[dctest] key fix failed: {}", e.toString());
        }
    }

    /** The keys as they are after the client has started become the keys the game test resets to. */
    @SuppressWarnings("unchecked")
    static void takeKeys(Minecraft mc) {
        try {
            Field f = ClientGameTestContextImpl.class.getDeclaredField("DEFAULT_GAME_OPTIONS");
            f.setAccessible(true);
            Map<String, Object> map = (Map<String, Object>) f.get(null);
            int changed = 0;
            for (KeyMapping km : mc.options.keyMappings) {
                String k = "key_" + km.getName();
                String v = km.saveString();
                if (v != null && !v.equals(map.get(k))) {
                    map.put(k, v);
                    changed++;
                }
            }
            PackTest.LOG.info("[dctest] {} keys changed while the client started, the test keeps them", changed);
        } catch (Exception e) {
            PackTest.LOG.warn("[dctest] key snapshot failed: {}", e.toString());
        }
    }
}
