package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.lab.Build;
import io.github.svgbml.minepather.core.lab.Lab;
import io.github.svgbml.minepather.core.lab.Lessons;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The parkour school (#school): a lesson's jump course station built (MinePather+, creative singleplayer) or shown
 * as a blueprint 5 blocks ahead of you, its path planned on the station's own blocks and shown, and the coach's
 * practice on it. Three makes in a row pass the lesson.
 */
final class School {
    private School() {
    }

    static final int AHEAD = 5, PASS = 3;

    /** The lesson on (1-based), 0 when none. */
    static int lesson;
    /** Makes in a row in this lesson. */
    static int streak;
    private static boolean passedNow;
    private static ClientLevel level;
    /** Where the lesson starts, as placed; the feet block to stand in before the practice starts. */
    private static Build placed;
    static Goal.Block startBlock;
    /** The path is shown: practice starts once the player stands on the start. */
    private static boolean waiting;
    /** Counts lessons started, so a plan finished for an older one is dropped. */
    private static volatile int run;

    static int count() {
        return Lessons.ALL.size();
    }

    /** The next lesson not passed in this world, or 0 when every one is. */
    static int next(Minecraft mc) {
        String w = Config.world(mc);
        int n = (w == null ? 0 : Stats.school.lesson(w)) + 1;
        return n > count() ? 0 : n;
    }

    /** Lesson n: built or shown ahead of you; then the path and practice. The line to say. */
    static String start(Minecraft mc, int n) {
        var p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        if (n < 1 || n > count()) return "lessons go from 1 to " + count();
        stop();
        Train.stop();
        Lessons.Lesson l = Lessons.ALL.get(n - 1);
        int q = Math.floorMod(Math.round(Compat.yaw(p) / 90f), 4);
        int[][] ahead = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}}; // south, west, north, east: yaw 0, 90, 180, 270
        int ox = Compat.blockX(p) + AHEAD * ahead[q][0], oy = Compat.blockY(p), oz = Compat.blockZ(p) + AHEAD * ahead[q][1];
        Build at = Lessons.build(l).turned(q).moved(ox, oy, oz);
        lesson = n;
        streak = 0;
        passedNow = false;
        level = mc.level;
        placed = at;
        double[] s = at.start();
        startBlock = new Goal.Block((int) Math.floor(s[0]), (int) Math.floor(s[1]), (int) Math.floor(s[2]));
        int mine = ++run;
        Runnable built = () -> plan(mc, mine);
        String head = "lesson " + n + " of " + count() + ": " + l.station() + ". " + l.text();
        Blueprint.show(at, new int[]{0, 0, 0}, built);
        return head + " Build it by hand (the yellow outlines), then stand on the green start";
    }

    /** The station's path on its own blocks, on the checks' thread; then shown, and practice once you stand on the start. */
    private static void plan(Minecraft mc, int mine) {
        Build at = placed;
        if (at == null || mine != run) return;
        World w = at.world();
        int[] b = at.box();
        int[] mb = {b[0] - 3, b[1] - 1, b[2] - 3, b[3] + 3, b[4] + 4, b[5] + 3};
        double[] s = at.start();
        PlayerSim sim = new PlayerSim(w, s[0], s[1], s[2], (float) s[3]);
        Goal.Block goal = new Goal.Block(at.goal()[0], at.goal()[1], at.goal()[2]);
        PlanSettings settings = MinePatherClient.DRIVER.settings.copy();
        int n = lesson;
        MinePatherClient.CHECKS.execute(() -> {
            List<Inputs> keys = new ArrayList<>();
            List<double[]> path;
            try {
                path = Lab.preview(w, mb, sim, List.of(goal), settings, () -> mine != run, keys, new ArrayList<>());
            } catch (RuntimeException e) {
                path = null;
            }
            List<double[]> found = path;
            mc.execute(() -> {
                if (mine != run || mc.level != level) return;
                if (found == null || found.size() < 2) {
                    Messages.chat("school: no path found on lesson " + n + "'s blocks; #school stop");
                    return;
                }
                MinePatherClient.DRIVER.show(found, keys, goal, "lesson " + n, w, mb, sim);
                waiting = true;
            });
        });
    }

    /** Every tick: a world change ends the lesson; on the start, the practice begins. */
    static void tick(Minecraft mc) {
        if (lesson == 0) return;
        if (mc.level != level || mc.player == null) {
            stop();
            return;
        }
        if (!waiting) return;
        if (Compat.blockX(mc.player) != startBlock.x() || Compat.blockY(mc.player) != startBlock.y()
                || Compat.blockZ(mc.player) != startBlock.z() || !Compat.onGround(mc.player)) return;
        waiting = false;
        boolean[] failed = {false};
        String said = Coach.practise(mc, failed);
        Messages.chat(failed[0] ? "school: " + said : "lesson " + lesson + ": make it " + PASS + " times in a row");
    }

    /** From the coach's grades: the streak, and the lesson passed at three. */
    static void graded(Coach.Graded g) {
        if (lesson == 0 || waiting) return;
        streak = g.grade().made() ? streak + 1 : 0;
        if (streak < PASS || passedNow) return;
        passedNow = true;
        Minecraft mc = Minecraft.getInstance();
        String w = Config.world(mc);
        if (w != null) Stats.school.passed(w, lesson);
        Messages.chat(lesson == count() ? "lesson passed (" + PASS + " in a row): that was the last one, every lesson is done"
                : "lesson passed (" + PASS + " in a row): next is " + Lessons.ALL.get(lesson).station() + " · #school");
    }

    /** Ends the lesson: its practice, path and blueprint. The built station stays. */
    static boolean stop() {
        if (lesson == 0) return false;
        lesson = 0;
        streak = 0;
        waiting = false;
        placed = null;
        startBlock = null;
        run++;
        Blueprint.clear();
        Coach.stopPractice();
        MinePatherClient.DRIVER.clearPath();
        return true;
    }

    /** #school list: every lesson, the passed ones ticked. */
    static String list(Minecraft mc) {
        String w = Config.world(mc);
        int passed = w == null ? 0 : Stats.school.lesson(w);
        StringBuilder b = new StringBuilder("lessons (" + passed + " of " + count() + " passed):");
        for (int i = 0; i < count(); i++) {
            Lessons.Lesson l = Lessons.ALL.get(i);
            b.append("\n").append(i < passed ? "✔ " : "  ").append(i + 1).append(". ").append(l.station()).append(" (").append(l.kind()).append(")");
        }
        return b.toString();
    }
}
