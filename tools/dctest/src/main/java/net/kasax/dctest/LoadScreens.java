package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.GenericWaitingScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/**
 * The loading screens with the pack's FancyMenu layouts (tools/loading_layouts.py): each screen is opened from the
 * title screen and photographed, at the window size and GUI scale of the run. The connect screen is a real connection
 * attempt to a closed port, so it is followed by the real disconnected screen. -Pscene=loadscreens. Lines:
 * [loadscreens] shot NAME CLASS.
 */
public class LoadScreens {
    static void log(String f, Object... a) { PackTest.LOG.info("[loadscreens] " + f, a); }

    static void shot(ClientGameTestContext ctx, String name) {
        ctx.waitTicks(10);
        String cls = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName());
        log("shot {} {}", name, cls);
        ctx.takeScreenshot("ls_" + name);
    }

    static void run(ClientGameTestContext ctx) {
        ctx.setScreen(() -> new LevelLoadingScreen(new LevelLoadTracker(), LevelLoadingScreen.Reason.OTHER));
        shot(ctx, "level_loading");
        ctx.setScreen(() -> new GenericMessageScreen(Component.translatable("menu.savingLevel")));
        shot(ctx, "saving");
        ctx.setScreen(() -> {
            ProgressScreen p = new ProgressScreen(true);
            p.progressStartNoAbort(Component.translatable("menu.generatingTerrain"));
            return p;
        });
        shot(ctx, "progress");
        ctx.setScreen(() -> GenericWaitingScreen.createWaitingWithoutButton(Component.literal("Dreamcraft"), Component.translatable("menu.working")));
        shot(ctx, "waiting");
        ctx.setScreen(() -> new TitleScreen());
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("127.0.0.1:1"),
                new ServerData("Dreamcraft test", "127.0.0.1:1", ServerData.Type.OTHER), false, null));
        ctx.waitTicks(1);
        ctx.takeScreenshot("ls_connect");
        String connectCls = ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName());
        log("shot connect {}", connectCls);
        ctx.waitFor(mc -> mc.gui.screen() instanceof DisconnectedScreen, 20 * 60);
        shot(ctx, "disconnected");
        ctx.setScreen(() -> new TitleScreen());
        ctx.waitTicks(20);
        log("done");
    }
}
