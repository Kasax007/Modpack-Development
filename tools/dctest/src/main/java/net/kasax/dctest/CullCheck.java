package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.joml.Vector3fc;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Scene cullcheck: goes through every state of every block of the pack and asks the renderer's own rule (More Culling, if it is installed, else the
 * game's) whether a stone block beside it loses the face that touches it, although the model leaves gaps there: then one looks through the ground.
 * One line per block: [cull] HOLE id sides, largest gap, number of states. Ends with [cull] RESULT.
 */
public class CullCheck {
    static final int N = 16;

    record Two(BlockPos a, BlockState sa, BlockPos b, BlockState sb) implements BlockGetter {
        @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
        @Override public BlockState getBlockState(BlockPos p) { return p.equals(a) ? sa : p.equals(b) ? sb : Blocks.AIR.defaultBlockState(); }
        @Override public FluidState getFluidState(BlockPos p) { return Fluids.EMPTY.defaultFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinY() { return -64; }
    }

    static float axis(Vector3fc v, Direction.Axis a) { return a == Direction.Axis.X ? v.x() : a == Direction.Axis.Y ? v.y() : v.z(); }

    /** which part of the face on side d stays open (0 = closed by opaque pixels everywhere) */
    static float gap(List<BakedQuad> quads, Direction d) {
        Direction.Axis n = d.getAxis(), u = n == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X, v = n == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
        float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        boolean[] closed = new boolean[N * N];
        for (BakedQuad q : quads) {
            if (q.direction() != d) continue;
            boolean on = true;
            for (int i = 0; i < 4; i++) on &= Math.abs(axis(q.position(i), n) - plane) < 2e-3;
            if (!on) continue;
            float x0 = axis(q.position(0), u), y0 = axis(q.position(0), v), ax = axis(q.position(1), u) - x0, ay = axis(q.position(1), v) - y0,
                    bx = axis(q.position(3), u) - x0, by = axis(q.position(3), v) - y0, det = ax * by - ay * bx;
            if (Math.abs(det) < 1e-9) continue;
            float u0 = UVPair.unpackU(q.packedUV(0)), v0 = UVPair.unpackV(q.packedUV(0)), ua = UVPair.unpackU(q.packedUV(1)) - u0, va = UVPair.unpackV(q.packedUV(1)) - v0,
                    ub = UVPair.unpackU(q.packedUV(3)) - u0, vb = UVPair.unpackV(q.packedUV(3)) - v0;
            TextureAtlasSprite sp = q.materialInfo().sprite();
            SpriteContents c = sp.contents();
            for (int i = 0; i < N * N; i++) {
                if (closed[i]) continue;
                float px = (i % N + .5f) / N - x0, py = (i / N + .5f) / N - y0, s = (px * by - py * bx) / det, t = (ax * py - ay * px) / det;
                if (s < 0 || s > 1 || t < 0 || t > 1) continue;
                int tx = Math.clamp((int) ((u0 + s * ua + t * ub - sp.getU0()) / (sp.getU1() - sp.getU0()) * c.width()), 0, c.width() - 1);
                int ty = Math.clamp((int) ((v0 + s * va + t * vb - sp.getV0()) / (sp.getV1() - sp.getV0()) * c.height()), 0, c.height() - 1);
                boolean clear;
                try { clear = c.isTransparent(0, tx, ty); } catch (Throwable e) { clear = false; }
                if (!clear) closed[i] = true;
            }
        }
        int open = 0;
        for (boolean b : closed) if (!b) open++;
        return open / (float) (N * N);
    }

    static final class Found { float gap; int states; boolean occludes, noQuads; final java.util.TreeSet<String> sides = new java.util.TreeSet<>(); String example = ""; }

    /** in a world, as the step {"call": "net.kasax.dctest.CullCheck#scan"}: then the tags of the world's data packs count, too */
    public static void scan() {
        scan(net.minecraft.client.Minecraft.getInstance());
    }

