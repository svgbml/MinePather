package io.github.svgbml.minepather;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Hardness;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.11 {
/*import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
*///?} else {
import net.minecraft.client.renderer.RenderType;
//?}

import java.util.List;

/**
 * Draws the route in the world, as Baritone does: a line along the feet positions the plan predicts (the rest of
 * the plan being walked, or the whole path #path found), a glowing green box on the goal and yellow ones on the
 * checkpoints still to come; the line coloured by how hard each jump is, and the coach's ghost player. Coordinates
 * are made relative to the camera in doubles, so nothing jitters far out.
 */
final class PathRender {
    private PathRender() {
    }

    static void render(PoseStack ps) {
        Driver d = MinePatherClient.DRIVER;
        List<double[]> path = showRoute ? d.pathToDraw() : null;
        List<Goal> goals = d.goalsToDraw();
        List<Section> memory = goals.isEmpty() || !showRoute ? List.of() : d.memoryToDraw();
        LongOpenHashSet barriers = Barriers.on ? Barriers.solid : null;
        if (barriers != null && barriers.isEmpty()) barriers = null;
        boolean hunt = Finder.on() || Finder.hunt.area() != null;
        boolean heads = false, players = false;
        if ((path == null || path.size() < 2) && goals.isEmpty() && barriers == null && !hunt && !players && !heads) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = Compat.camera(mc);
        MultiBufferSource.BufferSource bs = mc.renderBuffers().bufferSource();
        PoseStack.Pose pose = ps.last();
        // before 1.20.5 the model-view matrix still holds the camera turn here, which the pose already has: clear it
        //? if <1.17 {
        /*com.mojang.blaze3d.systems.RenderSystem.pushMatrix();
        com.mojang.blaze3d.systems.RenderSystem.loadIdentity();
        *///?} elif <1.20.5 {
        PoseStack view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        //?}

        // the boxes "glow": a see-through fill that slowly pulses, under a solid outline
        float pulse = 0.18f + 0.1f * (float) Math.sin(System.currentTimeMillis() / 300.0);
        VertexConsumer q = bs.getBuffer(quads());
        for (int i = 0; i < goals.size(); i++) {
            float[] c = colour(i == goals.size() - 1);
            fill(q, pose, box(goals.get(i), cam), c[0], c[1], c[2], pulse);
        }
        float[][] colours = path == null ? null : colours(path);
        if (path != null) ribbon(q, pose, path, Math.max(1, d.pathFrom() + 1), cam, colours);
        if (barriers != null) barrierGlow(q, pose, barriers, cam);
        if (hunt) huntGlow(q, pose, cam, pulse);
        double[] ghost = Coach.ghost();
        if (ghost != null) fill(q, pose, body(ghost, cam), 0.9f, 0.95f, 1f, 0.25f);
        bs.endBatch(quads());

        VertexConsumer lines = bs.getBuffer(lines());
        for (int i = 0; i < goals.size(); i++) {
            float[] c = colour(i == goals.size() - 1);
            outline(lines, pose, box(goals.get(i), cam), c[0], c[1], c[2]);
        }
        if (barriers != null) barrierEdges(lines, pose, barriers, cam);
        if (hunt) huntEdges(lines, pose, cam);
        if (ghost != null) outline(lines, pose, body(ghost, cam), 0.9f, 0.95f, 1f);
        for (Section sec : memory) remembered(lines, pose, sec, cam);
        if (path != null) {
            for (int i = Math.max(1, d.pathFrom() + 1); i < path.size(); i++) {
                double[] a = path.get(i - 1), b = path.get(i);
                float[] c = colours[i];
                line(lines, pose, (float) (a[0] - cam.x), (float) (a[1] - cam.y + LIFT), (float) (a[2] - cam.z),
                        (float) (b[0] - cam.x), (float) (b[1] - cam.y + LIFT), (float) (b[2] - cam.z), c[0], c[1], c[2]);
            }
        }
        bs.endBatch(lines());
        //? if <1.17 {
        /*com.mojang.blaze3d.systems.RenderSystem.popMatrix();
        *///?} elif <1.20.5 {
        view.popPose();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        //?}
    }

    // ---- what changes between versions: the render types and how a vertex is written

    private static RenderType quads() {
        // faces don't write depth, so the boxes and the path behind a see-through face still show
        //? if >=1.21.11 {
        /*return RenderTypes.debugQuads();
        *///?} elif >=1.21 {
        /*return RenderType.debugStructureQuads();
        *///?} elif >=1.20 {
        return RenderType.debugQuads();
        //?} else {
        /*return RenderType.lightning();
        *///?}
    }

    private static RenderType lines() {
        //? if >=1.21.11 {
        /*return RenderTypes.lines();
        *///?} else {
        return RenderType.lines();
        //?}
    }

    private static void vertex(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z, float r, float g, float b, float a) {
        //? if >=1.21 {
        /*v.addVertex(pose, x, y, z).setColor(r, g, b, a);
        *///?} else {
        v.vertex(pose.pose(), x, y, z).color(r, g, b, a).endVertex();
        //?}
    }

    private static void lineVertex(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z, float r, float g, float b,
                                   float nx, float ny, float nz) {
        //? if >=1.21.11 {
        /*v.addVertex(pose, x, y, z).setColor(r, g, b, 1f).setNormal(pose, nx, ny, nz).setLineWidth(2f);
        *///?} elif >=1.21 {
        /*v.addVertex(pose, x, y, z).setColor(r, g, b, 1f).setNormal(pose, nx, ny, nz);
        *///?} elif >=1.20.5 {
        /*v.vertex(pose, x, y, z).color(r, g, b, 1f).normal(pose, nx, ny, nz).endVertex();
        *///?} elif >=1.17 {
        v.vertex(pose.pose(), x, y, z).color(r, g, b, 1f).normal(pose.normal(), nx, ny, nz).endVertex();
        //?} else {
        /*v.vertex(pose.pose(), x, y, z).color(r, g, b, 1f).endVertex();
        *///?}
    }

    // ---- the shapes

    private static void line(VertexConsumer v, PoseStack.Pose pose, float ax, float ay, float az, float bx, float by, float bz,
                             float r, float g, float b) {
        float nx = bx - ax, ny = by - ay, nz = bz - az, len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-4f) return;
        nx /= len;
        ny /= len;
        nz /= len;
        lineVertex(v, pose, ax, ay, az, r, g, b, nx, ny, nz);
        lineVertex(v, pose, bx, by, bz, r, g, b, nx, ny, nz);
    }

    /** The 12 edges of a box {x0, y0, z0, x1, y1, z1}. */
    private static void outline(VertexConsumer v, PoseStack.Pose pose, float[] k, float r, float g, float b) {
        float[] xs = {k[0], k[3]}, ys = {k[1], k[4]}, zs = {k[2], k[5]};
        for (float y : ys)
            for (float z : zs) line(v, pose, k[0], y, z, k[3], y, z, r, g, b);
        for (float x : xs)
            for (float z : zs) line(v, pose, x, k[1], z, x, k[4], z, r, g, b);
        for (float x : xs)
            for (float y : ys) line(v, pose, x, y, k[2], x, y, k[5], r, g, b);
    }

    private static final boolean[] ALL = {true, true, true, true, true, true};

    /** The 6 faces of a box, see-through. */
    private static void fill(VertexConsumer v, PoseStack.Pose pose, float[] k, float r, float g, float b, float a) {
        fill(v, pose, k, r, g, b, a, ALL);
    }

    /** The faces of a box that {@code show} marks (bottom, top, north, south, west, east), see-through. */
    private static void fill(VertexConsumer v, PoseStack.Pose pose, float[] k, float r, float g, float b, float a,
                             boolean[] show) {
        float x0 = k[0], y0 = k[1], z0 = k[2], x1 = k[3], y1 = k[4], z1 = k[5];
        float[][] faces = {
                {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, // bottom
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, // top
                {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0}, // north
                {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1}, // south
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, // west
                {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}, // east
        };
        for (int s = 0; s < 6; s++)
            if (show[s])
                for (int i = 0; i < 12; i += 3) vertex(v, pose, faces[s][i], faces[s][i + 1], faces[s][i + 2], r, g, b, a);
    }

    /** Width of the band along the path, in blocks. */
    static final float WIDTH = 0.16f;

    /**
     * How far above the feet the path is drawn. The feet stand on the hitbox, and some blocks are drawn higher than
     * it: snow layers by 2 pixels (one layer has no hitbox but is drawn 2 pixels tall), soul sand and mud too. A path
     * drawn lower is hidden inside them, which on snow looks like a path going through the blocks.
     */
    static final float LIFT = 0.15f;

    /** Draw the route's line (#path hide / show); the goal and checkpoint boxes show either way. */
    static boolean showRoute = true;
    /** Colour the route by how hard each jump is (Settings); off, it is all blue. */
    static boolean byDifficulty = true;
    private static final float[] WALK = {0.33f, 0.85f, 1f}, EASY = {1f, 0.9f, 0.2f}, HARD = {1f, 0.2f, 0.2f};
    /** The path the colours were worked out for (it doesn't change while drawn), and whether they were by difficulty. */
    private static List<double[]> coloured;
    private static boolean colouredBy;
    private static float[][] colours;

    /**
     * The colour of each step of the path (step i goes from point i - 1 to i): blue on the ground, and for a jump,
     * from its take-off to its landing, yellow (the easiest) to red (at the limit) by {@link Hardness#gap}: the gap
     * it crosses with nothing under the feet, against the longest jump with its air time. The path is feet
     * positions, one a tick: the feet stay at one height on the ground, so a jump is a run of steps that change
     * height. A single one is a step up a slab or a stair; a swim, a climb or a step off a ledge onto the floor
     * below stays blue.
     */
    static float[][] colours(List<double[]> path) {
        if (path == coloured && byDifficulty == colouredBy) return colours;
        float[][] c = new float[path.size()][];
        java.util.Arrays.fill(c, WALK);
        var level = Minecraft.getInstance().level;
        for (int i = 1; byDifficulty && level != null && i < path.size(); i++) {
            if (Math.abs(path.get(i)[1] - path.get(i - 1)[1]) < 1e-6) continue;
            int end = i;
            while (end + 1 < path.size() && Math.abs(path.get(end + 1)[1] - path.get(end)[1]) >= 1e-6) end++;
            int air = end - i + 1;
            double[] from = path.get(i - 1), to = path.get(end);
            double h = air < 2 || swimOrClimb(level, path, i - 1, end) ? -1 : jumpHardness(level, path, i - 1, end, air);
            if (h >= 0) {
                float t = (float) h;
                float[] k = {EASY[0] + (HARD[0] - EASY[0]) * t, EASY[1] + (HARD[1] - EASY[1]) * t, EASY[2] + (HARD[2] - EASY[2]) * t};
                for (int j = i; j <= end; j++) c[j] = k;
            }
            i = end;
        }
        coloured = path;
        colouredBy = byDifficulty;
        colours = c;
        return c;
    }

    /** Whether any point of path[from..to] is in water, lava or on a ladder or vine: moving, not jumping. */
    private static boolean swimOrClimb(net.minecraft.world.level.Level level, List<double[]> path, int from, int to) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int j = from; j <= to; j++) {
            double[] q = path.get(j);
            at.set(net.minecraft.util.Mth.floor(q[0]), net.minecraft.util.Mth.floor(q[1] + 0.01), net.minecraft.util.Mth.floor(q[2]));
            var st = level.getBlockState(at);
            if (!st.getFluidState().isEmpty() || st.is(net.minecraft.tags.BlockTags.CLIMBABLE)) return true;
        }
        return false;
    }

    /**
     * How hard the jump from path[from] (take-off) to path[to] (landing) is, 0 to 1; -1 for a step off a ledge with
     * floor right under it, drawn as walking. Nothing under the feet means no block in the body's column from a step
     * below the lower of the two feet heights up to the higher one (a block to land on one up counts as floor).
     */
    private static double jumpHardness(net.minecraft.world.level.Level level, List<double[]> path, int from, int to, int air) {
        double[] a = path.get(from), b = path.get(to);
        double lo = Math.min(a[1], b[1]), hi = Math.max(a[1], b[1]);
        double span = io.github.svgbml.minepather.core.plan.Hardness.span(a[0], a[2], b[0], b[2], (x, z) ->
                level.noCollision(new net.minecraft.world.phys.AABB(x - 0.3, lo - 1.05, z - 0.3, x + 0.3, hi - 1e-4, z + 0.3)));
        boolean rose = false;
        for (int j = from + 1; j <= to && !rose; j++) rose = path.get(j)[1] > path.get(j - 1)[1] + 1e-6;
        if (!rose && span < 0.05) return -1;
        return io.github.svgbml.minepather.core.plan.Hardness.gap(span, air);
    }

    /**
     * The path as a band {@link #WIDTH} wide that turns its face to the camera (a line has a fixed thin width on
     * screen): a quad per segment, its sides out across the segment and the line of sight.
     */
    private static void ribbon(VertexConsumer q, PoseStack.Pose pose, List<double[]> path, int from, Vec3 cam, float[][] colours) {
        float a = 0.55f;
        for (int i = from; i < path.size(); i++) {
            float r = colours[i][0], g = colours[i][1], b = colours[i][2];
            double[] p0 = path.get(i - 1), p1 = path.get(i);
            float ax = (float) (p0[0] - cam.x), ay = (float) (p0[1] - cam.y + LIFT), az = (float) (p0[2] - cam.z);
            float bx = (float) (p1[0] - cam.x), by = (float) (p1[1] - cam.y + LIFT), bz = (float) (p1[2] - cam.z);
            float dx = bx - ax, dy = by - ay, dz = bz - az;
            if (dx * dx + dy * dy + dz * dz < 1e-8f) continue;
            // the camera is at 0 0 0: the side is across both the segment and the way to its middle
            float vx = (ax + bx) / 2, vy = (ay + by) / 2, vz = (az + bz) / 2;
            float sx = dy * vz - dz * vy, sy = dz * vx - dx * vz, sz = dx * vy - dy * vx;
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl < 1e-6f) continue; // looking straight along it
            float k = WIDTH / 2 / sl;
            sx *= k;
            sy *= k;
            sz *= k;
            vertex(q, pose, ax + sx, ay + sy, az + sz, r, g, b, a);
            vertex(q, pose, ax - sx, ay - sy, az - sz, r, g, b, a);
            vertex(q, pose, bx - sx, by - sy, bz - sz, r, g, b, a);
            vertex(q, pose, bx + sx, by + sy, bz + sz, r, g, b, a);
        }
    }

    /** A remembered section as a faint violet line through its blocks, under the planned route. */
    private static void remembered(VertexConsumer v, PoseStack.Pose pose, Section sec, Vec3 cam) {
        List<Section.Pos> at = sec.at();
        for (int i = 1; i < at.size(); i++) {
            Section.Pos a = at.get(i - 1), b = at.get(i);
            line(v, pose, (float) (a.x() + 0.5 - cam.x), (float) (a.y() - cam.y + 0.05), (float) (a.z() + 0.5 - cam.z),
                    (float) (b.x() + 0.5 - cam.x), (float) (b.y() - cam.y + 0.05), (float) (b.z() + 0.5 - cam.z), 0.5f, 0.4f, 0.65f);
        }
    }

    // ---- show barriers: a faint red box on each barrier's hitbox (see Barriers)

    /** The six neighbours {dx, dy, dz}, in the face order of {@link #fill}: bottom, top, north, south, west, east. */
    private static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    /** See-through faces, leaving out the faces between two barriers, so a wall glows as one wall. */
    private static void barrierGlow(VertexConsumer q, PoseStack.Pose pose, LongOpenHashSet barriers, Vec3 cam) {
        boolean[] show = new boolean[6];
        for (long at : barriers) {
            int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
            for (int s = 0; s < 6; s++)
                show[s] = !barriers.contains(BlockPos.asLong(x + SIDES[s][0], y + SIDES[s][1], z + SIDES[s][2]));
            fill(q, pose, blockBox(x, y, z, cam), 1f, 0.3f, 0.3f, 0.12f, show);
        }
    }

    private static void barrierEdges(VertexConsumer v, PoseStack.Pose pose, LongOpenHashSet barriers, Vec3 cam) {
        for (long at : barriers)
            outline(v, pose, blockBox(BlockPos.getX(at), BlockPos.getY(at), BlockPos.getZ(at), cam), 0.85f, 0.25f, 0.25f);
    }


    private static float[] blockBox(int x, int y, int z, Vec3 cam) {
        float e = 0.002f;
        return new float[]{(float) (x - cam.x) - e, (float) (y - cam.y) - e, (float) (z - cam.z) - e,
                (float) (x + 1 - cam.x) + e, (float) (y + 1 - cam.y) + e, (float) (z + 1 - cam.z) + e};
    }

    // ---- #find: a gold box and a beam on each block still to find, a green outline on found ones (see Finder)

    /** How high the beam over a block still to find reaches, in blocks: over the hills around it. */
    static final int BEAM = 64;
    private static final float[] GOLD = {1f, 0.8f, 0.1f}, FOUND = {0.35f, 0.9f, 0.4f}, GROUP = {1f, 0.55f, 0.15f},
            BIOME = {0.3f, 0.85f, 1f};

    private static void huntGlow(VertexConsumer q, PoseStack.Pose pose, Vec3 cam, float pulse) {
        if (Finder.biomeHunt()) {
            for (int[] at : Finder.biomeSpots) beam(q, pose, at, cam, BIOME);
            return;
        }
        if (Finder.clusterMin > 0) {
            for (var c : Finder.clusters) {
                int[] b = c.box;
                fill(q, pose, boxOf(b[0], b[1], b[2], b[3] + 1, b[4] + 1, b[5] + 1, cam), GROUP[0], GROUP[1], GROUP[2], pulse * 0.6f);
                beam(q, pose, new int[]{(b[0] + b[3]) >> 1, b[4], (b[2] + b[5]) >> 1}, cam, GROUP);
            }
            return;
        }
        for (int[] at : Finder.shownLeft) {
            fill(q, pose, blockBox(at[0], at[1], at[2], cam), GOLD[0], GOLD[1], GOLD[2], pulse + 0.1f);
            beam(q, pose, at, cam, GOLD);
        }
    }

    private static void huntEdges(VertexConsumer v, PoseStack.Pose pose, Vec3 cam) {
        int[] a = Finder.hunt.area();
        if (a != null) outline(v, pose, boxOf(a[0], a[1], a[2], a[3] + 1, a[4] + 1, a[5] + 1, cam), 0.9f, 0.9f, 0.9f);
        if (Finder.biomeHunt()) return;
        if (Finder.clusterMin > 0) {
            for (var c : Finder.clusters) {
                int[] b = c.box;
                outline(v, pose, boxOf(b[0], b[1], b[2], b[3] + 1, b[4] + 1, b[5] + 1, cam), GROUP[0], GROUP[1], GROUP[2]);
            }
            return;
        }
        for (int[] at : Finder.shownLeft) outline(v, pose, blockBox(at[0], at[1], at[2], cam), GOLD[0], GOLD[1], GOLD[2]);
        for (int[] at : Finder.shownFound) outline(v, pose, blockBox(at[0], at[1], at[2], cam), FOUND[0], FOUND[1], FOUND[2]);
    }

    /**
     * A see-through band {@link #BEAM} blocks up from the top of the block at {x, y, z}, its face turned to the
     * camera like the route's band: the block may be hidden in a hedge or under the floor, the beam shows above it.
     */
    private static void beam(VertexConsumer q, PoseStack.Pose pose, int[] at, Vec3 cam, float[] c) {
        beam(q, pose, at[0] + 0.5 - cam.x, at[1] + 1 - cam.y, at[2] + 0.5 - cam.z, c, 0.15f);
    }

    /** The beam from (x, y0, z), camera-relative, up; {@code half} its half width. */
    private static void beam(VertexConsumer q, PoseStack.Pose pose, double bx, double by, double bz, float[] c, float half) {
        float x = (float) bx, z = (float) bz;
        float y0 = (float) by, y1 = y0 + BEAM;
        // across the beam and the way to it, level: (-z, 0, x) normalised
        float l = (float) Math.sqrt(x * x + z * z);
        if (l < 1e-3f) return;
        float sx = -z / l * half, sz = x / l * half;
        vertex(q, pose, x + sx, y0, z + sz, c[0], c[1], c[2], 0.45f);
        vertex(q, pose, x - sx, y0, z - sz, c[0], c[1], c[2], 0.45f);
        vertex(q, pose, x - sx, y1, z - sz, c[0], c[1], c[2], 0f);
        vertex(q, pose, x + sx, y1, z + sz, c[0], c[1], c[2], 0f);
    }


    /** The box from block corner (x0, y0, z0) to (x1, y1, z1), a hair bigger; camera-relative. */
    private static float[] boxOf(int x0, int y0, int z0, int x1, int y1, int z1, Vec3 cam) {
        float e = 0.002f;
        return new float[]{(float) (x0 - cam.x) - e, (float) (y0 - cam.y) - e, (float) (z0 - cam.z) - e,
                (float) (x1 - cam.x) + e, (float) (y1 - cam.y) + e, (float) (z1 - cam.z) + e};
    }

    /** The coach's ghost player: the player's hitbox (0.6 wide, 1.8 tall) with its feet at {@code feet}. */
    private static float[] body(double[] feet, Vec3 cam) {
        return new float[]{(float) (feet[0] - 0.3 - cam.x), (float) (feet[1] - cam.y), (float) (feet[2] - 0.3 - cam.z),
                (float) (feet[0] + 0.3 - cam.x), (float) (feet[1] + 1.8 - cam.y), (float) (feet[2] + 0.3 - cam.z)};
    }

    /** Green for the goal, yellow for a checkpoint. */
    private static float[] colour(boolean goal) {
        return goal ? new float[]{0.33f, 1f, 0.4f} : new float[]{1f, 0.85f, 0.25f};
    }

    /** The block the feet end up in, a hair bigger so its faces don't flicker against the world; camera-relative. */
    private static float[] box(Goal g, Vec3 cam) {
        float e = 0.002f;
        return new float[]{(float) (g.x() - cam.x) - e, (float) (g.y() - cam.y) - e, (float) (g.z() - cam.z) - e,
                (float) (g.x() + 1 - cam.x) + e, (float) (g.y() + 1 - cam.y) + e, (float) (g.z() + 1 - cam.z) + e};
    }
}
