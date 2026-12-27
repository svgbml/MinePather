package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * The parkour page's course maker: a course of {@link Generator} (as #generate makes) with the way through each jump,
 * and the function that builds it round the player who runs it.
 */
public final class PracticeCourse {
    private PracticeCourse() {
    }

    /** The check's budget for each jump: more than the game's, as the browser plans slower than Java does. */
    private static final long CHECK_MS = 5000;

    /** The course, and for each jump the way the check found. */
    public record Made(Generator.Course course, List<JumpCheck.Result> ways) {
    }

    /** {@code placed} is told how many jumps are done after each one. */
    public static Made make(long seed, int jumps, int difficulty, String mc, IntConsumer placed) {
        MoveRules.current = MoveRules.of(mc);
        List<JumpCheck.Result> ways = new ArrayList<>();
        Generator.Course c = Generator.generate(seed, jumps, difficulty, (World w, double[] start, int[] goal) -> {
            JumpCheck.Result r = JumpCheck.check(w,
                    new PlayerSim(w, start[0], start[1], start[2], start.length > 3 ? (float) start[3] : 0f),
                    new Goal.Block(goal[0], goal[1], goal[2]), new PlanSettings(), CHECK_MS);
            if (r.made()) { // the generator keeps every jump that checks
                ways.add(r);
                placed.accept(ways.size());
            }
            return r.made();
        });
        return new Made(c, ways);
    }

    /**
     * The function's lines: with {@code clear} its space emptied first, then the blocks, then the player on the start.
     * The coordinates count from the player who runs it, so the course starts where they stand and runs south.
     */
    public static List<String> function(Generator.Course c, boolean clear) {
        List<String> out = new ArrayList<>();
        Build b = c.build();
        if (clear) for (String line : b.clearing(3)) out.add(relative(line, 6));
        for (String line : b.commands()) out.add(relative(line, 3));
        double[] s = b.start();
        out.add(String.format(Locale.ROOT, "execute align xz run tp @s ~%s ~%s ~%s 0 0", s[0], s[1], s[2]));
        return out;
    }

    /** The line with its first {@code n} coordinates, the words after the command's name, made relative. */
    static String relative(String line, int n) {
        String[] w = line.split(" ", n + 2);
        for (int i = 1; i <= n; i++) w[i] = w[i].equals("0") ? "~" : "~" + w[i];
        return String.join(" ", w);
    }
}
