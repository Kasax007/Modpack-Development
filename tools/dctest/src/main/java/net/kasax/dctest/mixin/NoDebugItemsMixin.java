package net.kasax.dctest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Joining a real server (-Pserver): the test client runs in a dev environment, where WorldWeaver enables the
 * definitions marked "wover:dev_environment" (13 BetterEnd and 6 BetterNether debug items). The server does not have
 * them, so its join check refuses the client. With dc.server set, these definitions stay off like in a player's game;
 * -Pnodev does the same in singleplayer (the release check, so its registry dump is the server's and the players').
 */
@Mixin(targets = "de.ambertation.wover.core.impl.condition.DevEnvironment", remap = false)
public class NoDebugItemsMixin {
    @Inject(method = "test", at = @At("HEAD"), cancellable = true, remap = false)
    private void dctest$likeProduction(CallbackInfoReturnable<Boolean> cir) {
        if (!System.getProperty("dc.server", "").isEmpty() || Boolean.getBoolean("dc.nodev")) cir.setReturnValue(false);
    }
}
