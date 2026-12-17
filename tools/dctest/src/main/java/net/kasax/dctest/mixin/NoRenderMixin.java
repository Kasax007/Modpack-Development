package net.kasax.dctest.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.kasax.dctest.FilmState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.ChunkLoadingRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SectionUpdateRenderState;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The client draws a frame on every tick. While a shot is filmed (and while a shot is set up), only the screenshots are
 * needed: skip drawing the per-tick frames (the screenshot renders its own frame). With shaders on the software
 * renderer a frame takes seconds, so this saves most of the time. The frame is still extracted (camera, picking, chunk
 * sections), only not drawn. Ported from the Beach Craft harness.
 *
 * <p>The extraction hands over work that only the drawing does: the chunks that were loaded or unloaded since the last
 * frame and the sections to rebuild (changed blocks). A skipped frame passes them on to the next frame, else they are
 * lost: chunks that arrive while frames are skipped (e.g. a whole area after a teleport) would never be drawn and
 * blocks changed meanwhile would keep their old look.
 */
@Mixin(Minecraft.class)
public class NoRenderMixin {
    private static long dctest$last;

    @WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render()V"))
    private void dctest$skipFrame(GameRenderer renderer, Operation<Void> original) {
        boolean skip = FilmState.skipFrames;
        if (skip && FilmState.readback && System.currentTimeMillis() - FilmState.readbackSince > FilmState.READBACK_MAX_MS) {
            skip = false;
            FilmState.readbackSince = System.currentTimeMillis();
            FilmState.readbackDraws++;
        }
        // throttle: the pause counts from the end of the last drawn frame (a shader frame takes longer than the pause)
        if (!skip && FilmState.throttleMs > 0 && System.currentTimeMillis() - dctest$last < FilmState.throttleMs) {
            skip = true;
        }
        if (skip) {
            if (FilmState.readback) FilmState.readbackSkipped++;
            dctest$keepLevelUpdates((Minecraft) (Object) this, renderer.gameRenderState());
            return;
        }
        original.call(renderer);
        FilmState.drawn++;
        dctest$last = System.currentTimeMillis();
    }

    private static void dctest$keepLevelUpdates(Minecraft mc, GameRenderState game) {
        if (!game.shouldRenderLevel || mc.level == null) {
            return;
        }
        LevelRenderState level = game.levelRenderState;
        for (SectionUpdateRenderState update : level.sectionUpdateRenderStates) {
            long node = update.sectionNode();
            mc.levelExtractor.setSectionDirty(SectionPos.x(node), SectionPos.y(node), SectionPos.z(node));
        }
        level.sectionUpdateRenderStates.clear();
        ChunkLoadingRenderState loading = level.chunkLoadingRenderState;
        ClientChunkCache cache = mc.level.getChunkSource();
        dctest$merge(loading.addedLoadedChunks, loading.removedLoadedChunks, cache.addedLoadedChunks(), cache.removedLoadedChunks());
        dctest$merge(loading.addedEmptySections, loading.removedEmptySections, cache.addedEmptySections(), cache.removedEmptySections());
        // the sets belong to the chunk cache, which clears them on its next flip
        loading.addedLoadedChunks = new LongOpenHashSet();
        loading.removedLoadedChunks = new LongOpenHashSet();
        loading.addedEmptySections = new LongOpenHashSet();
        loading.removedEmptySections = new LongOpenHashSet();
    }

    /** Older changes go under the newer ones: a chunk added then removed again stays removed, and the other way round. */
    private static void dctest$merge(LongOpenHashSet oldAdded, LongOpenHashSet oldRemoved, LongOpenHashSet added, LongOpenHashSet removed) {
        oldAdded.forEach((long node) -> {
            if (!removed.contains(node)) {
                added.add(node);
            }
        });
        oldRemoved.forEach((long node) -> {
            if (!added.contains(node)) {
                removed.add(node);
            }
        });
    }
}
