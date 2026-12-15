package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Brute-force "is this single jump physically possible at all" checker. Enumerates back-up, run, jump and air-steering
 * parameters (cheapest first) and simulates each with {@link PlayerSim}. Test helper, not used by the planner.
 */
final class JumpOracle {
    private static final int[] BACKS = {0, 1, 2, 3, 5, 8};
    private static final int[] SWITCH = {0, 2, 4, 6};
    private static final int MAX_RUN = 40, FREE_RUN = 25, MAX_AIR = 60;

    /** True if the last {@link #find} ran through every combination (so a null result means "impossible"). */
    static boolean lastExhausted;

    private final Goal.Block goal;
    private final long deadline;
    private final double gcx, gcz;
    private final double floorY;
    private final ArrayList<Inputs> path = new ArrayList<>();
    private List<Inputs> result;
    private boolean timedOut;
    /** Whether the run may start after backing up (S) 1 to 8 ticks; without, only the run from where the player stands. */
    private final boolean backUps;

    private JumpOracle(PlayerSim start, Goal.Block goal, long timeLimitMs, boolean backUps) {
        this.goal = goal;
        this.backUps = backUps;
        this.deadline = System.nanoTime() + timeLimitMs * 1_000_000L;
        this.gcx = goal.x() + 0.5;
        this.gcz = goal.z() + 0.5;
        this.floorY = Math.min(goal.y(), start.y) - 3;
    }

    /** Input sequence that takes the player from start to goal (goal.reached on a tick, standing), or null if none found. */
    static List<Inputs> find(World w, PlayerSim start, Goal.Block goal, long timeLimitMs) {
        return find(w, start, goal, timeLimitMs, true);
    }

    /**
     * As above; with {@code backUps} false the run starts where the player stands, without first backing up (S): a
     * backward-momentum setup, then, is a technique of its own and not part of the search.
     */
    static List<Inputs> find(World w, PlayerSim start, Goal.Block goal, long timeLimitMs, boolean backUps) {
        JumpOracle o = new JumpOracle(start, goal, timeLimitMs, backUps);
        if (goal.reached(start)) {
            lastExhausted = true;
            return new ArrayList<>();
        }
        double dx = o.gcx - start.x, dz = o.gcz - start.z;
        float base = (float) Math.toDegrees(Math.atan2(-dx, dz));
        outer:
        for (int off = 0; off <= 180; off += 2) {
            for (int sign = 1; sign >= -1; sign -= 2) {
                if (off == 0 && sign == -1) continue;
                if (off == 180 && sign == -1) continue;
                float yaw = base + sign * off;
                for (int s = 0; s < 3; s++) {
                    o.runYaw(start, yaw, s);
                    if (o.result != null || o.timedOut) break outer;
                }
            }
        }
        lastExhausted = o.result == null && !o.timedOut;
        return o.result;
    }

    /**
     * Plays {@code keys} (the keys of tick 0, 1, ...) from start, which stands in w: the ticks until the player first
     * stands in the goal (Goal.reached), or -1 when that doesn't happen within maxTicks. For a technique worked out
     * tick by tick (a stair boost), which {@link #find}'s back-up, run, jump and steering can't play.
     */
    static int script(World w, PlayerSim start, Goal goal, java.util.function.IntFunction<Inputs> keys, int maxTicks) {
        if (start.world != w) throw new IllegalArgumentException("the start stands in another world");
        PlayerSim p = start.copy();
        for (int t = 0; t < maxTicks; t++) {
            p.tick(keys.apply(t));
            if (goal.reached(p)) return t + 1;
        }
        return -1;
    }

    private static Inputs run(float yaw, int s, boolean jump) {
        return new Inputs(true, false, s == 1, s == 2, jump, false, true, false, yaw);
    }

    private static Inputs back(float yaw) {
        return new Inputs(false, true, false, false, false, false, false, false, yaw);
    }

    private boolean hit() {
        result = new ArrayList<>(path);
        return true;
    }

    private void runYaw(PlayerSim start, float yaw, int s) {
        path.clear();
        PlayerSim cur = start.copy();
        int bi = 0;
        for (int i = 0; ; i++) {
            if (bi < BACKS.length && BACKS[bi] == i) {
                bi++;
                if (runPhase(cur, yaw, s) || timedOut) return;
                while (path.size() > i) path.remove(path.size() - 1);
                if (bi == BACKS.length || !backUps) return;
            }
            Inputs in = back(yaw);
            cur.tick(in);
            path.add(in);
            if (goal.reached(cur)) {
                hit();
                return;
            }
            if (cur.y < floorY) return;
        }
    }

