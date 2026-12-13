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
        if ((path == null || path.size() < 2) && goals.isEmpty() && barriers == null) return;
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
        double[] ghost = Coach.ghost();
        if (ghost != null) fill(q, pose, body(ghost, cam), 0.9f, 0.95f, 1f, 0.25f);
        bs.endBatch(quads());

        VertexConsumer lines = bs.getBuffer(lines());
        for (int i = 0; i < goals.size(); i++) {
            float[] c = colour(i == goals.size() - 1);
            outline(lines, pose, box(goals.get(i), cam), c[0], c[1], c[2]);
        }
        if (barriers != null) barrierEdges(lines, pose, barriers, cam);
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
    /** Below this {@link Hardness} a jump is drawn like walking: an easy one, or a swim or climb counted as a jump. */
    private static final double DRAWN_HARD = 0.05;
    /** The path the colours were worked out for (it doesn't change while drawn), and whether they were by difficulty. */
    private static List<double[]> coloured;
    private static boolean colouredBy;
    private static float[][] colours;

    /**
     * The colour of each step of the path (step i goes from point i - 1 to i): blue on the ground, and for a jump,
     * from its take-off to its landing, yellow to red by its {@link Hardness} (how far it carries against the
     * furthest a jump with that air time can). The path is feet positions, one a tick: the feet stay at one height
     * on the ground, so a jump is a run of steps that change height. A single one is a step up a slab or a stair.
     */
    static float[][] colours(List<double[]> path) {
        if (path == coloured && byDifficulty == colouredBy) return colours;
        float[][] c = new float[path.size()][];
        java.util.Arrays.fill(c, WALK);
        for (int i = 1; byDifficulty && i < path.size(); i++) {
            if (Math.abs(path.get(i)[1] - path.get(i - 1)[1]) < 1e-6) continue;
            int end = i;
            while (end + 1 < path.size() && Math.abs(path.get(end + 1)[1] - path.get(end)[1]) >= 1e-6) end++;
            int air = end - i + 1;
            double[] from = path.get(i - 1), to = path.get(end);
            double h = air < 2 ? 0 : Hardness.jump(Math.hypot(to[0] - from[0], to[2] - from[2]), air);
            if (h >= DRAWN_HARD) {
                float t = (float) Math.min(1, h);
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
