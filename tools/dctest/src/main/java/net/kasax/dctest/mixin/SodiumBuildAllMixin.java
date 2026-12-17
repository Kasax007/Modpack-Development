package net.kasax.dctest.mixin;

import net.kasax.dctest.FilmState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * While filming, every Sodium terrain pass (the main view and the shader's shadow pass) builds its pending sections
 * before the frame is drawn, like "flawless frames" does for the main view only. Otherwise sections that only the
 * shadow pass sees were built a few at a time per drawn frame: settling never finished and shadows could pop in
 * during a shot. require = 0: when a Sodium update changes the method, only this film feature drops out and the
 * client (release check) still starts.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public class SodiumBuildAllMixin {
    @ModifyVariable(method = "updateChunks", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private boolean dctest$buildAll(boolean updateImmediately) {
        return updateImmediately || FilmState.buildAll;
    }
}
