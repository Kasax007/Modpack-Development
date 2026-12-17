package net.kasax.dctest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Formations Overworld and Formations Nether (1.0.5, built for 1.21) register their data generators when
 * SuperMartijn642's Core Lib is loaded and the game runs in a development environment. Those generators still name
 * 1.21 intermediary classes (net.minecraft.class_1935), so the test client (a dev run) crashed at start. A player's
 * game and a server never call this method (FabricLoader#isDevelopmentEnvironment is false there): the harness skips
 * it as well.
 */
@Pseudo
@Mixin(targets = {"com.supermartijn642.formations.overworld.FormationsOverworld",
        "com.supermartijn642.formations.nether.FormationsNether"}, remap = false)
public class FormationsDevMixin {
    @Inject(method = "registerGenerators", at = @At("HEAD"), cancellable = true, remap = false)
    private static void dctest$likeProduction(CallbackInfo ci) {
        ci.cancel();
    }
}
