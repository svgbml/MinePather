package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The jump toggles (MinePather+'s #toggle longjumps, momentum, diagonals, upjumps, tdhh, slime, ladderjumps,
 * waterjumps and thinlandings; the PlanSettings fields {@code allow*}): follows one move of the planner tick by tick
 * and says when it makes a jump of a kind switched off, so the planner drops the move. The kinds are read as the jump
 * card names them ({@link JumpKind#measure}). With every one on (the default) the planner makes none of these.
 */
final class JumpFilter {
    /** A jump across a gap this long or longer is a long jump (a "quad", 4b). */
    static final int LONG_GAP = 4;
    /** A falling speed (blocks a tick) past which a landing on slime bounces you back up. */
    static final double BOUNCE_VY = -0.1;
    /**
     * How far back along the way it moves the planner looks for the block a move's first tick leaves from: the feet
     * stood over a block a tick before, and a sprint covers under this in a tick past the 0.3 a body overhangs.
     */
    static final double BACK = 0.5;

    private final PlanSettings s;
    private final World w;
    /** The feet each tick of the move, from where it starts. */
    private final List<double[]> path = new ArrayList<>();
    /** The point the current jump left the ground from, or -1 while not in the air. */
    private int takeoff = -1;
    /** The current jump went up (a jump, not a step off a ledge), and from a ladder or vine. */
    private boolean jumped, fromClimb;
    /** The point of the last landing in this move, or {@link Integer#MIN_VALUE}; 0 when the move starts on one. */
    private int lastLanding;
    /** The feet a tick before the move's last one: the next move's {@code before}; null with fewer than two. */
    double[] beforeEnd() {
        return path.size() < 2 ? null : path.get(path.size() - 2);
    }

    /** This move ended a jump with a landing: the next move's start is right after one (see momentum). */
    boolean landed;

    /** Whether any jump toggle is off, so the planner needs a filter at all. */
    static boolean any(PlanSettings s) {
        return !(s.allowLongJumps && s.allowMomentum && s.allowDiagonals && s.allowUpJumps && s.allowTrapdoorHeadHitters
                && s.allowSlime && s.allowLadderJumps && s.allowWaterJumps && s.allowThinLandings);
    }

    /**
     * For a move from {@code start}; {@code before}: the feet a tick before it (from the move before), or null;
     * {@code afterLanding}: the move before it ended on a jump's landing.
     */
    JumpFilter(PlanSettings s, World w, PlayerSim start, double[] before, boolean afterLanding) {
        this.s = s;
        this.w = w;
        // where the feet were a tick before the start: a jump on the move's first tick can leave from past the block's
        // edge, and JumpKind finds the block jumped from by stepping back to a point with floor under it. Without the
        // move before (the search's first), about half a block back along the way it moves
        double v = Math.hypot(start.vx, start.vz);
        if (before != null) path.add(before);
        else if (start.onGround && v > 1e-3)
            path.add(new double[]{start.x - start.vx / v * BACK, start.y, start.z - start.vz / v * BACK});
        this.lastLanding = afterLanding ? path.size() : Integer.MIN_VALUE;
        path.add(new double[]{start.x, start.y, start.z});
    }

    private static boolean stands(PlayerSim p) {
        return p.onGround || p.inWater || p.onClimbable();
    }

    /**
     * After one tick of the move: {@code was} the player before it (stood, climbed, how fast they fell), {@code p}
     * after. False when the tick makes a jump of a kind that is off.
     */
    boolean tick(boolean wasStanding, boolean wasClimbing, double vyBefore, PlayerSim p) {
        path.add(new double[]{p.x, p.y, p.z});
        int i = path.size() - 1;
        // a fall onto slime that bounces back up
        if (!s.allowSlime && vyBefore < BOUNCE_VY && p.vy > 0 && !p.sneakKey) {
            BlockState under = w.get(Mth.floor(p.x), Mth.floor(p.y - 0.2), Mth.floor(p.z));
            if (under != null && under.name.equals("slime_block")) return false;
        }
        boolean now = stands(p);
        if (wasStanding && !now) {
            takeoff = i - 1;
            jumped = p.vy > 0;
            fromClimb = wasClimbing;
            return true;
        }
        if (takeoff < 0 || !now) return true;
        // a landing
        int from = takeoff;
        takeoff = -1;
        if (!jumped) return true; // a step off a ledge: no jump
        landed = true;
        boolean ok = judge(from, i, p);
        lastLanding = i;
        return ok;
    }

    private boolean judge(int from, int to, PlayerSim p) {
        if (!s.allowLadderJumps && (fromClimb || p.onClimbable())) return false;
        if (!s.allowWaterJumps && p.inWater) return false;
        if (!p.onGround || p.inWater || p.onClimbable()) return true;
        JumpKind.Shape j = JumpKind.measure(w, path, from, to);
        if (!s.allowLongJumps && j.gap() >= LONG_GAP) return false;
        // a long gap taken within a sprint's few ticks on the block after the last landing: no run-up
        if (!s.allowMomentum && j.gap() >= LONG_GAP && from - lastLanding <= JumpKind.NO_RUN_UP) return false;
        if (!s.allowDiagonals && j.gap() >= 1 && j.side() >= 1) return false;
        // up across a gap; hopping up onto the block in front (no gap) is how every step up is climbed, and stays
        if (!s.allowUpJumps && j.gap() >= 1 && j.height() > 0.05) return false;
        if (!s.allowTrapdoorHeadHitters && j.trapdoor()) return false;
        String on = j.landedOn();
        return s.allowThinLandings || !(Blocks.isFence(on) || Blocks.isWall(on) || Blocks.isPane(on));
    }
}