    private boolean runPhase(PlayerSim q, float yaw, int s) {
        int base = path.size();
        PlayerSim cur = q.copy();
        for (int r = 0; r <= MAX_RUN; r++) {
            PlayerSim next = cur.copy();
            Inputs ri = run(yaw, s, false);
            next.tick(ri);
            boolean edge = !next.onGround;
            if (r <= FREE_RUN || edge) {
                if (System.nanoTime() > deadline) {
                    timedOut = true;
                    return false;
                }
                for (int jk = 0; jk < 2; jk++) {
                    PlayerSim j = cur.copy();
                    Inputs ji = run(yaw, s, true);
                    j.tick(ji);
                    path.add(ji);
                    if (goal.reached(j)) return hit();
                    if (air(j, yaw, s, jk == 1)) return true;
                    path.remove(path.size() - 1);
                }
            }
            path.add(ri);
            if (goal.reached(next)) return hit();
            if (edge || next.y < floorY) break;
            cur = next;
        }
        while (path.size() > base) path.remove(path.size() - 1);
        return false;
    }

    /** From the state after the jump tick: keep steering, or switch at air tick k to homing / another strafe. */
    private boolean air(PlayerSim j, float yaw, int s, boolean jumpKeep) {
        int base = path.size();
        PlayerSim cur = j.copy();
        boolean found = false;
        for (int t = 0; t < MAX_AIR && !found; t++) {
            for (int k : SWITCH) {
                if (k != t) continue;
                for (int mode = 0; mode < 2 && !found; mode++) {
                    for (int s2 = 0; s2 < 3 && !found; s2++) {
                        if (mode == 0 && s2 == s) continue; // identical to carrying on
                        found = tail(cur, t, yaw, mode == 1, s2, jumpKeep);
                    }
                }
            }
            if (found) break;
            Inputs in = run(yaw, s, jumpKeep);
            cur.tick(in);
            path.add(in);
            if (goal.reached(cur)) {
                found = hit();
                break;
            }
            if (cur.onGround || cur.inWater || cur.onClimbable() || cur.y < floorY) break;
        }
        if (!found) while (path.size() > base) path.remove(path.size() - 1);
        return found;
    }

    private boolean tail(PlayerSim from, int t0, float yaw, boolean homing, int s2, boolean jumpKeep) {
        int base = path.size();
        PlayerSim cur = from.copy();
        for (int t = t0; t < MAX_AIR; t++) {
            float y = yaw;
            if (homing) y = (float) Math.toDegrees(Math.atan2(-(gcx - cur.x), gcz - cur.z));
            Inputs in = run(y, s2, jumpKeep);
            cur.tick(in);
            path.add(in);
            if (goal.reached(cur)) return hit();
            if (cur.onGround || cur.inWater || cur.onClimbable() || cur.y < floorY) break;
        }
        while (path.size() > base) path.remove(path.size() - 1);
        return false;
    }

    // --- self-check ---
    private static World gap(int runUp, int landZ, boolean wall) {
        World w = new World();
        w.fill(0, 63, -runUp, 0, 63, -1, "stone");
        w.set(0, 63, landZ, "stone");
        if (wall) w.fill(0, 64, -2, 0, 65, -2, "stone");
        return w;
    }

    private static void check(String name, World w, double sz, int landZ, boolean expect) {
        PlayerSim start = new PlayerSim(w, 0.5, 64, sz, 0f);
        long t0 = System.nanoTime();
        List<Inputs> r = find(w, start, new Goal.Block(0, 64, landZ), 60_000);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println(name + ": " + (r != null ? "FOUND in " + r.size() + " ticks" : "not found"
                + (lastExhausted ? " (exhaustive)" : " (time limit)")) + ", " + ms + " ms"
                + (expect == (r != null) ? "" : "   <-- UNEXPECTED"));
        if (r != null) {
            PlayerSim p = start.copy();
            StringBuilder sb = new StringBuilder();
            for (Inputs in : r) {
                p.tick(in);
                sb.append(String.format("  %s%s%s%s%s yaw=%.0f -> (%.2f,%.2f,%.2f)%s%n", in.forward() ? "F" : "", in.back() ? "B" : "",
                        in.left() ? "L" : "", in.right() ? "R" : "", in.jump() ? "J" : "", in.yaw(), p.x, p.y, p.z, p.onGround ? " g" : ""));
            }
            System.out.print(sb);
        }
    }

    public static void main(String[] args) {
        check("(a) 3-block gap, 5 run-up", gap(5, 3, false), -4.5, 3, true);
        check("(b) 5-block gap, 5 run-up", gap(5, 5, false), -4.5, 5, false);
        check("(c) 4-block gap, 1 run-up + wall", gap(1, 4, true), -0.5, 4, false);
    }
}
