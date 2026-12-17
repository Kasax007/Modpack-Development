package net.kasax.dctest.mixin;

import net.kasax.dctest.FilmState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Iris feeds the shader's time uniforms (frameTimeCounter, frameTime) from the wall clock. A filmed frame takes seconds
 * on the software renderer, so waving leaves, grass, water waves, lava and clouds of Complementary jumped seconds ahead
 * between two frames of a clip (jitter). While FilmState.clockNanos is set, Iris gets the film clock instead
 * (1/30 s per frame). Between takes the clock may advance at most 1/30 s per drawn frame (FilmState.filmClock), so the
 * shader never sees a jump. Pseudo: without Iris (shaders not installed) this mixin is skipped. require = 0: when an
 * Iris update changes the method, only this film feature drops out and the client (release check) still starts.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.SystemTimeUniforms$Timer", remap = false)
public class IrisClockMixin {
    @ModifyVariable(method = "beginFrame", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private long dctest$filmClock(long frameStartTime) {
        long c = FilmState.clockNanos;
        if (!FilmState.filmClock) return c >= 0 ? c : frameStartTime;
        long t;
        if (c >= 0) {
            t = c;
        } else {
            long last = FilmState.irisReal;
            long d = last < 0 ? FilmState.FRAME_NANOS : Math.max(0, Math.min(FilmState.FRAME_NANOS, frameStartTime - last));
            t = FilmState.irisNow + d;
        }
        FilmState.irisReal = frameStartTime;
        if (t > FilmState.irisNow) FilmState.irisNow = t;
        return FilmState.irisNow;
    }
}
