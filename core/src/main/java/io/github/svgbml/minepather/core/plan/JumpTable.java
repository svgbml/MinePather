package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The longest straight sprint jump you can make, flat, one up, one down, onto a slab and two down, with your effects
 * and off your floor block, worked out in the physics. #jumptable shows it. Straight sprint jumps only: a 45° strafe
 * or a neo can beat it.
 */
public final class JumpTable {
    private JumpTable() {
    }

    /** A row of the table: its name, the landing's top above the take-off, and the longest gap made (0 for none). */
    public record Row(String name, double dy, int longest) {
    }

    /** Blocks of run-up, and the longest gap tried. */
    static final int RUN_UP = 20, MAX_GAP = 8;
    /** Blocks of landing past the gap, so an overshoot still lands. */
    static final int LANDING = 3;
    /** Ticks a try may take from the jump to the landing, and ticks it must then stay put with no keys. */
    static final int AIR = 60, STAY = 20;

    private static final String[] NAMES = {"flat", "+1", "-1", "+0.5", "-2"};
    private static final double[] DY = {0, 1, -1, 0.5, -2};

    /**
     * The table for a player with {@code like}'s effects (and their ticks left) sprinting along {@code floor} (a block
     * state spec: {@code stone}, {@code packed_ice}, {@code soul_sand}).
     */
    public static List<Row> table(PlayerSim like, String floor) {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) {
            int longest = 0;
            for (int gap = 1; gap <= MAX_GAP; gap++) if (makes(like, floor, DY[i], gap)) longest = gap;
            rows.add(new Row(NAMES[i], DY[i], longest));
        }
        return rows;
    }

    /** {@code flat 4 · +1 3 · −1 4 · +0.5 3 · −2 5}. */
    public static String text(List<Row> rows) {
        StringBuilder sb = new StringBuilder();
        for (Row r : rows) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(r.name().startsWith("-") ? "−" + r.name().substring(1) : r.name()).append(' ').append(r.longest());
        }
        return sb.toString();
    }

    /** The run-up along +z at y 63 ending at z = -1, and the landing {@code gap} blocks past it, its top at 64 + dy. */
    private static World world(String floor, double dy, int gap) {
        World w = new World();
        w.fill(0, 63, -RUN_UP, 0, 63, -1, floor);
        int y = 63 + (int) Math.ceil(dy);
        w.fill(0, y, gap, 0, y, gap + LANDING - 1, dy == Math.floor(dy) ? "stone" : "stone_slab[type=bottom]");
        return w;
    }

    /** A fresh player at the back of the run-up with {@code like}'s effects and what changes how they move. */
    private static PlayerSim player(World w, PlayerSim like) {
        PlayerSim p = new PlayerSim(w, 0.5, 65, -RUN_UP + 0.5, 0f);
        p.rules = like.rules;
        p.speedEffect = like.speedEffect;
        p.speedTicks = like.speedTicks;
        p.slowness = like.slowness;
        p.slownessTicks = like.slownessTicks;
        p.jumpBoost = like.jumpBoost;
        p.jumpTicks = like.jumpTicks;
        p.blind = like.blind;
        p.blindTicks = like.blindTicks;
        p.slowFalling = like.slowFalling;
        p.slowFallingTicks = like.slowFallingTicks;
        p.levitation = like.levitation;
        p.levitationTicks = like.levitationTicks;
        p.food = like.food;
        p.depthStrider = like.depthStrider;
        p.soulSpeed = like.soulSpeed;
        p.swiftSneak = like.swiftSneak;
        p.dolphinsGrace = like.dolphinsGrace;
        p.dolphinsGraceTicks = like.dolphinsGraceTicks;
        p.leatherBoots = like.leatherBoots;
        return p;
    }

    /** Whether a straight sprint jump on one of the last three ticks on the ground before the edge lands. */
    static boolean makes(PlayerSim like, String floor, double dy, int gap) {
        World w = world(floor, dy, gap);
        PlayerSim p = player(w, like);
        for (int t = 0; t < 40 && !p.onGround; t++) p.tick(Inputs.none(0));
        if (!p.onGround) return false; // a floor with nothing to stand on
        // sprint off the edge without jumping: the last tick that starts on the ground is the latest jump
        PlayerSim run = p.copy();
        int last = -1;
        for (int t = 0; t < 400 && run.z < 0.5; t++) {
            if (run.onGround) last = t;
            run.tick(Inputs.sprint(0));
        }
        if (last < 0) return false;
        for (int jumpAt = last; jumpAt >= Math.max(0, last - 2); jumpAt--)
            if (tryJump(p.copy(), jumpAt, 64 + dy, gap)) return true;
        return false;
    }

    private static boolean tryJump(PlayerSim p, int jumpAt, double top, int gap) {
        for (int t = 0; t < jumpAt; t++) p.tick(Inputs.sprint(0));
        p.tick(Inputs.sprint(0).withJump(true));
        boolean landed = false;
        for (int t = 0; t < AIR && !landed; t++) {
            p.tick(Inputs.sprint(0));
            landed = p.onGround;
            if (p.y < top - 4) return false;
        }
        if (!landed) return false;
        for (int t = 0; t < STAY; t++) p.tick(Inputs.none(0));
        return p.onGround && Math.abs(p.y - top) < 1e-6 && p.z > gap - 0.3 && p.z < gap + LANDING + 0.3;
    }
}
