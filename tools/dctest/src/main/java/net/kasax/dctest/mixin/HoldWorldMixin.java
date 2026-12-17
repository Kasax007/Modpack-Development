package net.kasax.dctest.mixin;

import net.kasax.dctest.FilmState;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While FilmState.holdWorld is set (a filmed frame is read back from the GPU, during which the client game test lets
 * the game run a tick or two), the world stands still like under /tick freeze, on the server and the client alike
 * (same JVM): no world time, no entity ticks. Players are held by HoldPlayerMixin. Without this every filmed frame cost
 * extra game ticks and a 30 fps clip ran two to three times too fast. Ported from the Beach Craft harness.
 */
@Mixin(TickRateManager.class)
public class HoldWorldMixin {
    @Inject(method = "runsNormally", at = @At("HEAD"), cancellable = true)
    private void dctest$hold(CallbackInfoReturnable<Boolean> cir) {
        if (FilmState.holdWorld) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isEntityFrozen", at = @At("HEAD"), cancellable = true)
    private void dctest$holdEntity(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (FilmState.holdWorld) {
            cir.setReturnValue(!(entity instanceof Player));
        }
    }
}
