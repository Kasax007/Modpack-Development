package net.kasax.dcfixes.mixin.decocraft;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Stops the endless loop of Decocraft 4.0.3 between a sink and a filler block below it.
 *
 * <p>A sink ({@code rest_on_below}) asks for the collision shape of the block below it ({@code restOffset}). When that
 * block is a filler, the filler answers with the shape of its master; when the master is the sink itself, the sink
 * asks again, without end. Decocraft's footprint repair lays such fillers when a chunk loads, so a sink on a counter can
 * crash the server with a StackOverflowError every time its chunk loads (tested on 18.12.2026). When the rest offset of
 * a position is asked for again while it is still being worked out, this answers 0 (the sink stands on its block).
 * Sinks on other blocks or on other sinks (different positions) work as before.
 */
@Mixin(targets = "com.razz.decocraft.common.blocks.DecoAnimatedBlock")
public abstract class DecoRestOffsetGuardMixin {
	private static final ThreadLocal<Set<BlockPos>> DCFIXES_BUSY = ThreadLocal.withInitial(HashSet::new);

	@WrapMethod(method = "restOffset")
	private double dcfixes$noLoop(BlockGetter level, BlockPos pos, Operation<Double> original) {
		if (pos == null) {
			return original.call(level, pos);
		}
		Set<BlockPos> busy = DCFIXES_BUSY.get();
		BlockPos key = pos.immutable();
		if (!busy.add(key)) {
			return 0.0;
		}
		try {
			return original.call(level, pos);
		} finally {
			busy.remove(key);
		}
	}
}
