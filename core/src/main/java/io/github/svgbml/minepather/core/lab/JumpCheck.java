package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.JumpKind;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Can this jump be made from here? Plans from the player to the goal block in a small box round the two (the way
 * {@link Lab#preview} does: plan, play and plan on), within {@link #BUDGET_MS}, and names the jump it found, how hard it
 * is and the keys it takes. #canjump asks it, the jump finder and the course generator prove their jumps with it.
 */
public final class JumpCheck {
    private JumpCheck() {
    }

    /** How long a check plans at most, wall clock. */
    public static final long BUDGET_MS = 1000;
    /** Blocks the planning box reaches past the start's block and the goal, each way. */
    public static final int MARGIN = 4;

    /**
     * What a check found: whether the goal was {@code made}; the hardest jump on the way, 0 to 1 (0 with no jump, -1
     * with only climbs or steps off a ledge); its {@code kind} ({@link JumpKind}, {@code walk} with no jump); the
     * {@code keys} ({@link #keys}); the ticks from the start, and the feet at every tick ({@code ticks + 1} points).
     */
    public record Result(boolean made, double hardness, String kind, String keys, int ticks, List<double[]> path) {
    }

    public static Result check(World w, PlayerSim start, Goal.Block goal, PlanSettings s) {
        return check(w, start, goal, s, BUDGET_MS);
    }

    /** The same with a budget of its own (the course generator gives each jump 2 s). */
    public static Result check(World w, PlayerSim start, Goal.Block goal, PlanSettings s, long budgetMs) {
        int[] box = {Math.min(start.bx(), goal.x()) - MARGIN, Math.min(start.by(), goal.y()) - MARGIN,
                Math.min(start.bz(), goal.z()) - MARGIN, Math.max(start.bx(), goal.x()) + MARGIN,
                Math.max(start.by(), goal.y()) + MARGIN, Math.max(start.bz(), goal.z()) + MARGIN};
        int[] mb = w.bounds();
        if (mb != null) for (int k = 0; k < 3; k++) {
            box[k] = Math.max(box[k], mb[k]);
            box[k + 3] = Math.min(box[k + 3], mb[k + 3]);
        }
        PlanSettings ps = s.copy();
        ps.timeBudgetMs = budgetMs;
        long deadline = System.nanoTime() + budgetMs * 1_000_000;
        BooleanSupplier late = () -> System.nanoTime() > deadline;
        List<Inputs> inputs = new ArrayList<>();
        List<Integer> legEnds = new ArrayList<>();
        List<double[]> path = Lab.preview(w, box, start, List.of(goal), ps, late, inputs, legEnds);
        // the preview settles the player first: the path starts there, a point before each tick's keys
        Jumps.Jump hardest = hardest(w, path);
        return new Result(!legEnds.isEmpty(), hardness(hardest), kind(w, path, hardest), keys(inputs), inputs.size(), path);
    }

    /** The hardest jump on path (null for none): the map checker reads it too. */
    static Jumps.Jump hardest(World w, List<double[]> path) {
        Jumps.Jump hardest = null;
        for (Jumps.Jump j : Jumps.of(path, Jumps.ground(w)))
            if (hardest == null || j.hardness() > hardest.hardness()) hardest = j;
        return hardest;
    }

    /** Its hardness: 0 with no jump. */
    static double hardness(Jumps.Jump j) {
        return j == null ? 0 : j.hardness();
    }

    /** Its name ({@link JumpKind}): {@code walk} with no jump. */
    static String kind(World w, List<double[]> path, Jumps.Jump j) {
        return j == null ? "walk" : JumpKind.classify(w, path, j.takeoff(), j.landing());
    }

    /**
     * The keys as runs of the same keys, each with its length: {@code sprint 6t · jump · W+A 8t · let go 3t}. A
     * one-tick run that only adds jump to the keys around it is just {@code jump}.
     */
    public static String keys(List<Inputs> in) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < in.size(); ) {
            String name = name(in.get(i));
            int j = i + 1;
            while (j < in.size() && name(in.get(j)).equals(name)) j++;
            if (sb.length() > 0) sb.append(" · ");
            Inputs a = in.get(i);
            boolean onlyJump = j == i + 1 && a.jump() && i > 0 && name(in.get(i - 1)).equals(name(a.withJump(false)));
            sb.append(onlyJump ? "jump" : name + " " + (j - i) + "t");
            i = j;
        }
        return sb.toString();
    }

    /** {@code sprint} (sprinting forward), {@code W+A}, {@code sprint W+D jump}, {@code let go} for no keys. */
    private static String name(Inputs in) {
        String keys = (in.forward() ? "+W" : "") + (in.left() ? "+A" : "") + (in.back() ? "+S" : "")
                + (in.right() ? "+D" : "");
        keys = keys.isEmpty() ? "" : keys.substring(1);
        String n = in.sprint() ? keys.equals("W") ? "sprint" : ("sprint " + keys).trim() : keys;
        if (in.jump()) n = (n + " jump").trim();
        if (in.sneak()) n = (n + " sneak").trim();
        return n.isEmpty() ? "let go" : n;
    }
}