    static void run(ClientGameTestContext ctx) {
        ctx.runOnClient(CullCheck::scan);
    }

    private static void scan(net.minecraft.client.Minecraft mc) {
        {
            Method rule = null;
            try {
                rule = Class.forName("ca.fxco.moreculling.utils.CullingUtils").getMethod("shouldDrawSideCulling", BlockState.class, BlockState.class,
                        BlockGetter.class, BlockPos.class, Direction.class, BlockPos.class);
            } catch (ReflectiveOperationException e) {
                PackTest.LOG.info("[cull] More Culling is not installed: the game's own rule");
            }
            BlockStateModelSet models = mc.getModelManager().getBlockStateModelSet();
            BlockState stone = Blocks.STONE.defaultBlockState();
            BlockPos here = new BlockPos(0, 64, 0);
            Map<String, Found> bad = new TreeMap<>();
            Map<BlockStateModel, float[]> known = new HashMap<>();
            int states = 0, hidden = 0, errors = 0;
            for (Block b : BuiltInRegistries.BLOCK) for (BlockState st : b.getStateDefinition().getPossibleStates()) {
                if (st.isAir()) continue;
                states++;
                BlockStateModel model = null;
                float[] g = null;
                for (Direction d : Direction.values()) {
                    BlockPos beside = here.relative(d);
                    boolean drawn;
                    try {
                        drawn = rule == null ? Block.shouldRenderFace(stone, st, d.getOpposite())
                                : (boolean) rule.invoke(null, stone, st, new Two(here, st, beside, stone), beside, d.getOpposite(), here);
                    } catch (Throwable e) {
                        if (errors++ < 5) PackTest.LOG.info("[cull] error with {}: {}", st, String.valueOf(e.getCause() == null ? e : e.getCause()));
                        continue;
                    }
                    if (drawn) continue;
                    hidden++;
                    if (model == null) {
                        model = models.get(st);
                        g = known.computeIfAbsent(model, m -> { float[] f = new float[7]; java.util.Arrays.fill(f, -1); return f; });
                    }
                    if (g[d.ordinal()] < 0) {
                        List<BlockStateModelPart> parts = new ArrayList<>();
                        List<BakedQuad> quads = new ArrayList<>();
                        try {
                            model.collectParts(RandomSource.create(42), parts);
                            for (BlockStateModelPart p : parts) { quads.addAll(p.getQuads(d)); quads.addAll(p.getQuads(null)); }
                        } catch (Throwable e) {
                            if (errors++ < 5) PackTest.LOG.info("[cull] error with the model of {}: {}", st, e.toString());
                        }
                        g[d.ordinal()] = gap(quads, d);
                        if (!quads.isEmpty()) g[6] = 1;
                    }
                    if (g[d.ordinal()] > .004f) {
                        String id = BuiltInRegistries.BLOCK.getKey(b).toString();
                        Found f = bad.computeIfAbsent(id, k -> new Found());
                        if (g[d.ordinal()] > f.gap) { f.gap = g[d.ordinal()]; f.example = st.toString().replaceAll("^Block\\{.*?\\}", ""); }
                        f.states++;
                        f.sides.add(d.getName());
                        f.occludes |= st.canOcclude();
                        f.noQuads |= g[6] < 0 || st.getRenderShape() == RenderShape.INVISIBLE;
                    }
                }
            }
            for (Map.Entry<String, Found> e : bad.entrySet()) {
                Found f = e.getValue();
                PackTest.LOG.info("[cull] HOLE {} sides {} open {}% faces {} {}{} {}", e.getKey(), f.sides, Math.round(f.gap * 100), f.states,
                        f.occludes ? "own-setting" : "more-culling", f.noQuads ? " no-model" : "", f.example);
            }
            PackTest.LOG.info("[cull] RESULT blocks {} states {} hidden faces {} blocks with holes {} errors {}", BuiltInRegistries.BLOCK.size(), states, hidden, bad.size(), errors);
        }
    }
}
