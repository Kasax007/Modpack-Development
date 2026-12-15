package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.TreeMap;

/**
 * Quest Icons' loot crates in the real pack (report of 15.12.2026: "items aren't given from the loot crates unless you
 * already have them in your inventory"). Opens crates in survival with the real use key and logs what the server and
 * the client inventory hold afterwards and what lies on the ground. Log lines start with "[crates]"; the last one says
 * how many openings gave nothing. Run: {@code ./dcrun.sh crates -Pscene=crates}.
 */
final class Crates {
    private static final String[] TIERS = {"common", "rare", "epic", "legendary"};

    static void log(String f, Object... a) { PackTest.LOG.info("[crates] " + f, a); }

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
            srv.runCommand("tp @p 2.5 100 0.5 -90 -90");   // straight up at the sky: the use key uses the item in the hand
            srv.runCommand("effect give @p minecraft:resistance infinite 4 true");
            srv.runCommand("effect give @p minecraft:saturation infinite 1 true");
            ctx.waitTicks(40);
            log("Quest Icons {}", net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("questsicons")
                    .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("missing"));

            int empty = 0, emptyLost = 0, other = 0, otherLost = 0;
            // The case of the report: nothing of the loot in the inventory, one crate in the hand.
            for (String tier : TIERS) {
                for (int round = 1; round <= 3; round++) {
                    empty++;
                    if (!open(ctx, srv, tier + " #" + round + ", empty inventory", tier, 1, 0, new String[0])) emptyLost++;
                }
            }
            ctx.takeScreenshot("crates_01_after_empty_inventory");
            // A usual hotbar: tools and food in front of the crate.
            String[] tools = {"minecraft:iron_pickaxe", "minecraft:iron_axe", "minecraft:bread 12", "minecraft:torch 20"};
            for (String tier : TIERS) {
                other++;
                if (!open(ctx, srv, tier + ", crate behind tools in slot 5", tier, 1, 4, tools)) otherLost++;
            }
            // A stack of crates: every crate but the last keeps its slot filled.
            for (String tier : TIERS) {
                other++;
                if (!open(ctx, srv, tier + ", stack of 3, first crate", tier, 3, 0, new String[0])) otherLost++;
            }
            log("RESULT empty inventory, one crate: {} of {} openings gave nothing", emptyLost, empty);
            log("RESULT other cases: {} of {} openings gave nothing", otherLost, other);
        }
    }

    /**
     * Clears the inventory, puts {@code hotbar} into the first slots and {@code count} crates of {@code tier} into
     * {@code slot}, selects it with its hotbar key and presses the use key once. True when the opening gave something:
     * more items in the inventory (crates of this tier not counted) or new items on the ground.
     */
    private static boolean open(ClientGameTestContext ctx, TestServerContext srv, String what, String tier, int count, int slot, String[] hotbar) {
        String crate = "questsicons:" + tier + "_crate";
        srv.runCommand("kill @e[type=item]");
        srv.runCommand("clear @p");
        for (int i = 0; i < hotbar.length; i++) srv.runCommand("item replace entity @p hotbar." + i + " with " + hotbar[i]);
        srv.runCommand("item replace entity @p hotbar." + slot + " with " + crate + " " + count);
        ctx.waitTicks(5);
        ctx.getInput().pressKey(o -> o.keyHotbarSlots[slot]);
        ctx.waitTicks(5);
        Map<String, Integer> before = srv.computeOnServer(s -> items(player(s).getInventory(), crate));
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(15);
        Map<String, Integer> after = srv.computeOnServer(s -> items(player(s).getInventory(), crate));
        Map<String, Integer> client = ctx.computeOnClient(mc -> items(mc.player.getInventory(), crate));
        Map<String, Integer> ground = srv.computeOnServer(Crates::ground);
        int crates = srv.computeOnServer(s -> player(s).getInventory().countItem(BuiltInRegistries.ITEM.getValue(
                net.minecraft.resources.Identifier.parse(crate))));
        Map<String, Integer> gained = new TreeMap<>(after);
        before.forEach((k, v) -> gained.merge(k, -v, Integer::sum));
        gained.values().removeIf(v -> v == 0);
        boolean gave = gained.values().stream().anyMatch(v -> v > 0) || !ground.isEmpty();
        log("{}: {} | crates left {} | gained {} | ground {} | client {} | server {}", what, gave ? "GOT LOOT" : "NOTHING",
                crates, gained, ground, client.equals(after) ? "= server" : "DIFFERS " + client, after);
        return gave;
    }

    /** Item id -> count over the 36 main slots and the off hand; the crates of the opened tier are left out. */
    private static Map<String, Integer> items(Inventory inv, String crate) {
        Map<String, Integer> m = new TreeMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
            if (!id.equals(crate)) m.merge(id, st.getCount(), Integer::sum);
        }
        return m;
    }

    private static Map<String, Integer> ground(MinecraftServer s) {
        Map<String, Integer> m = new TreeMap<>();
        ServerPlayer p = player(s);
        for (ItemEntity e : s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(6))) {
            if (e.isAlive()) m.merge(BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).toString(), e.getItem().getCount(), Integer::sum);
        }
        return m;
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }
}
