package io.github.svgbml.minepather;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Hardness;
import io.github.svgbml.minepather.core.view.BorderGrid;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.view.Looks;
import io.github.svgbml.minepather.core.view.Palette;
import io.github.svgbml.minepather.core.view.RouteLine;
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

    /** The remembered section the Route memory screen shows, drawn bright whether or not there is a route; or null. */
    static Section picked;
    /** The world picked belongs to: another world clears it. */
    private static java.lang.ref.WeakReference<Object> pickedIn = new java.lang.ref.WeakReference<>(null);
    private static final float[] PICKED = {0.75f, 0.45f, 1f};
    private static final int PICKED_LABEL = 0xFFC073FF;

    /** Shows s (the Route memory screen's Show), or nothing with null. */
    static void pick(Section s) {
        picked = s;
        pickedIn = new java.lang.ref.WeakReference<>(Minecraft.getInstance().level);
    }

    static void render(PoseStack ps) {
        Driver d = MinePatherClient.DRIVER;
        List<double[]> path = showRoute ? d.pathToDraw() : null;
        List<Goal> goals = d.goalsToDraw();
        List<Section> memory = goals.isEmpty() || !showRoute ? List.of() : d.memoryToDraw();
        Barriers.Shape barriers = Barriers.on ? Barriers.shape : null,
                lights = Barriers.on && looks.lights() ? Barriers.lightShape : null,
                voids = Barriers.on && looks.voids() ? Barriers.voidShape : null;
        boolean hunt = Finder.on() || Finder.hunt.area() != null;
        boolean heads = false, players = false, changed = false;
        int[] landing = Hud.landing();
        Minecraft mc = Minecraft.getInstance();
        if (picked != null && (mc.level == null || mc.level != pickedIn.get())) picked = null;
        Section shown = picked;
        Barriers.Shape walls = looks.walls() ? walls(mc) : null;
        List<double[]> border = Barriers.on ? border(mc) : List.of();
        float[] reach = ReachView.cells();
        float[] glide = GlideView.cells(), glideLine = GlideView.best(), glideRockets = GlideView.rockets();
        List<List<double[]>> trail = looks.trail() ? Breadcrumbs.runs(mc) : List.of();
        List<io.github.svgbml.minepather.core.io.MapNotes.Note> notes = Notes.shown;
        List<io.github.svgbml.minepather.core.plan.Hazards.Hazard> hazards = HazardView.shown(mc);
        List<Driver.Side> sides = d.sides();
        Goal.Block measureFrom = SideTools.from, measureTo = SideTools.to;
        Coach.Ghost bestRun = Trials.ghost(Compat.partialTick(mc));
        Coach.Ghost trained = Train.ghost(Compat.partialTick(mc));
        Coach.Ghost flyer = Freecam.flythroughGhost(); // the route flythrough's runner
        List<Goal.Block> plates = Courses.shownPlates();
        List<io.github.svgbml.minepather.core.lab.JumpFinder.Found> foundJumps = MinePatherClient.foundJumps(mc);
        List<Trajectories.Shot> shots = looks.trajectory() ? Trajectories.shots(mc) : List.of();
        if (bestRun == null && plates.isEmpty() && foundJumps.isEmpty() && (path == null || path.size() < 2) && goals.isEmpty() && barriers == null && lights == null && voids == null
                && border.isEmpty() && !hunt && !players && !heads && !changed && landing == null && walls == null && shown == null
                && reach == null && glide == null && trail.isEmpty() && notes.isEmpty()
                && hazards.isEmpty() && sides.isEmpty() && measureFrom == null && !Blueprint.on() && BuilderAssist.marks.isEmpty()
                && School.startBlock == null && !GhostBlocks.on() && trained == null && !Train.on() && shots.isEmpty()
                && flyer == null
        ) return;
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
        float[][] colours = path == null ? null : colours(path);
        // what of the route is drawn: the steps from the player's on, up to the length limit, as dashes or whole;
        // and the last BEHIND blocks walked, faint
        double[] cum = path == null ? null : lengths(path);
        int from = path == null ? 0 : Math.min(step(), path.size() - 1);
        int to = path == null ? 0 : RouteLine.ahead(cum, from, looks.length());
        int back = path == null ? 0 : RouteLine.behind(cum, from, BEHIND);
        boolean[] air = path == null ? null : air(path);
        VertexConsumer q = bs.getBuffer(quads());
        // the reach map first, under the route and the boxes (#path hide hides only the route)
        if (reach != null) reachCells(q, pose, reach, ReachView.count(), cam, ReachView.DRAW_REACH);
        // the glide map too, and a small gold square where the best glide fires a rocket
        if (glide != null) reachCells(q, pose, glide, GlideView.count(), cam, GlideView.DRAW_REACH);
        if (glideRockets != null)
            for (int k = 0; k + 2 < glideRockets.length; k += 3) {
                float x = (float) (glideRockets[k] - cam.x), y = (float) (glideRockets[k + 1] - cam.y), z = (float) (glideRockets[k + 2] - cam.z);
                vertex(q, pose, x - 0.15f, y, z - 0.15f, GOLD[0], GOLD[1], GOLD[2], 0.9f);
                vertex(q, pose, x - 0.15f, y, z + 0.15f, GOLD[0], GOLD[1], GOLD[2], 0.9f);
                vertex(q, pose, x + 0.15f, y, z + 0.15f, GOLD[0], GOLD[1], GOLD[2], 0.9f);
                vertex(q, pose, x + 0.15f, y, z - 0.15f, GOLD[0], GOLD[1], GOLD[2], 0.9f);
            }
        if (path != null && looks.throughWalls()) {
            // the route seen through walls: a faint band pulled in front of everything, in its own batch first, so
            // where the route shows the band drawn after it lies over it
            band(q, pose, RouteLine.pieces(path, cum, from, to, 0, 0), cam, colours, THROUGH, air, 1f / 3, true);
            bs.endBatch(quads());
            q = bs.getBuffer(quads());
        }
        // a block goal is a box; an area an outline at the height the route ends at; a height or the surface nothing
        List<double[]> route = d.pathToDraw();
        double endY = route != null && !route.isEmpty() ? route.get(route.size() - 1)[1] : mc.player != null ? mc.player.getY() : cam.y;
        for (int i = 0; i < goals.size(); i++) {
            float[] c = colour(i == goals.size() - 1);
            Goal g = goals.get(i);
            if (g instanceof Goal.Block b) fill(q, pose, box(b, cam), c[0], c[1], c[2], pulse);
            else if (g instanceof Goal.Area a)
                for (float[] edge : frame(a, endY, cam)) fill(q, pose, edge, c[0], c[1], c[2], pulse + 0.3f);
        }
        // the goal's beam, so it shows from afar: over a block goal, or the middle of an area
        if (!goals.isEmpty()) {
            float[] c = colour(true);
            Goal g = goals.get(goals.size() - 1);
            if (g instanceof Goal.Block b) goalBeam(q, pose, b.x() + 0.5, b.y() + 1, b.z() + 0.5, cam, c);
            else if (g instanceof Goal.Area a) goalBeam(q, pose, (a.x1() + a.x2() + 1) / 2.0, endY, (a.z1() + a.z2() + 1) / 2.0, cam, c);
        }
        double dash = looks.dashed() ? DASH : 0, gap = looks.dashed() ? GAP : 0;
        List<double[]> pieces = path == null ? null : RouteLine.pieces(path, cum, from, to, dash, gap);
        List<double[]> walked = path == null || back >= from ? List.of() : RouteLine.pieces(path, cum, back, from, dash, gap);
        // jumps: no band in the air, so the thin line under it draws the arc; a square where each one leaves and lands
        List<Jumps.Jump> ends = path == null ? List.of() : jumps(path);
        if (path != null) {
            ribbon(q, pose, walked, cam, colours, WALKED, air);
            ribbon(q, pose, pieces, cam, colours, BAND, air);
            for (Jumps.Jump j : ends) {
                if (j.hardness() < 0 || j.landing() < from || j.takeoff() > to) continue;
                float[] c = colours[j.landing()];
                if (j.takeoff() >= from) fill(q, pose, square(path.get(j.takeoff()), cam), c[0], c[1], c[2], 0.8f, TOP);
                if (j.landing() <= to) fill(q, pose, square(path.get(j.landing()), cam), c[0], c[1], c[2], 0.8f, TOP);
            }
            if (looks.flow() && mc.level != null)
                dots(q, pose, RouteLine.every(path, cum, from, to, FLOW_EVERY,
                        RouteLine.phase(mc.level.getGameTime(), Compat.partialTick(mc), FLOW_SPEED, FLOW_EVERY)), cam);
        }
        // the coach's take-off flash: the top of the block to jump from, white
        int[] flash = Coach.flash();
        if (flash != null) fill(q, pose, topOf(mc, flash, cam), 1f, 1f, 1f, 0.7f, TOP);
        // the next landing's zone: where the feet may come down and the jump still be made
        Hardness.Zone zone = path == null ? null : zone();
        float[] good = Palette.good(looks.scheme());
        if (zone != null) fill(q, pose, zoneBox(zone, cam), good[0], good[1], good[2], 0.2f, TOP);
        if (barriers != null) barrierGlow(q, pose, barriers, cam, BARRIER);
        if (lights != null) barrierGlow(q, pose, lights, cam, LIGHT);
        if (voids != null) barrierGlow(q, pose, voids, cam, VOID);
        if (walls != null) barrierGlow(q, pose, walls, cam, WALL);
        for (var h : hazards) {
            float[] c = HazardView.colour(h.kind());
            fill(q, pose, blockBox(h.x(), h.y(), h.z(), cam), c[0], c[1], c[2], pulse);
        }
        if (hunt) huntGlow(q, pose, cam, pulse);
        // #findjump: a gold box and a beam on each landing found
        for (var f : foundJumps) {
            int[] at = {f.to().x(), f.to().y() - 1, f.to().z()};
            fill(q, pose, blockBox(at[0], at[1], at[2], cam), GOLD[0], GOLD[1], GOLD[2], pulse + 0.1f);
            beam(q, pose, at, cam, GOLD);
        }
        if (shown != null) beam(q, pose, new int[]{shown.most().x(), shown.most().y() - 1, shown.most().z()}, cam, PICKED);
        // #builder: a flat box over each block checked, in its jump's colour, or the "can't" colour
        for (var k : BuilderAssist.marks) {
            float[] c = markColour(k);
            fill(q, pose, markBox(k, cam), c[0], c[1], c[2], k.made() ? 0.6f : 0.35f);
        }
        // the coach's ghost: you in your own skin (#looks ghost skin), else a box
        Coach.Ghost runner = Coach.ghostPose();
        double[] ghost = runner == null || looks.ghostSkin() && !skinFailed ? null : runner.feet();
        if (ghost != null) fill(q, pose, body(ghost, cam), 0.9f, 0.95f, 1f, 0.25f);
        // the time trial's best run, at the same tick as you: gold, in your skin or a box as the coach's ghost
        double[] bestBox = bestRun == null || looks.ghostSkin() && !skinFailed ? null : bestRun.feet();
        if (bestBox != null) fill(q, pose, body(bestBox, cam), BEST_GHOST[0], BEST_GHOST[1], BEST_GHOST[2], 0.25f);
        // ghost blocks (#train): the real ground with nothing under them, a see-through layer just over it (red where
        // there is nothing at all, yellow over a landing lower down), and the blocks with no model as boxes in their
        // map colour; #train's player, in your skin or a box
        for (int[] c : GhostBlocks.gap()) {
            float[] col = c[3] == 0 ? Palette.bad(looks.scheme()) : BLUEPRINT;
            fill(q, pose, boxOf(c[0], c[1] + 1, c[2], c[0] + 1, c[1] + 1, c[2] + 1, cam, GAP_LIFT), col[0], col[1], col[2], 0.35f, TOP);
        }
        for (GhostBlocks.Ghost k : GhostBlocks.shown())
            if (k.box() && near(k.x(), k.y(), k.z(), cam, GhostBlocks.REACH))
                fill(q, pose, blockBox(k.x(), k.y(), k.z(), cam), (k.colour() >> 16 & 0xFF) / 255f, (k.colour() >> 8 & 0xFF) / 255f,
                        (k.colour() & 0xFF) / 255f, GhostBlocks.ALPHA * 0.5f);
        double[] trainedBox = trained == null || looks.ghostSkin() && !skinFailed ? null : trained.feet();
        if (trainedBox != null) fill(q, pose, body(trainedBox, cam), 0.9f, 0.95f, 1f, 0.25f);
        // the route flythrough's runner, in your skin or a box as the coach's ghost
        double[] flyerBox = flyer == null || looks.ghostSkin() && !skinFailed ? null : flyer.feet();
        if (flyerBox != null) fill(q, pose, body(flyerBox, cam), 0.9f, 0.95f, 1f, 0.25f);
        for (Trajectories.Shot shot : shots) trajectoryFill(q, pose, shot, cam);
        bs.endBatch(quads());
        GhostBlocks.render(ps, GhostBlocks.REACH);
        if (runner != null && ghost == null) skinnedGhost(ps, mc, runner, looks.tintArgb());
        if (bestRun != null && bestBox == null && !skinFailed) skinnedGhost(ps, mc, bestRun, BEST_ARGB);
        if (trained != null && trainedBox == null && !skinFailed) skinnedGhost(ps, mc, trained, looks.tintArgb());
        if (flyer != null && flyerBox == null && !skinFailed) skinnedGhost(ps, mc, flyer, looks.tintArgb());

        VertexConsumer lines = bs.getBuffer(lines());
        for (int i = 0; i < goals.size(); i++) {
            float[] c = colour(i == goals.size() - 1);
            Goal g = goals.get(i);
            if (g instanceof Goal.Block b) outline(lines, pose, box(b, cam), c[0], c[1], c[2]);
            else if (g instanceof Goal.Area a) for (float[] edge : frame(a, endY, cam)) outline(lines, pose, edge, c[0], c[1], c[2]);
        }
        if (barriers != null) barrierEdges(lines, pose, barriers, cam, BARRIER_EDGE);
        if (lights != null) barrierEdges(lines, pose, lights, cam, LIGHT_EDGE);
        if (voids != null) barrierEdges(lines, pose, voids, cam, VOID_EDGE);
        for (double[] l : border)
            line(lines, pose, (float) (l[0] - cam.x), (float) (l[1] - cam.y), (float) (l[2] - cam.z),
                    (float) (l[3] - cam.x), (float) (l[4] - cam.y), (float) (l[5] - cam.z), BORDER[0], BORDER[1], BORDER[2], 0.6f);
        if (walls != null) barrierEdges(lines, pose, walls, cam, WALL);
        if (hunt) huntEdges(lines, pose, cam);
        // #findjump: a white outline on each take-off, a gold one on its landing
        for (var f : foundJumps) {
            outline(lines, pose, blockBox(f.from().x(), f.from().y() - 1, f.from().z(), cam), 1f, 1f, 1f);
            outline(lines, pose, blockBox(f.to().x(), f.to().y() - 1, f.to().z(), cam), GOLD[0], GOLD[1], GOLD[2]);
        }
        for (var k : BuilderAssist.marks) {
            if (k.made()) continue;
            float[] c = markColour(k);
            outline(lines, pose, markBox(k, cam), c[0], c[1], c[2]);
        }
        // #school: the block to stand on to start, in green
        Goal.Block schoolStart = School.startBlock;
        if (schoolStart != null) {
            float[] c = Palette.good(looks.scheme());
            outline(lines, pose, blockBox(schoolStart.x(), schoolStart.y() - 1, schoolStart.z(), cam), c[0], c[1], c[2]);
        }
        // ghost blocks: an outline on each near the camera; #train's landing in green
        for (GhostBlocks.Ghost k : GhostBlocks.shown())
            if (near(k.x(), k.y(), k.z(), cam, GhostBlocks.REACH)) outline(lines, pose, blockBox(k.x(), k.y(), k.z(), cam), 0.85f, 0.9f, 1f);
        int[] trainLanding = Train.landing();
        if (trainLanding != null) {
            float[] c = Palette.good(looks.scheme());
            outline(lines, pose, boxOf(trainLanding[0], trainLanding[1], trainLanding[2], trainLanding[0] + 1, trainLanding[1] + 1,
                    trainLanding[2] + 1, cam, 0.01f), c[0], c[1], c[2]);
        }
        if (trainedBox != null) outline(lines, pose, body(trainedBox, cam), 0.9f, 0.95f, 1f);
        // #generate's blueprint: a yellow outline on each block still to place, near the camera
        for (var k : Blueprint.missing) {
            if (Math.abs(k.x() + 0.5 - cam.x) > Blueprint.REACH || Math.abs(k.y() + 0.5 - cam.y) > Blueprint.REACH
                    || Math.abs(k.z() + 0.5 - cam.z) > Blueprint.REACH) continue;
            outline(lines, pose, blockBox(k.x(), k.y(), k.z(), cam), BLUEPRINT[0], BLUEPRINT[1], BLUEPRINT[2]);
        }
        for (List<double[]> run : trail) trailLine(lines, pose, run, cam);
        // #glide: the best glide toward the goal, white
        if (glideLine != null)
            for (int k = 3; k + 2 < glideLine.length; k += 3)
                line(lines, pose, (float) (glideLine[k - 3] - cam.x), (float) (glideLine[k - 2] - cam.y), (float) (glideLine[k - 1] - cam.z),
                        (float) (glideLine[k] - cam.x), (float) (glideLine[k + 1] - cam.y), (float) (glideLine[k + 2] - cam.z), 1f, 1f, 1f, 0.9f);
        for (Driver.Side side : sides) sideLine(lines, pose, side, cam);
        if (measureFrom != null) {
            float[] c = SideTools.CYAN;
            outline(lines, pose, blockBox(measureFrom.x(), measureFrom.y() - 1, measureFrom.z(), cam), c[0], c[1], c[2]);
            if (measureTo != null) {
                outline(lines, pose, blockBox(measureTo.x(), measureTo.y() - 1, measureTo.z(), cam), c[0], c[1], c[2]);
                line(lines, pose, (float) (measureFrom.x() + 0.5 - cam.x), (float) (measureFrom.y() + 0.05 - cam.y), (float) (measureFrom.z() + 0.5 - cam.z),
                        (float) (measureTo.x() + 0.5 - cam.x), (float) (measureTo.y() + 0.05 - cam.y), (float) (measureTo.z() + 0.5 - cam.z), 1f, 1f, 1f, 0.8f);
            }
        }
        for (var n : notes) outline(lines, pose, blockBox(n.x(), n.y(), n.z(), cam), NOTE[0], NOTE[1], NOTE[2]);
        for (var h : hazards) {
            float[] c = HazardView.colour(h.kind());
            outline(lines, pose, blockBox(h.x(), h.y(), h.z(), cam), c[0], c[1], c[2]);
        }
        if (ghost != null) outline(lines, pose, body(ghost, cam), 0.9f, 0.95f, 1f);
        if (bestBox != null) outline(lines, pose, body(bestBox, cam), BEST_GHOST[0], BEST_GHOST[1], BEST_GHOST[2]);
        if (flyerBox != null) outline(lines, pose, body(flyerBox, cam), 0.9f, 0.95f, 1f);
        if (landing != null) {
            // the landing predictor: the block the jump under way comes down on, green when safe
            float[] c = landing[3] == 1 ? Palette.good(looks.scheme()) : Palette.bad(looks.scheme());
            outline(lines, pose, boxOf(landing[0], landing[1], landing[2], landing[0] + 1, landing[1] + 1, landing[2] + 1, cam), c[0], c[1], c[2]);
        }
        if (zone != null) outline(lines, pose, zoneBox(zone, cam), good[0], good[1], good[2]);
        for (Section sec : memory) remembered(lines, pose, sec, cam, REMEMBERED);
        if (shown != null) remembered(lines, pose, shown, cam, PICKED);
        if (path != null) {
            routeLine(lines, pose, walked, cam, colours, WALKED);
            routeLine(lines, pose, pieces, cam, colours, 1f);
            for (Jumps.Jump j : ends) {
                if (j.hardness() < 0 || j.landing() < from || j.takeoff() > to) continue;
                float[] c = colours[j.landing()];
                if (j.takeoff() >= from) squareEdges(lines, pose, square(path.get(j.takeoff()), cam), c);
                if (j.landing() <= to) squareEdges(lines, pose, square(path.get(j.landing()), cam), c);
            }
            if (looks.arrows()) arrows(lines, pose, RouteLine.every(path, cum, from, to, ARROW_EVERY, ARROW_EVERY / 2), cam);
        }
        for (Trajectories.Shot shot : shots) trajectoryLines(lines, pose, shot, cam);
        bs.endBatch(lines());
        if (looks.labels()) labels(ps, d, goals, endY);
        // #checkpoint plates: the plates offered, numbered in route order, grey as they aren't checkpoints yet
        for (int i = 0; i < plates.size(); i++)
            Gfx.worldText(ps, Integer.toString(i + 1), plates.get(i).x() + 0.5, plates.get(i).y() + LABEL_Y, plates.get(i).z() + 0.5, Screens.GREY);
        // #findjump: the kind over each landing found
        for (var f : foundJumps)
            Gfx.worldText(ps, f.result().kind(), f.to().x() + 0.5, f.to().y() + LABEL_Y, f.to().z() + 0.5, argb(GOLD));
        for (Driver.Side side : sides) {
            if (side.label().isEmpty() || side.path().isEmpty()) continue;
            double[] e = side.path().get(side.path().size() - 1);
            Gfx.worldText(ps, side.label(), e[0], e[1] + 2.2, e[2], argb(side.colour()));
        }
        for (var k : BuilderAssist.marks) {
            if (Math.abs(k.x() + 0.5 - cam.x) > BuilderAssist.LABEL_REACH || Math.abs(k.y() + 0.5 - cam.y) > BuilderAssist.LABEL_REACH
                    || Math.abs(k.z() + 0.5 - cam.z) > BuilderAssist.LABEL_REACH) continue;
            Gfx.worldText(ps, BuilderAssist.label(k), k.x() + 0.5, k.y() + 2.1, k.z() + 0.5, argb(markColour(k)));
        }
        double[] blueprintAt = Blueprint.labelAt();
        if (blueprintAt != null) Gfx.worldText(ps, Blueprint.label(), blueprintAt[0], blueprintAt[1], blueprintAt[2], argb(BLUEPRINT));
        if (measureTo != null && !SideTools.label.isEmpty())
            Gfx.worldText(ps, SideTools.label, measureTo.x() + 0.5, measureTo.y() + 1.2, measureTo.z() + 0.5, argb(SideTools.CYAN));
        for (var n : notes) Gfx.worldText(ps, n.text(), n.x() + 0.5, n.y() + 1.5, n.z() + 0.5, NOTE_TEXT);
        // the hazards come nearest first: the words go on the first HAZARD_LABELS
        for (int i = 0; i < Math.min(HAZARD_LABELS, hazards.size()); i++) {
            var h = hazards.get(i);
            Gfx.worldText(ps, HazardView.word(h.kind()), h.x() + 0.5, h.y() + 1.3, h.z() + 0.5, argb(HazardView.colour(h.kind())));
        }
        if (shown != null)
            Gfx.worldText(ps, shown.name() + " · " + shown.walked(), shown.most().x() + 0.5, shown.most().y() + 1.6,
                    shown.most().z() + 0.5, PICKED_LABEL);
        for (Trajectories.Shot shot : shots) {
            double[] at = shot.pearl() ? shot.flight().at() : null;
            if (at != null && mc.player != null && !mc.player.isCreative())
                Gfx.worldText(ps, PEARL_DAMAGE, at[0], at[1] + 2.2, at[2], argb(landingColour(shot)));
        }
        bs.endBatch();
        //? if <1.17 {
        /*com.mojang.blaze3d.systems.RenderSystem.popMatrix();
        *///?} elif <1.20.5 {
        view.popPose();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        //?}
    }

    // ---- the trajectory preview (#looks trajectory, Trajectories): the flight, the landing square, a pearl's arrival

    /** A faint shot (a bow's full power while drawing) is drawn at this alpha. */
    private static final float FAINT = 0.35f;
    /** The line fades in over its first blocks, which start under the eye, and out with distance from the camera. */
    private static final double FADE_IN = 1.5, FADE_OUT = 160;
    /** Half the landing square's side, in blocks: the spread at the distance flown, within these. */
    private static final double MIN_ZONE = 0.15, MAX_ZONE = 3;
    /** ThrownEnderpearl.onHit: the teleport hurts its thrower 5, in every version. */
    private static final String PEARL_DAMAGE = "5 damage";

    private static float[] landingColour(Trajectories.Shot shot) {
        return shot.flight().entity() >= 0 ? Palette.bad(looks.scheme()) : Palette.good(looks.scheme());
    }

    /** The landing square: flat on the face hit, its half side the spread over the length flown. */
    private static float[] landingBox(Trajectories.Shot shot, Vec3 cam) {
        double[] h = shot.flight().hit(), n = shot.flight().normal();
        double half = Math.max(MIN_ZONE, Math.min(MAX_ZONE, shot.flight().zone(io.github.svgbml.minepather.core.physics.MoveRules.current)));
        double[] c = {h[0] + n[0] * 0.01 - cam.x, h[1] + n[1] * 0.01 - cam.y, h[2] + n[2] * 0.01 - cam.z};
        float[] k = new float[6];
        for (int i = 0; i < 3; i++) {
            double e = Math.abs(n[i]) > 0.5 ? 0.005 : half;
            k[i] = (float) (c[i] - e);
            k[i + 3] = (float) (c[i] + e);
        }
        return k;
    }

    private static void trajectoryFill(VertexConsumer q, PoseStack.Pose pose, Trajectories.Shot shot, Vec3 cam) {
        float a = shot.faint() ? FAINT : 1f;
        if (shot.flight().hit() != null) {
            float[] c = landingColour(shot);
            fill(q, pose, landingBox(shot, cam), c[0], c[1], c[2], 0.3f * a);
        }
        double[] at = shot.pearl() ? shot.flight().at() : null;
        if (at != null) fill(q, pose, body(at, cam), 0.9f, 0.95f, 1f, 0.15f);
    }

    private static void trajectoryLines(VertexConsumer v, PoseStack.Pose pose, Trajectories.Shot shot, Vec3 cam) {
        float base = shot.faint() ? FAINT : 1f;
        float[] c = Palette.walk(looks.scheme());
        List<double[]> pts = shot.flight().points();
        double along = 0;
        for (int i = 1; i < pts.size(); i++) {
            double[] p0 = pts.get(i - 1), p1 = pts.get(i);
            double dx = p1[0] - p0[0], dy = p1[1] - p0[1], dz = p1[2] - p0[2];
            along += Math.sqrt(dx * dx + dy * dy + dz * dz);
            double fx = p1[0] - cam.x, fy = p1[1] - cam.y, fz = p1[2] - cam.z;
            double far = Math.sqrt(fx * fx + fy * fy + fz * fz);
            float a = base * (float) (Math.min(1, along / FADE_IN) * Math.max(0.25, 1 - far / FADE_OUT));
            line(v, pose, (float) (p0[0] - cam.x), (float) (p0[1] - cam.y), (float) (p0[2] - cam.z),
                    (float) fx, (float) fy, (float) fz, c[0], c[1], c[2], a);
        }
        if (shot.flight().hit() != null) {
            float[] l = landingColour(shot);
            outline(v, pose, landingBox(shot, cam), l[0], l[1], l[2]);
        }
        double[] at = shot.pearl() ? shot.flight().at() : null;
        if (at != null) outline(v, pose, body(at, cam), 0.9f, 0.95f, 1f);
    }

    /** A side path (#measure, #compare, #canjump): its line in its colour or its steps', 0.1 over the feet. */
    private static void sideLine(VertexConsumer v, PoseStack.Pose pose, Driver.Side side, Vec3 cam) {
        List<double[]> p = side.path();
        for (int i = 1; i < p.size(); i++) {
            float[] c = side.steps() != null && i < side.steps().length ? side.steps()[i] : side.colour();
            double[] a = p.get(i - 1), b = p.get(i);
            line(v, pose, (float) (a[0] - cam.x), (float) (a[1] + 0.1 - cam.y), (float) (a[2] - cam.z),
                    (float) (b[0] - cam.x), (float) (b[1] + 0.1 - cam.y), (float) (b[2] - cam.z), c[0], c[1], c[2], 1f);
        }
    }

    private static int argb(float[] c) {
        return 0xFF000000 | Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
    }

    /** How many hazards get their word over them, the nearest. */
    static final int HAZARD_LABELS = 64;

    /** Map notes: the block's outline and the text over it. */
    private static final float[] NOTE = {1f, 1f, 0.53f};
    private static final int NOTE_TEXT = 0xFFFFFF88;

    /** The breadcrumbs: how far from the camera they are drawn, their colour and alpha. */
    static final double TRAIL_REACH = 96;
    private static final float[] TRAIL = {0.7f, 0.7f, 0.7f};
    private static final float TRAIL_ALPHA = 0.35f;

    /** One run of the breadcrumbs, a faint line 0.05 over the feet, where both ends are within TRAIL_REACH. */
    private static void trailLine(VertexConsumer v, PoseStack.Pose pose, List<double[]> run, Vec3 cam) {
        double r2 = TRAIL_REACH * TRAIL_REACH;
        for (int i = 1; i < run.size(); i++) {
            double[] a = run.get(i - 1), b = run.get(i);
            double ax = a[0] - cam.x, az = a[2] - cam.z, bx = b[0] - cam.x, bz = b[2] - cam.z;
            if (ax * ax + az * az > r2 || bx * bx + bz * bz > r2) continue;
            line(v, pose, (float) ax, (float) (a[1] + 0.05 - cam.y), (float) az, (float) bx, (float) (b[1] + 0.05 - cam.y), (float) bz,
                    TRAIL[0], TRAIL[1], TRAIL[2], TRAIL_ALPHA);
        }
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
                                   float a, float nx, float ny, float nz) {
        //? if >=1.21.11 {
        /*v.addVertex(pose, x, y, z).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(2f);
        *///?} elif >=1.21 {
        /*v.addVertex(pose, x, y, z).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
        *///?} elif >=1.20.5 {
        /*v.vertex(pose, x, y, z).color(r, g, b, a).normal(pose, nx, ny, nz).endVertex();
        *///?} elif >=1.17 {
        v.vertex(pose.pose(), x, y, z).color(r, g, b, a).normal(pose.normal(), nx, ny, nz).endVertex();
        //?} else {
        /*v.vertex(pose.pose(), x, y, z).color(r, g, b, a).endVertex();
        *///?}
    }

    // ---- the shapes

    private static void line(VertexConsumer v, PoseStack.Pose pose, float ax, float ay, float az, float bx, float by, float bz,
                             float r, float g, float b) {
        line(v, pose, ax, ay, az, bx, by, bz, r, g, b, 1f);
    }

    private static void line(VertexConsumer v, PoseStack.Pose pose, float ax, float ay, float az, float bx, float by, float bz,
                             float r, float g, float b, float a) {
        float nx = bx - ax, ny = by - ay, nz = bz - az, len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-4f) return;
        nx /= len;
        ny /= len;
        nz /= len;
        lineVertex(v, pose, ax, ay, az, r, g, b, a, nx, ny, nz);
        lineVertex(v, pose, bx, by, bz, r, g, b, a, nx, ny, nz);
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

    /**
     * The reach map (ReachView) or the glide map (GlideView): a see-through square 0.9 wide on the floor of each cell
     * within {@code reach} blocks of the camera, in the cell's colour. The cells were built once, when the map was made.
     */
    private static void reachCells(VertexConsumer q, PoseStack.Pose pose, float[] c, int n, Vec3 cam, double reach) {
        double r2 = reach * reach;
        for (int i = 0, k = 0; i < n; i++, k += 7) {
            double dx = c[k] + 0.5 - cam.x, dz = c[k + 2] + 0.5 - cam.z;
            if (dx * dx + dz * dz > r2) continue;
            float x0 = (float) (dx - 0.45), x1 = (float) (dx + 0.45), z0 = (float) (dz - 0.45), z1 = (float) (dz + 0.45);
            float y = (float) (c[k + 1] + 0.02 - cam.y), r = c[k + 3], g = c[k + 4], b = c[k + 5], a = c[k + 6];
            vertex(q, pose, x0, y, z0, r, g, b, a);
            vertex(q, pose, x0, y, z1, r, g, b, a);
            vertex(q, pose, x1, y, z1, r, g, b, a);
            vertex(q, pose, x1, y, z0, r, g, b, a);
        }
    }

    /** How the route is drawn (#looks): width, dashes, arrows, colours… */
    static Looks looks = Looks.DEFAULT;

    private static final boolean[] TOP = {false, true, false, false, false, false};

    /** The path and take-off the landing zone was worked out for, and the zone (null: none). */
    private static List<double[]> zonedFor;
    private static int zonedAt = -1;
    private static Hardness.Zone zone;

    /**
     * The landing zone ({@link Hardness#landingZone}) of the next jump on the drawn route ({@link JumpCard#next}),
     * worked out once per path and take-off; null when there is none, or the next jump is a climb or a step down.
     */
    private static Hardness.Zone zone() {
        JumpCard.Next n = JumpCard.next();
        if (n == null || n.jump().hardness() < 0) return null;
        if (n.path() != zonedFor || n.jump().takeoff() != zonedAt) {
            zone = Hardness.landingZone(n.world(), n.path(), n.jump().takeoff(), n.jump().landing());
            zonedFor = n.path();
            zonedAt = n.jump().takeoff();
        }
        return zone;
    }

    /** The zone as a flat box 0.01 thick, a hair over the floor; camera-relative. */
    private static float[] zoneBox(Hardness.Zone z, Vec3 cam) {
        float y = (float) (z.y() - cam.y) + 0.01f;
        return new float[]{(float) (z.x0() - cam.x), y, (float) (z.z0() - cam.z), (float) (z.x1() - cam.x), y + 0.01f, (float) (z.z1() - cam.z)};
    }

    /** Width of the band along the path, in blocks. */
    static float width() {
        return (float) looks.width();
    }

    /**
     * The point of the drawn route the player is at, from which it is drawn ahead: during a goto the plan's
     * (Driver.pathFrom); on a #path route the coach's step while it shows, else 0 (the whole route is ahead).
     */
    static int step() {
        Driver d = MinePatherClient.DRIVER;
        List<double[]> path = d.pathToDraw();
        // during a route flythrough of this path: the flythrough's point, so the route ahead of the camera shows
        if (Freecam.flownFrom(path)) return Freecam.flythroughPose().step();
        if (path != null && path != d.shownPath()) return Math.max(0, d.pathFrom());
        return Math.max(0, Coach.step());
    }

    /** How opaque the band is ahead of the player; and the part walked, this many blocks behind them. */
    private static final float BAND = 0.55f, WALKED = 0.15f;
    /** How opaque the route seen through walls (#looks throughwalls) is. */
    private static final float THROUGH = 0.25f;
    private static final double BEHIND = 10;
    /** Flowing dots (#looks flow): one every this many blocks, moving this many blocks a second toward the goal. */
    private static final double FLOW_EVERY = 2, FLOW_SPEED = 4;

    /** A dashed route: this long a dash, this long a gap, in blocks. */
    private static final double DASH = 0.5, GAP = 0.35;
    /** Arrows on the route: one every this many blocks. */
    private static final double ARROW_EVERY = 4;

    /**
     * How far above the feet the path is drawn. The feet stand on the hitbox, and some blocks are drawn higher than
     * it: snow layers by 2 pixels (one layer has no hitbox but is drawn 2 pixels tall), soul sand and mud too. A path
     * drawn lower is hidden inside them, which on snow looks like a path going through the blocks.
     */
    static final float LIFT = 0.15f;

    /** Draw the route's line (#path hide / show); the goal and checkpoint boxes show either way. */
    static boolean showRoute = true;
    /** Colour the route by how hard each jump is (Settings); off, it is all the walking colour. */
    static boolean byDifficulty = true;
    /**
     * The path the colours were worked out for (it doesn't change while drawn), whether they were by difficulty, and
     * in which scheme.
     */
    private static List<double[]> coloured;
    private static boolean colouredBy;
    private static Palette.Scheme colouredIn;
    private static float[][] colours;
    /** The path whose lengths along it ({@link RouteLine#lengths}) were worked out, and those lengths. */
    private static List<double[]> measured;
    private static double[] lengths;

    /** The lengths along {@code path}, worked out once per path object. */
    static double[] lengths(List<double[]> path) {
        if (path != measured) {
            lengths = RouteLine.lengths(path);
            measured = path;
        }
        return lengths;
    }

    /**
     * The colour of each step of the path (step i goes from point i - 1 to i): the walking colour on the ground,
     * and for a jump ({@link Jumps}), from its take-off to its landing, the easy to hard colours of {@link Palette}
     * (yellow to red, or blue to orange) by its hardness. A step up a slab or a stair, a swim, a climb or a step off a
     * ledge onto the floor below keeps the walking colour.
     */
    static float[][] colours(List<double[]> path) {
        Palette.Scheme s = looks.scheme();
        if (path == coloured && byDifficulty == colouredBy && s == colouredIn) return colours;
        float[][] c = new float[path.size()][];
        java.util.Arrays.fill(c, Palette.walk(s));
        if (byDifficulty)
            for (Jumps.Jump j : jumps(path)) {
                if (j.hardness() < 0) continue;
                float[] k = Palette.jump(s, j.hardness());
                for (int i = j.takeoff() + 1; i <= j.landing(); i++) c[i] = k;
            }
        coloured = path;
        colouredBy = byDifficulty;
        colouredIn = s;
        colours = c;
        return c;
    }

    /** The path the air steps were found for, and which they are. */
    private static List<double[]> airFor;
    private static boolean[] airOf;

    /**
     * Which steps of the path are in the air of a jump (step i goes from point i - 1 to i): from a take-off to its
     * landing, for the jumps {@link #colours} colours (hardness 0 or more). Worked out once per path object.
     */
    static boolean[] air(List<double[]> path) {
        if (path == airFor) return airOf;
        boolean[] a = new boolean[path.size()];
        for (Jumps.Jump j : jumps(path))
            if (j.hardness() >= 0) for (int i = j.takeoff() + 1; i <= j.landing(); i++) a[i] = true;
        if (Minecraft.getInstance().level == null) return a; // no jumps found yet: don't keep that
        airFor = path;
        airOf = a;
        return a;
    }

    /** A flat square 0.3 wide, a hair over the feet at {@code feet}; camera-relative. */
    private static float[] square(double[] feet, Vec3 cam) {
        float x = (float) (feet[0] - cam.x), y = (float) (feet[1] - cam.y) + 0.02f, z = (float) (feet[2] - cam.z);
        return new float[]{x - 0.15f, y, z - 0.15f, x + 0.15f, y, z + 0.15f};
    }

    /** The four edges of a flat square from {@link #square}, in colour c a little darker. */
    private static void squareEdges(VertexConsumer v, PoseStack.Pose pose, float[] k, float[] c) {
        float r = c[0] * 0.6f, g = c[1] * 0.6f, b = c[2] * 0.6f, y = k[1];
        line(v, pose, k[0], y, k[2], k[3], y, k[2], r, g, b);
        line(v, pose, k[3], y, k[2], k[3], y, k[5], r, g, b);
        line(v, pose, k[3], y, k[5], k[0], y, k[5], r, g, b);
        line(v, pose, k[0], y, k[5], k[0], y, k[2], r, g, b);
    }

    /** The top face of block {x, y, z} (of its collision box; a full block's without one), 0.003 over it. */
    private static float[] topOf(Minecraft mc, int[] at, Vec3 cam) {
        BlockPos pos = new BlockPos(at[0], at[1], at[2]);
        var shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
        double top = shape.isEmpty() ? 1 : shape.bounds().maxY;
        float y = (float) (at[1] + top - cam.y) + 0.003f;
        return new float[]{(float) (at[0] - cam.x), y, (float) (at[2] - cam.z), (float) (at[0] + 1 - cam.x), y, (float) (at[2] + 1 - cam.z)};
    }

    /** A jump's colour on the line as an ARGB colour for the HUD: easy (hardness 0) to hard (1). */
    static int hardColour(double hardness) {
        return Palette.argb(Palette.jump(looks.scheme(), hardness));
    }

    /** Good (a safe landing, a made jump) and bad, as ARGB colours for the HUD, in the scheme of #looks. */
    static int goodColour() {
        return Palette.argb(Palette.good(looks.scheme()));
    }

    static int badColour() {
        return Palette.argb(Palette.bad(looks.scheme()));
    }

    /** The last two paths whose jumps were found (the shown route and the plan being run), newest first. */
    private static List<double[]> jumpsFor, jumpsFor2;
    private static List<Jumps.Jump> jumpsOf = List.of(), jumpsOf2 = List.of();

    /**
     * The jumps on {@code path} (see {@link Jumps}), worked out once per path object: it doesn't change while drawn
     * or run. Empty with no level.
     */
    static List<Jumps.Jump> jumps(List<double[]> path) {
        if (path == jumpsFor) return jumpsOf;
        if (path == jumpsFor2) return jumpsOf2;
        var level = Minecraft.getInstance().level;
        if (level == null) return List.of();
        List<Jumps.Jump> j = Jumps.of(path, ground(level));
        jumpsFor2 = jumpsFor;
        jumpsOf2 = jumpsOf;
        jumpsFor = path;
        jumpsOf = j;
        return j;
    }


    /**
     * The game's level as {@link Jumps} asks it: water, lava or a ladder or vine at the feet, and whether the body's
     * column holds no collision box.
     */
    static Jumps.Ground ground(net.minecraft.world.level.Level level) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        return new Jumps.Ground() {
            private net.minecraft.world.level.block.state.BlockState state(double x, double y, double z) {
                at.set(net.minecraft.util.Mth.floor(x), net.minecraft.util.Mth.floor(y + 0.01), net.minecraft.util.Mth.floor(z));
                return level.getBlockState(at);
            }

            @Override
            public boolean fluid(double x, double y, double z) {
                return !state(x, y, z).getFluidState().isEmpty();
            }

            @Override
            public boolean climbable(double x, double y, double z) {
                return state(x, y, z).is(net.minecraft.tags.BlockTags.CLIMBABLE);
            }

            @Override
            public boolean open(double x, double z, double lo, double hi) {
                return level.noCollision(new net.minecraft.world.phys.AABB(x - 0.3, lo, z - 0.3, x + 0.3, hi, z + 0.3));
            }
        };
    }

    /**
     * The route as a band {@link #width} wide that turns its face to the camera (a line has a fixed thin width on
     * screen): a quad per piece ({@link RouteLine#pieces}: a whole step, or a dash), its sides out across the piece
     * and the line of sight, at alpha a; none on the steps {@code air} marks.
     */
    private static void ribbon(VertexConsumer q, PoseStack.Pose pose, List<double[]> pieces, Vec3 cam, float[][] colours, float a,
                               boolean[] air) {
        band(q, pose, pieces, cam, colours, a, air, 0, false);
    }

    /**
     * The band of {@link #ribbon}, with the steps {@code air} marks {@code airScale} as wide (0: left out); with
     * {@code near}, every corner pulled toward the camera ({@link #near}), so it shows through walls.
     */
    private static void band(VertexConsumer q, PoseStack.Pose pose, List<double[]> pieces, Vec3 cam, float[][] colours, float a,
                             boolean[] air, float airScale, boolean near) {
        float[] v = new float[3];
        for (double[] p : pieces) {
            float half = width() / 2;
            if (air[(int) p[6]]) {
                if (airScale <= 0) continue; // in a jump's air the thin line alone draws the arc
                half *= airScale;
            }
            float[] c = colours[(int) p[6]];
            float r = c[0], g = c[1], b = c[2];
            float ax = (float) (p[0] - cam.x), ay = (float) (p[1] - cam.y + LIFT), az = (float) (p[2] - cam.z);
            float bx = (float) (p[3] - cam.x), by = (float) (p[4] - cam.y + LIFT), bz = (float) (p[5] - cam.z);
            if ((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az) < 1e-8f) continue;
            float[] s = side(ax, ay, az, bx, by, bz);
            if (s == null) continue; // looking straight along it
            float sx = s[0] * half, sy = s[1] * half, sz = s[2] * half;
            float[][] corners = {{ax + sx, ay + sy, az + sz}, {ax - sx, ay - sy, az - sz}, {bx - sx, by - sy, bz - sz}, {bx + sx, by + sy, bz + sz}};
            for (float[] k : corners) {
                if (near) near(k);
                vertex(q, pose, k[0], k[1], k[2], r, g, b, a);
            }
        }
    }

    /** How far from the camera the route seen through walls is drawn, in blocks: nearer than any wall can be. */
    private static final float NEAR = 0.2f;

    /**
     * Pulls the camera-relative point v along its line to the eye until it is {@link #NEAR} away (unchanged when
     * nearer): it keeps its pixel and lands in front of everything, as {@code headBox} does with a head.
     */
    static void near(float[] v) {
        float d = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (d <= NEAR) return;
        float f = NEAR / d;
        v[0] *= f;
        v[1] *= f;
        v[2] *= f;
    }

    /**
     * The unit vector across the camera-relative segment a to b and the line of sight to its middle (the camera is at
     * 0 0 0); null when looking straight along it.
     */
    private static float[] side(float ax, float ay, float az, float bx, float by, float bz) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float vx = (ax + bx) / 2, vy = (ay + by) / 2, vz = (az + bz) / 2;
        float sx = dy * vz - dz * vy, sy = dz * vx - dx * vz, sz = dx * vy - dy * vx;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6f) return null;
        return new float[]{sx / sl, sy / sl, sz / sl};
    }

    /** The thin line along the band's pieces, in their steps' colours, at alpha a. */
    private static void routeLine(VertexConsumer v, PoseStack.Pose pose, List<double[]> pieces, Vec3 cam, float[][] colours, float a) {
        for (double[] p : pieces) {
            float[] c = colours[(int) p[6]];
            line(v, pose, (float) (p[0] - cam.x), (float) (p[1] - cam.y + LIFT), (float) (p[2] - cam.z),
                    (float) (p[3] - cam.x), (float) (p[4] - cam.y + LIFT), (float) (p[5] - cam.z), c[0], c[1], c[2], a);
        }
    }

    /**
     * Flowing dots ({@link RouteLine#every} at a moving offset): a white square 0.12 wide at each point, a hair over
     * the band, its face turned to the camera.
     */
    private static void dots(VertexConsumer q, PoseStack.Pose pose, List<double[]> points, Vec3 cam) {
        float h = 0.06f, a = 0.85f;
        for (double[] p : points) {
            float x = (float) (p[0] - cam.x), y = (float) (p[1] - cam.y + LIFT + 0.02), z = (float) (p[2] - cam.z);
            // u: level and across the line of sight; w: up the screen, across both
            float l = (float) Math.sqrt(x * x + z * z);
            if (l < 1e-3f) continue;
            float ux = -z / l, uz = x / l;
            float wx = -uz * y, wy = uz * x - ux * z, wz = ux * y;
            float wl = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
            if (wl < 1e-6f) continue;
            ux *= h;
            uz *= h;
            wx *= h / wl;
            wy *= h / wl;
            wz *= h / wl;
            vertex(q, pose, x - ux - wx, y - wy, z - uz - wz, 1f, 1f, 1f, a);
            vertex(q, pose, x + ux - wx, y - wy, z + uz - wz, 1f, 1f, 1f, a);
            vertex(q, pose, x + ux + wx, y + wy, z + uz + wz, 1f, 1f, 1f, a);
            vertex(q, pose, x - ux + wx, y + wy, z - uz + wz, 1f, 1f, 1f, a);
        }
    }

    /**
     * Chevrons pointing along the route at {@code points} ({@link RouteLine#every}: {x, y, z, dx, dy, dz}): two white
     * lines from each point, 0.3 back along the route and 0.15 out to each side of the band, a hair above it.
     */
    private static void arrows(VertexConsumer v, PoseStack.Pose pose, List<double[]> points, Vec3 cam) {
        for (double[] p : points) {
            float x = (float) (p[0] - cam.x), y = (float) (p[1] - cam.y + LIFT + 0.01), z = (float) (p[2] - cam.z);
            float bx = x - 0.3f * (float) p[3], by = y - 0.3f * (float) p[4], bz = z - 0.3f * (float) p[5];
            float[] s = side(bx, by, bz, x, y, z);
            if (s == null) continue;
            float ox = 0.15f * s[0], oy = 0.15f * s[1], oz = 0.15f * s[2];
            line(v, pose, bx + ox, by + oy, bz + oz, x, y, z, 1f, 1f, 1f);
            line(v, pose, bx - ox, by - oy, bz - oz, x, y, z, 1f, 1f, 1f);
        }
    }

    private static final float[] REMEMBERED = {0.5f, 0.4f, 0.65f};

    /** A remembered section as a line through its blocks, in colour c: faint violet under the planned route. */
    private static void remembered(VertexConsumer v, PoseStack.Pose pose, Section sec, Vec3 cam, float[] c) {
        List<Section.Pos> at = sec.at();
        for (int i = 1; i < at.size(); i++) {
            Section.Pos a = at.get(i - 1), b = at.get(i);
            line(v, pose, (float) (a.x() + 0.5 - cam.x), (float) (a.y() - cam.y + 0.05), (float) (a.z() + 0.5 - cam.z),
                    (float) (b.x() + 0.5 - cam.x), (float) (b.y() - cam.y + 0.05), (float) (b.z() + 0.5 - cam.z), c[0], c[1], c[2]);
        }
    }

    // ---- show barriers: a faint red box on each barrier's hitbox (see Barriers), yellow on light blocks, grey on
    // structure voids, and the world border's grid; #walls show: the walls in orange

    private static final float[] BARRIER = {1f, 0.3f, 0.3f}, BARRIER_EDGE = {0.85f, 0.25f, 0.25f}, WALL = {1f, 0.55f, 0.1f},
            LIGHT = {1f, 0.9f, 0.3f}, LIGHT_EDGE = {0.85f, 0.75f, 0.2f}, VOID = {0.7f, 0.7f, 0.7f}, VOID_EDGE = {0.55f, 0.55f, 0.55f},
            BORDER = {0.35f, 0.6f, 1f};

    /**
     * Show barriers' world border: the grid ({@link BorderGrid}) on each side within {@link BorderGrid#REACH} blocks
     * of the player; empty further off.
     */
    private static List<double[]> border(Minecraft mc) {
        if (mc.level == null || mc.player == null) return List.of();
        var b = mc.level.getWorldBorder();
        return BorderGrid.lines(b.getMinX(), b.getMaxX(), b.getMinZ(), b.getMaxZ(), mc.player.getX(), mc.player.getY(), mc.player.getZ());
    }

    /** The faces Barriers.Shape holds, see-through, in colour c: a wall glows as one wall. */
    private static void barrierGlow(VertexConsumer q, PoseStack.Pose pose, Barriers.Shape b, Vec3 cam, float[] c) {
        float dx = (float) (b.ox() - cam.x), dy = (float) (b.oy() - cam.y), dz = (float) (b.oz() - cam.z);
        float[] f = b.faces();
        for (int i = 0; i < f.length; i += 3) vertex(q, pose, f[i] + dx, f[i + 1] + dy, f[i + 2] + dz, c[0], c[1], c[2], 0.12f);
    }

    /** The outline Barriers.Shape holds, in colour c: no lines between the blocks of a wall. */
    private static void barrierEdges(VertexConsumer v, PoseStack.Pose pose, Barriers.Shape b, Vec3 cam, float[] c) {
        float dx = (float) (b.ox() - cam.x), dy = (float) (b.oy() - cam.y), dz = (float) (b.oz() - cam.z);
        float[] e = b.edges();
        for (int i = 0; i < e.length; i += 6)
            line(v, pose, e[i] + dx, e[i + 1] + dy, e[i + 2] + dz, e[i + 3] + dx, e[i + 4] + dy, e[i + 5] + dz, c[0], c[1], c[2]);
    }

    /** The walls the shape below was built from, at which of their changes, and the shape (null: none). */
    private static Object wallsBuiltOf;
    private static int wallsBuiltAt;
    private static Barriers.Shape wallShape;

    /**
     * The walls of this world (core Barriers: what #alternative walled off, and walls a goto learned) as a shape to
     * draw like the barriers, built again only when they change; null with none.
     */
    private static Barriers.Shape walls(Minecraft mc) {
        var w = MinePatherClient.DRIVER.wallsOf(mc.level);
        if (w == null || w.isEmpty() || mc.player == null) return null;
        if (w != wallsBuiltOf || w.changes() != wallsBuiltAt) {
            it.unimi.dsi.fastutil.longs.LongOpenHashSet cells = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            w.forEach(k -> cells.add(BlockPos.asLong(io.github.svgbml.minepather.core.world.World.keyX(k),
                    io.github.svgbml.minepather.core.world.World.keyY(k), io.github.svgbml.minepather.core.world.World.keyZ(k))));
            wallShape = Barriers.Shape.of(cells, Compat.blockX(mc.player), Compat.blockY(mc.player), Compat.blockZ(mc.player));
            wallsBuiltOf = w;
            wallsBuiltAt = w.changes();
        }
        return wallShape;
    }


    /**
     * Where the frame is really drawn from, camera-relative. Before 1.20.5 the view bobbing (and the hurt shake) sit
     * in the projection matrix, which moves the eye up to a tenth of a block off the camera while walking: nothing
     * for the world, but a head box or a beam pulled in front of everything would swing far across the screen. The eye is the
     * point the projection sends to (0, 0, 1, 0); the pose turns it back into world directions.
     */
    private static double[] eye(PoseStack.Pose pose) {
        //? if >=1.19.3 && <1.20.5 {
        org.joml.Vector4f e = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix())
                .invert().transform(new org.joml.Vector4f(0, 0, 1, 0));
        if (Math.abs(e.w) < 1e-6f) return new double[3];
        e.div(e.w);
        e.w = 1;
        new org.joml.Matrix4f(pose.pose()).invert().transform(e);
        return new double[]{e.x, e.y, e.z};
        //?} else {
        /*return new double[3];
        *///?}
    }

    /** #builder's mark: 0.25 high, 0.5 over the top of a full block, inset from its sides. */
    private static float[] markBox(BuilderAssist.Mark k, Vec3 cam) {
        float in = 0.15f;
        return new float[]{(float) (k.x() + in - cam.x), (float) (k.y() + 1.5 - cam.y), (float) (k.z() + in - cam.z),
                (float) (k.x() + 1 - in - cam.x), (float) (k.y() + 1.75 - cam.y), (float) (k.z() + 1 - in - cam.z)};
    }

    private static float[] markColour(BuilderAssist.Mark k) {
        if (!k.made()) return Palette.bad(looks.scheme());
        return k.hardness() < 0 ? Palette.walk(looks.scheme()) : Palette.jump(looks.scheme(), k.hardness());
    }

    /** Whether block (x, y, z) is within {@code reach} of the camera on every axis. */
    private static boolean near(int x, int y, int z, Vec3 cam, double reach) {
        return Math.abs(x + 0.5 - cam.x) <= reach && Math.abs(y + 0.5 - cam.y) <= reach && Math.abs(z + 0.5 - cam.z) <= reach;
    }

    private static float[] blockBox(int x, int y, int z, Vec3 cam) {
        float e = 0.002f;
        return new float[]{(float) (x - cam.x) - e, (float) (y - cam.y) - e, (float) (z - cam.z) - e,
                (float) (x + 1 - cam.x) + e, (float) (y + 1 - cam.y) + e, (float) (z + 1 - cam.z) + e};
    }

    // ---- #find: a gold box and a beam on each block still to find, a green outline on found ones (see Finder)

    /** How high a beam reaches, in blocks: over the hills and trees around it, and seen from far off. */
    static final int BEAM = 160;
    private static final float[] GOLD = {1f, 0.8f, 0.1f}, FOUND = {0.35f, 0.9f, 0.4f}, GROUP = {1f, 0.55f, 0.15f},
            BIOME = {0.3f, 0.85f, 1f};
    /** #generate's blueprint: the blocks still to place. */
    static final float[] BLUEPRINT = {1f, 0.9f, 0.2f};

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
     * A beam {@link #BEAM} blocks up from the top of the block at {x, y, z}: the block may be hidden in a hedge or
     * under the floor, the beam shows above it.
     */
    private static void beam(VertexConsumer q, PoseStack.Pose pose, int[] at, Vec3 cam, float[] c) {
        if (!looks.beam()) return;
        double x = at[0] + 0.5 - cam.x, z = at[2] + 0.5 - cam.z;
        beam(q, pose, x, at[1] + 1 - cam.y, z, c, beamHalf(x, z));
    }

    /** The goal's beam from (x, y, z) up. */
    private static void goalBeam(VertexConsumer q, PoseStack.Pose pose, double x, double y, double z, Vec3 cam, float[] c) {
        if (!looks.beam()) return;
        beam(q, pose, x - cam.x, y - cam.y, z - cam.z, c, beamHalf(x - cam.x, z - cam.z));
    }

    /**
     * The half width of a beam's bright core at (x, z), camera-relative: 0.15 blocks near, and wider the further
     * off, so it stays a few pixels wide on screen however far it is.
     */
    private static float beamHalf(double x, double z) {
        return (float) Math.max(0.15, Math.hypot(x, z) * 0.004);
    }

    /** How much wider than the core a beam's glow is, on each side. */
    private static final float GLOW = 3.5f;

    /** A beam's core and glow where nothing hides them, and how strong it shows through blocks, of that. */
    private static final float CORE_A = 0.9f, GLOW_A = 0.3f, HIDDEN = 0.4f;

    /**
     * The beam from (x, y0, z), camera-relative, up; {@code half} the half width of its core. A bright core (the
     * colour lightened toward white) inside a soft glow that fades out to its edges, solid for most of its height and
     * fading out over the top quarter. It is drawn twice: as it is, and faint in front of everything (each corner
     * pulled along its line to the eye, so it keeps its pixels), so behind a hill or a tree it still shows, dimmer.
     */
    private static void beam(VertexConsumer q, PoseStack.Pose pose, double bx, double by, double bz, float[] c, float half) {
        float x = (float) bx, z = (float) bz;
        // across the beam and the way to it, level: (-z, 0, x) normalised
        float l = (float) Math.sqrt(x * x + z * z);
        if (l < 1e-3f) return;
        float ux = -z / l, uz = x / l;
        float y0 = (float) by, y1 = y0 + BEAM * 0.75f, y2 = y0 + BEAM;
        float[] core = {c[0] + (1 - c[0]) * 0.45f, c[1] + (1 - c[1]) * 0.45f, c[2] + (1 - c[2]) * 0.45f};
        double[] eye = eye(pose);
        for (int pass = 0; pass < 2; pass++) {
            float k = pass == 0 ? 1 : HIDDEN;
            float[] e = pass == 0 ? null : new float[]{(float) eye[0], (float) eye[1], (float) eye[2]};
            for (int side = -1; side <= 1; side += 2) {
                // the glow: from the core's edge (its alpha) out to nothing
                float in = half * side, out = half * GLOW * side;
                beamQuad(q, pose, x, z, ux, uz, in, out, y0, y1, c, GLOW_A * k, 0, GLOW_A * k, 0, e);
                beamQuad(q, pose, x, z, ux, uz, in, out, y1, y2, c, GLOW_A * k, 0, 0, 0, e);
            }
            beamQuad(q, pose, x, z, ux, uz, -half, half, y0, y1, core, CORE_A * k, CORE_A * k, CORE_A * k, CORE_A * k, e);
            beamQuad(q, pose, x, z, ux, uz, -half, half, y1, y2, core, CORE_A * k, CORE_A * k, 0, 0, e);
        }
    }

    /**
     * One upright quad of a beam, from {@code a} to {@code b} across it and {@code y0} to {@code y1} up, with the
     * alpha at each of its four corners (a at the bottom, b at the bottom, a at the top, b at the top). With an eye,
     * each corner is pulled in front of everything along its line to that eye.
     */
    private static void beamQuad(VertexConsumer q, PoseStack.Pose pose, float x, float z, float ux, float uz, float a, float b,
                                 float y0, float y1, float[] c, float a0, float b0, float a1, float b1, float[] eye) {
        float[][] k = {{x + ux * a, y0, z + uz * a, a0}, {x + ux * b, y0, z + uz * b, b0},
                {x + ux * b, y1, z + uz * b, b1}, {x + ux * a, y1, z + uz * a, a1}};
        for (float[] v : k) {
            if (eye != null) {
                float[] w = {v[0] - eye[0], v[1] - eye[1], v[2] - eye[2]};
                near(w);
                v[0] = w[0] + eye[0];
                v[1] = w[1] + eye[1];
                v[2] = w[2] + eye[2];
            }
            vertex(q, pose, v[0], v[1], v[2], c[0], c[1], c[2], v[3]);
        }
    }


    /** The box from block corner (x0, y0, z0) to (x1, y1, z1), a hair bigger; camera-relative. */
    private static float[] boxOf(int x0, int y0, int z0, int x1, int y1, int z1, Vec3 cam) {
        return boxOf(x0, y0, z0, x1, y1, z1, cam, 0.002f);
    }

    /** #train's gap layer lies this far over the ground, so it doesn't flicker with the ground's top. */
    private static final float GAP_LIFT = 0.02f;

    /** The same, {@code e} bigger each way. */
    private static float[] boxOf(int x0, int y0, int z0, int x1, int y1, int z1, Vec3 cam, float e) {
        return new float[]{(float) (x0 - cam.x) - e, (float) (y0 - cam.y) - e, (float) (z0 - cam.z) - e,
                (float) (x1 - cam.x) + e, (float) (y1 - cam.y) + e, (float) (z1 - cam.z) + e};
    }

    /** The time trial's best-run ghost: gold. */
    static final int BEST_ARGB = 0xFFD24A;
    private static final float[] BEST_GHOST = {0xFF / 255f, 0xD2 / 255f, 0x4A / 255f};

    /** Whether drawing the ghost in the player's skin failed this session: it is a box from then on. */
    private static boolean skinFailed;

    /**
     * The coach's ghost in your skin ({@link Gfx#ghost}), in the tint of #looks. If that fails (a game version that
     * draws players another way), it says so once in chat and the ghost is a box for the rest of the session.
     */
    private static void skinnedGhost(PoseStack ps, Minecraft mc, Coach.Ghost g, int argb) {
        try {
            Gfx.ghost(ps, g, argb);
        } catch (RuntimeException | LinkageError e) {
            skinFailed = true;
            if (mc.player != null)
                mc.player.displayClientMessage(Compat.text("[MinePather] can't draw the ghost in your skin here ("
                        + e.getClass().getSimpleName() + "); it is a box from now on"), false);
        }
    }

    /** The coach's ghost player: the player's hitbox (0.6 wide, 1.8 tall) with its feet at {@code feet}. */
    private static float[] body(double[] feet, Vec3 cam) {
        return new float[]{(float) (feet[0] - 0.3 - cam.x), (float) (feet[1] - cam.y), (float) (feet[2] - 0.3 - cam.z),
                (float) (feet[0] + 0.3 - cam.x), (float) (feet[1] + 1.8 - cam.y), (float) (feet[2] + 0.3 - cam.z)};
    }

    /** How high over a goal's feet block (or an area's floor) its label is. */
    private static final double LABEL_Y = 1.6;

    /**
     * Over each checkpoint its number (the leg it ends: during a goto counted from the leg under way, on a shown path
     * from 1), and over the goal "goal" when there are checkpoints; white, see {@link Gfx#worldText}. A height or
     * surface goal has no box, so no label.
     */
    private static void labels(PoseStack ps, Driver d, List<Goal> goals, double endY) {
        boolean going = d.target() != null;
        boolean checkpoints = going ? d.legs() > 1 : goals.size() > 1;
        if (!checkpoints) return;
        for (int i = 0; i < goals.size(); i++) {
            String s = i == goals.size() - 1 ? "goal" : Integer.toString(going ? d.leg() + i : i + 1);
            Goal g = goals.get(i);
            if (g instanceof Goal.Block b) Gfx.worldText(ps, s, b.x() + 0.5, b.y() + LABEL_Y, b.z() + 0.5, Screens.WHITE);
            else if (g instanceof Goal.Area a)
                Gfx.worldText(ps, s, (a.x1() + a.x2() + 1) / 2.0, endY + LABEL_Y, (a.z1() + a.z2() + 1) / 2.0, Screens.WHITE);
        }
    }

    /** The goal's colour (green), or a checkpoint's (yellow); bluish green and yellow in the colour-blind scheme. */
    private static float[] colour(boolean goal) {
        return goal ? Palette.goal(looks.scheme()) : Palette.checkpoint(looks.scheme());
    }

    /** The four sides of area a as thin bars along the ground at feet height y; camera-relative. */
    private static float[][] frame(Goal.Area a, double y, Vec3 cam) {
        float w = 0.08f, h = 0.08f;
        float x0 = (float) (a.x1() - cam.x), x1 = (float) (a.x2() + 1 - cam.x), z0 = (float) (a.z1() - cam.z), z1 = (float) (a.z2() + 1 - cam.z);
        float y0 = (float) (y - cam.y) + 0.01f, y1 = y0 + h;
        return new float[][]{{x0, y0, z0, x1, y1, z0 + w}, {x0, y0, z1 - w, x1, y1, z1},
                {x0, y0, z0, x0 + w, y1, z1}, {x1 - w, y0, z0, x1, y1, z1}};
    }

    /** The block the feet end up in, a hair bigger so its faces don't flicker against the world; camera-relative. */
    private static float[] box(Goal.Block g, Vec3 cam) {
        float e = 0.002f;
        return new float[]{(float) (g.x() - cam.x) - e, (float) (g.y() - cam.y) - e, (float) (g.z() - cam.z) - e,
                (float) (g.x() + 1 - cam.x) + e, (float) (g.y() + 1 - cam.y) + e, (float) (g.z() + 1 - cam.z) + e};
    }
}
