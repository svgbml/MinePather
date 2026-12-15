package io.github.svgbml.minepather;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Blocks drawn, never placed (the ground trainer's station): each with the game's own block model, see-through
 * ({@link #ALPHA}), in a batch of its own; a see-through box in the block's map colour for a block with no plain model
 * (a chest, a bed) or if drawing models ever fails. The level is never changed, so the server sees nothing, and
 * nothing collides with them. A block that stands where the level already has a block (the run-up in the ground) gets
 * only its outline. {@link PathRender} draws the boxes and outlines; this draws the models.
 */
final class GhostBlocks {
    private GhostBlocks() {
    }

    /** At most this many blocks are shown. */
    static final int CAP = 4096;
    static final float ALPHA = 0.6f;
    /** They are drawn this near the camera (blocks, on each axis). */
    static final double REACH = 64;

    /**
     * A block to draw: where, its game state (null for a block this version doesn't have), its map colour (RGB) for
     * the box, whether the level has a block there already ({@code inGround}: outline only), and which of its six
     * sides ({@link Direction#get3DDataValue} bits) are against a block that hides them.
     */
    record Ghost(int x, int y, int z, BlockState state, int colour, boolean inGround, int hidden) {
        /** Drawn as a see-through box rather than a model. */
        boolean box() {
            return !inGround && (failed || state == null || state.getRenderShape() != RenderShape.MODEL);
        }
    }

    private static List<Ghost> shown = List.of();
    /** Real ground to mark: {x, y, z, drop} (see {@link #gap}). */
    private static List<int[]> gap = List.of();
    /** Set when drawing a model threw: every block is a box from then on. */
    private static boolean failed;

    static List<Ghost> shown() {
        return shown;
    }

    /**
     * The real ground with nothing under it where the blocks are: {x, y, z, drop} for each ground block, drawn as a
     * see-through layer just over its top, red where nothing at all is under it (drop 0), yellow over a block that many
     * lower (a landing lower down).
     */
    static List<int[]> gap() {
        return gap;
    }

    static boolean on() {
        return !shown.isEmpty() || !gap.isEmpty();
    }

    static void clear() {
        shown = List.of();
        gap = List.of();
    }

    /**
     * Shows the blocks (core states, world coordinates), up to {@link #CAP}, as they stand against the level now, and
     * the ground under the gap ({@link #gap}).
     */
    static void show(Level level, Map<Long, io.github.svgbml.minepather.core.world.BlockState> blocks, List<int[]> gap) {
        GhostBlocks.gap = List.copyOf(gap);
        Map<Long, BlockState> states = new HashMap<>();
        for (Map.Entry<Long, io.github.svgbml.minepather.core.world.BlockState> e : blocks.entrySet()) {
            if (states.size() >= CAP) break;
            if (e.getValue().name.equals("air")) continue;
            states.put(e.getKey(), state(e.getValue()));
        }
        Set<Long> solid = new HashSet<>();
        states.forEach((k, st) -> {
            if (st != null && st.canOcclude()) solid.add(k);
        });
        List<Ghost> out = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Map.Entry<Long, BlockState> e : states.entrySet()) {
            long k = e.getKey();
            int x = io.github.svgbml.minepather.core.world.World.keyX(k), y = io.github.svgbml.minepather.core.world.World.keyY(k),
                    z = io.github.svgbml.minepather.core.world.World.keyZ(k);
            BlockState st = e.getValue();
            pos.set(x, y, z);
            BlockState real = level.getBlockState(pos);
            boolean inGround = !real.getCollisionShape(level, pos).isEmpty();
            int hidden = 0;
            for (Direction d : Direction.values()) {
                pos.set(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
                long n = io.github.svgbml.minepather.core.world.World.key(pos.getX(), pos.getY(), pos.getZ());
                if (solid.contains(n) || level.getBlockState(pos).canOcclude()) hidden |= 1 << d.get3DDataValue();
            }
            pos.set(x, y, z);
            int colour = st == null ? 0x909090 : st.getMapColor(level, pos).col;
            out.add(new Ghost(x, y, z, st, colour == 0 ? 0x909090 : colour, inGround, hidden));
        }
        shown = List.copyOf(out);
    }

    // ---- a core block state as the game's

    private static Map<String, Block> byId;

    /** The game's state of that name and properties (unknown properties left as they are); null for an unknown block. */
    static BlockState state(io.github.svgbml.minepather.core.world.BlockState core) {
        if (byId == null) {
            Map<String, Block> m = new HashMap<>();
            for (Block b : Compat.blocks()) m.put(Compat.blockId(b), b);
            byId = m;
        }
        Block b = byId.get(core.name.contains(":") ? core.name : "minecraft:" + core.name);
        if (b == null) return null;
        BlockState st = b.defaultBlockState();
        for (Map.Entry<String, String> p : core.props.entrySet()) {
            Property<?> prop = b.getStateDefinition().getProperty(p.getKey());
            if (prop != null) st = with(st, prop, p.getValue());
        }
        return st;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState st, Property<T> prop, String value) {
        return prop.getValue(value).map(v -> st.setValue(prop, v)).orElse(st);
    }

    // ---- the models

    /**
     * Draws the models of the blocks within {@code reach} of the camera, see-through, full bright, faces against a
     * block left out; flushed at the end. Called by {@link PathRender} with its pose (the camera's turn only).
     */
    static void render(PoseStack ps, double reach) {
        if (shown.isEmpty() || failed) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = Compat.camera(mc);
        //? if >=1.21.11 {
        /*var type = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        *///?} else {
        var type = net.minecraft.client.renderer.RenderType.entityTranslucent(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        //?}
        var bs = mc.renderBuffers().bufferSource();
        var colours = mc.getBlockColors();
        int light = 0xF000F0, overlay = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        try {
            VertexConsumer v = bs.getBuffer(type);
            //? if <1.20.5 {
            v = new Faded(v, ALPHA);
            //?}
            for (Ghost g : shown) {
                if (g.inGround() || g.box()) continue;
                if (Math.abs(g.x() + 0.5 - cam.x) > reach || Math.abs(g.y() + 0.5 - cam.y) > reach || Math.abs(g.z() + 0.5 - cam.z) > reach)
                    continue;
                ps.pushPose();
                ps.translate(g.x() - cam.x, g.y() - cam.y, g.z() - cam.z);
                try {
                    for (Object q : quads(mc, g.state(), g.hidden())) {
                        var quad = (net.minecraft.client.renderer.block.model.BakedQuad) q;
                        //? if >=1.21.5 {
                        /*int tint = quad.isTinted() ? colours.getColor(g.state(), null, null, quad.tintIndex()) : -1;
                        *///?} else {
                        int tint = quad.isTinted() ? colours.getColor(g.state(), null, null, quad.getTintIndex()) : -1;
                        //?}
                        float r = (tint >> 16 & 0xFF) / 255f, gr = (tint >> 8 & 0xFF) / 255f, b = (tint & 0xFF) / 255f;
                        //? if >=1.20.5 {
                        /*v.putBulkData(ps.last(), quad, r, gr, b, ALPHA, light, overlay);
                        *///?} else {
                        v.putBulkData(ps.last(), quad, r, gr, b, light, overlay);
                        //?}
                    }
                } finally {
                    ps.popPose();
                }
            }
        } catch (RuntimeException e) {
            failed = true; // boxes from now on
        }
        bs.endBatch(type);
    }

    /**
     * The quads of the state's model: the unculled ones, and each side's (a cull face) unless that side is against a
     * block that hides it ({@code hidden}, as {@link Ghost#hidden}).
     */
    private static List<Object> quads(Minecraft mc, BlockState st, int hidden) {
        List<Object> out = new ArrayList<>();
        var model = mc.getBlockRenderer().getBlockModel(st);
        //? if >=1.21.5 {
        /*for (var part : model.collectParts(net.minecraft.util.RandomSource.create(42))) {
            out.addAll(part.getQuads(null));
            for (Direction d : Direction.values())
                if ((hidden & 1 << d.get3DDataValue()) == 0) out.addAll(part.getQuads(d));
        }
        *///?} elif >=1.19 {
        out.addAll(model.getQuads(st, null, net.minecraft.util.RandomSource.create(42)));
        for (Direction d : Direction.values())
            if ((hidden & 1 << d.get3DDataValue()) == 0) out.addAll(model.getQuads(st, d, net.minecraft.util.RandomSource.create(42)));
        //?} else {
        /*out.addAll(model.getQuads(st, null, new java.util.Random(42)));
        for (Direction d : Direction.values())
            if ((hidden & 1 << d.get3DDataValue()) == 0) out.addAll(model.getQuads(st, d, new java.util.Random(42)));
        *///?}
        return out;
    }

    //? if <1.20.5 {
    /**
     * Passes vertices on with their alpha times {@code alpha}: before 1.20.5 a model's quads are written opaque (the
     * bulk write has no alpha), through the one call that takes every part of a vertex at once.
     */
    private static final class Faded extends com.mojang.blaze3d.vertex.DefaultedVertexConsumer {
        private final VertexConsumer to;
        private final float alpha;

        Faded(VertexConsumer to, float alpha) {
            this.to = to;
            this.alpha = alpha;
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay,
                           int light, float nx, float ny, float nz) {
            to.vertex(x, y, z, r, g, b, a * alpha, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            to.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            to.color(r, g, b, Math.round(a * alpha));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            to.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            to.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            to.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            to.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            to.endVertex();
        }
    }
    //?}
}
