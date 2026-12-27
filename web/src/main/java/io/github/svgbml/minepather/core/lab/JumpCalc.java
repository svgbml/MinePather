package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The parkour page's jump calculator: builds one jump from its measurements and asks the planner whether it can be
 * made, as #canjump does in the game. What the planner doesn't find is tried once more with every straight sprint jump.
 */
public final class JumpCalc {
    private JumpCalc() {
    }

    /** The height of the take-off blocks, and of a wall in the way. */
    static final int Y = 63, WALL = 4;
    /** Ticks a straight try may take, and ticks it must then stay put with no keys. */
    private static final int TRY = 200, STAY = 10;

    /**
     * One jump. The run-up runs along +z and ends at z = -1; the landing is at z = {@code gap}.
     *
     * @param gap     blocks between take-off and landing
     * @param side    blocks the landing is off to the side
     * @param level   blocks the landing block is higher than the take-off block
     * @param from    the run-up's blocks, a block state such as {@code packed_ice}
     * @param to      the landing block; a ladder hangs on a wall behind it
     * @param run     blocks of run-up, the take-off block included
     * @param ceiling free blocks between the run-up and a ceiling over it, 0 for none
     * @param wall    whether a wall fills the gap, open on one side (a neo)
     * @param mc      the Minecraft version whose movement counts
     */
    public record Spec(int gap, int side, int level, String from, String to, int run, int ceiling, boolean wall,
                       int speed, int jumpBoost, boolean slowFalling, boolean sprint, String mc) {
        public Spec {
            if (gap < 0 || gap > 20 || side < 0 || side > 20 || level < -30 || level > 10 || run < 1 || run > 40
                    || ceiling < 0 || ceiling > 10 || speed < 0 || speed > 10 || jumpBoost < 0 || jumpBoost > 10)
                throw new IllegalArgumentException("a measurement is out of range");
            if (gap == 0 && side < 2 && level == 0) throw new IllegalArgumentException("there is nothing to jump over");
            if (wall && (side > 0 || gap < 1)) throw new IllegalArgumentException("a wall needs a gap and a landing straight ahead");
        }
    }

    /** The jump built: its world, the player standing at the back of the run-up, and the feet block to reach. */
    record Setup(World world, PlayerSim start, Goal.Block goal) {
    }

    /**
     * @param result   the way found (or the closest the planner came)
     * @param straight whether only the straight tries found it
     * @param rise     how much higher the feet are after the jump, NaN on a ladder
     */
    public record Answer(Setup setup, JumpCheck.Result result, boolean straight, double rise) {
    }

    static Setup setup(Spec s) {
        World w = new World();
        w.fill(0, Y, -s.run, 0, Y, -1, s.from);
        int ly = Y + s.level;
        if (s.wall) w.fill(-WALL, Y + 1, 0, 0, Y + WALL, s.gap - 1, "stone");
        if (s.ceiling > 0) w.fill(0, Y + 1 + s.ceiling, -s.run, 0, Y + 1 + s.ceiling, -1, "stone");
        Goal.Block goal;
        if (s.to.startsWith("ladder")) {
            w.fill(s.side, ly, s.gap + 1, s.side, ly + 2, s.gap + 1, "stone");
            w.fill(s.side, ly, s.gap, s.side, ly + 2, s.gap, "ladder[facing=north]");
            goal = new Goal.Block(s.side, ly + 1, s.gap);
        } else {
            w.set(s.side, ly, s.gap, s.to);
            goal = new Goal.Block(s.side, (int) Math.floor(ly + JumpCourse.top(s.to) + 1e-6), s.gap);
        }
        JumpCourse.resolveConnections(w);
        PlayerSim p = new PlayerSim(w, 0.5, Y + JumpCourse.top(s.from), -s.run + 0.5, 0f);
        p.rules = MoveRules.of(s.mc);
        p.speedEffect = s.speed;
        p.jumpBoost = s.jumpBoost;
        p.slowFalling = s.slowFalling;
        if (!s.sprint) p.food = 6;
        return new Setup(w, p, goal);
    }

    /** Plans for at most {@code budgetMs}; fall damage doesn't count. */
    public static Answer answer(Spec s, long budgetMs) {
        MoveRules.current = MoveRules.of(s.mc);
        Setup u = setup(s);
        PlanSettings ps = new PlanSettings();
        ps.ignoreFallDamage = true;
        double rise = s.to.startsWith("ladder") ? Double.NaN : s.level + JumpCourse.top(s.to) - JumpCourse.top(s.from);
        JumpCheck.Result r = JumpCheck.check(u.world, u.start.copy(), u.goal, ps, budgetMs);
        if (r.made() || s.wall) return new Answer(u, r, false, rise);
        JumpCheck.Result t = straight(u, s);
        return t == null ? new Answer(u, r, false, rise) : new Answer(u, t, true, rise);
    }

    /** The first straight sprint jump that lands and stays: every jump tick on the run-up, every tick to let go after it. */
    static JumpCheck.Result straight(Setup u, Spec s) {
        PlayerSim at = u.start.copy();
        Lab.settle(at, 0);
        float yaw = (float) Math.toDegrees(Math.atan2(-(u.goal.x() + 0.5 - at.x), u.goal.z() + 0.5 - at.z));
        Inputs go = s.sprint ? Inputs.sprint(yaw) : new Inputs(true, false, false, false, false, false, false, false, yaw);
        PlayerSim run = at.copy();
        for (int jump = 0; jump < TRY && run.onGround; jump++, run.tick(go)) {
            PlayerSim air = run.copy();
            air.tick(go.withJump(true));
            for (int release = 1; release < 60 && !air.onGround; release++, air.tick(go)) {
                PlayerSim p = air.copy();
                for (int t = 0; t < TRY && !p.onGround && p.y > u.goal.y() - 3; t++) p.tick(Inputs.none(yaw));
                if (lands(u, p)) return replay(u, at, go, jump, release);
            }
            if (lands(u, air)) return replay(u, at, go, jump, 60);
        }
        return null;
    }

    private static boolean lands(Setup u, PlayerSim p) {
        if (!u.goal.reached(p)) return false;
        PlayerSim q = p.copy();
        for (int t = 0; t < STAY; t++) q.tick(Inputs.none(q.yaw));
        return u.goal.reached(q);
    }

    private static JumpCheck.Result replay(Setup u, PlayerSim at, Inputs go, int jump, int release) {
        PlayerSim p = at.copy();
        List<double[]> path = new ArrayList<>();
        List<Inputs> keys = new ArrayList<>();
        path.add(new double[]{p.x, p.y, p.z});
        for (int t = 0; t < jump + TRY; t++) {
            Inputs in = t == jump ? go.withJump(true) : t < jump + release ? go : Inputs.none(go.yaw());
            p.tick(in);
            keys.add(in);
            path.add(new double[]{p.x, p.y, p.z});
            if (t > jump && u.goal.reached(p)) break;
        }
        var hardest = JumpCheck.hardest(u.world, path);
        return new JumpCheck.Result(true, JumpCheck.hardness(hardest), JumpCheck.kind(u.world, path, hardest),
                JumpCheck.keys(keys), keys.size(), path);
    }
}
