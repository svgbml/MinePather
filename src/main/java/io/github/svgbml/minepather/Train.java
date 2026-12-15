package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.lab.GroundTrial;
import io.github.svgbml.minepather.core.lab.JumpCheck;
import io.github.svgbml.minepather.core.lab.Lessons;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.view.WalkCycle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The ground trainer (#train): a lesson's jump course station drawn as see-through blocks ({@link GhostBlocks}) on the
 * flat ground 2 blocks ahead of you, the ground under its gap marked red. Your keys and turn, read every tick after
 * the game's, drive a player in the physics on the station's own blocks ({@link GroundTrial}); that player is drawn
 * as the ghost in your skin, so you see where you would really be, and its landing (or fall) is the verdict, graded
 * as the coach grades. You never leave the ground, so the server sees a player running on flat ground, and nothing
 * is pressed for you: it only reads keys and draws.
 */
final class Train {
    private Train() {
    }

    /** The station's run-up starts this many blocks ahead of you. */
    static final int AHEAD = 2;
    /** Further than this from the station's blocks, the training ends. */
    static final double LEAVE = 16;
    /** The ground under the station and its run-up must be this flat (blocks either way of the take-off's height). */
    static final double FLAT = 0.5;

    /** The lesson trained (1-based), 0 when none. */
    static int lesson;
    private static GroundTrial trial;
    private static ClientLevel level;
    /** The planned run's keys ("sprint 12t · jump · sprint 9t"), "" until it is planned. */
    private static String planKeys = "";
    /** Counts trainings started, so a plan finished for an older one is dropped. */
    private static volatile int run;
    private static int tries, makes;
    /** A try runs in the physics (the player stepped off the ground the trial shares with the real one). */
    private static boolean live;
    private static String line = "";
    private static boolean lineMade;
    /** The sim's feet the tick before and now, its yaw, and its walk cycle, for the ghost. */
    private static double[] before, feet;
    private static float yawBefore, yaw;
    private static double cycle, cycleBefore, swing;
    /** The sim has come apart from you: the ghost shows. */
    private static boolean parted;

    static boolean on() {
        return trial != null;
    }

    static int count() {
        return Lessons.ALL.size();
    }

    /** Lesson n's station: "train 4b". */
    static String name() {
        return lesson == 0 ? "" : Lessons.ALL.get(lesson - 1).station();
    }

    /** The lesson #train means by {@code what}: a number, a station's name (neo-2) or a kind (3+1); 0 for none. */
    static int lessonOf(String what) {
        String w = what.toLowerCase(Locale.ROOT);
        try {
            int n = Integer.parseInt(w);
            return n >= 1 && n <= count() ? n : 0;
        } catch (NumberFormatException notANumber) {
            // a name
        }
        for (int i = 0; i < count(); i++) if (Lessons.ALL.get(i).station().equals(w)) return i + 1;
        for (int i = 0; i < count(); i++) if (Lessons.ALL.get(i).kind().equals(w)) return i + 1;
        return 0;
    }

    /** What Tab offers: the kinds and the stations' names. */
    static List<String> names() {
        List<String> out = new ArrayList<>();
        for (Lessons.Lesson l : Lessons.ALL) {
            if (!out.contains(l.kind())) out.add(l.kind());
            if (!out.contains(l.station())) out.add(l.station());
        }
        return out;
    }

    /** Whether lesson n (1-based) is passed in this world: by the school, or its jump made in the trainer. */
    static boolean passed(Minecraft mc, int n) {
        String w = Config.world(mc);
        return w != null && (n <= Stats.school.lesson(w) || Stats.train.passed(w, Lessons.ALL.get(n - 1).station()));
    }

    /** The first lesson not passed here, or 0 when every one is. */
    static int next(Minecraft mc) {
        for (int n = 1; n <= count(); n++) if (!passed(mc, n)) return n;
        return 0;
    }

    /** Lesson n's station on the ground ahead of you. The line to say, and whether it failed. */
    static String start(Minecraft mc, int n, boolean[] failed) {
        failed[0] = true;
        var p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        if (n < 1 || n > count()) return "lessons go from 1 to " + count();
        if (!Compat.onGround(p) || Compat.flying(p)) return "stand on the ground first";
        Lessons.Lesson l = Lessons.ALL.get(n - 1);
        int q = Math.floorMod(Math.round(Compat.yaw(p) / 90f), 4);
        int[][] ahead = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}}; // south, west, north, east: yaw 0, 90, 180, 270
        int[] origin = {Compat.blockX(p) + AHEAD * ahead[q][0], Compat.blockY(p), Compat.blockZ(p) + AHEAD * ahead[q][1]};
        GroundTrial t = new GroundTrial(Lessons.build(l), origin, q);
        String bumpy = bumpy(mc.level, t, origin[1]);
        if (bumpy != null) return "stand on flat ground: " + bumpy + "; the trainer needs the ground under the station and its run-up flat, so your keys mean on it what they would on the jump";
        stop();
        School.stop();
        failed[0] = false;
        lesson = n;
        trial = t;
        level = mc.level;
        tries = makes = 0;
        live = parted = false;
        line = "";
        planKeys = "";
        feet = before = null;
        GhostBlocks.show(mc.level, t.placed().world().blocks(), t.gap());
        int mine = ++run;
        var settings = MinePatherClient.DRIVER.settings.copy();
        MinePatherClient.CHECKS.execute(() -> {
            GroundTrial.Plan plan;
            try {
                plan = GroundTrial.plan(t.placed(), settings, 3000, () -> mine != run);
            } catch (RuntimeException e) {
                plan = null;
            }
            GroundTrial.Plan found = plan;
            mc.execute(() -> {
                if (mine != run || trial != t) return;
                if (found == null) {
                    Messages.chat("train: no plan found on the station's blocks; tries are judged, without the ticks early or late");
                    return;
                }
                t.plan(found.path());
                planKeys = JumpCheck.keys(found.keys());
            });
        });
        return "train " + l.station() + " (lesson " + n + "): " + l.text()
                + " Run up from behind the station; the ghost shows where you would be. #train stop ends it";
    }

    /**
     * Why the ground isn't flat enough, or null when it is: each column of the station, a block either side and 2
     * behind needs its top within {@link #FLAT} of the take-off's height {@code y}, and room for a player over it
     * (nothing in the block over the take-off's height, nor in the one over that when the top is above it).
     */
    private static String bumpy(ClientLevel lvl, GroundTrial t, int y) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int[] c : t.footprint(AHEAD)) {
            if (!Compat.loaded(lvl, c[0] >> 4, c[1] >> 4)) return "the chunk at " + c[0] + " " + c[1] + " isn't loaded";
            double top;
            pos.set(c[0], y, c[1]);
            var at = lvl.getBlockState(pos).getCollisionShape(lvl, pos);
            if (!at.isEmpty()) top = y + at.max(Direction.Axis.Y);
            else {
                pos.set(c[0], y - 1, c[1]);
                var under = lvl.getBlockState(pos).getCollisionShape(lvl, pos);
                top = under.isEmpty() ? Double.NEGATIVE_INFINITY : y - 1 + under.max(Direction.Axis.Y);
            }
            if (Math.abs(top - y) > FLAT + 1e-6)
                return top == Double.NEGATIVE_INFINITY ? "a hole at " + c[0] + " " + (y - 1) + " " + c[1]
                        : String.format(Locale.ROOT, "the ground at %d %d is %+.1f", c[0], c[1], top - y);
            for (int up = 1; up <= (top > y + 1e-6 ? 2 : 1); up++) {
                pos.set(c[0], y + up, c[1]);
                if (!lvl.getBlockState(pos).getCollisionShape(lvl, pos).isEmpty())
                    return "a block over the ground at " + c[0] + " " + (y + up) + " " + c[1];
            }
        }
        return null;
    }

    /** Ends the training: the ghost blocks and the ghost go. False when none was on. */
    static boolean stop() {
        if (trial == null) return false;
        trial = null;
        lesson = 0;
        level = null;
        live = parted = false;
        feet = before = null;
        run++;
        GhostBlocks.clear();
        return true;
    }

    /**
     * Every tick, after the game's: off the ground the trial shares with the real one, the trial steps with the keys
     * held and the turn now; on it (clear of the station and standing), a new try starts from you as you are. A
     * verdict counts a try, and a make. Another world, or walking more than {@link #LEAVE} blocks away, ends it.
     */
    static void tick(Minecraft mc) {
        if (trial == null) return;
        var p = mc.player;
        if (mc.level != level || p == null) {
            stop();
            return;
        }
        if (mc.isPaused()) return;
        if (trial.distance(p.getX(), p.getY(), p.getZ()) > LEAVE) {
            stop();
            Messages.chat("train: ended, you walked away from the station; #train " + lessonText() + " puts it back");
            return;
        }
        before = feet;
        yawBefore = yaw;
        cycleBefore = cycle;
        if (Compat.flying(p)) {
            live = false; // a try needs feet on the ground
        } else if (trial.clear(p.getX(), p.getZ()) && Compat.onGround(p)) {
            trial.start(PlayerState.toSim(trial.world(), p));
            live = true;
        } else if (live) {
            var o = mc.options;
            Inputs in = new Inputs(o.keyUp.isDown(), o.keyDown.isDown(), o.keyLeft.isDown(), o.keyRight.isDown(),
                    o.keyJump.isDown(), o.keyShift.isDown(), o.keySprint.isDown() || p.isSprinting(), false, Compat.yaw(p));
            boolean had = trial.verdict() != null;
            trial.step(in);
            GroundTrial.Verdict v = trial.verdict();
            if (!had && v != null) judged(mc, v);
        }
        var sim = trial.sim();
        if (sim == null) return;
        double[] now = {sim.x, sim.y, sim.z};
        if (feet != null) {
            swing = Math.min(1, 4 * Math.hypot(now[0] - feet[0], now[2] - feet[2]));
            cycle += swing;
        }
        feet = now;
        yaw = sim.yaw;
        parted = trial.verdict() != null
                || Math.abs(now[0] - p.getX()) + Math.abs(now[1] - p.getY()) + Math.abs(now[2] - p.getZ()) > 0.05;
    }

    private static String lessonText() {
        return Lessons.ALL.get(lesson - 1).station();
    }

    /** A try ended: counted, said over the line, and a make kept (and the school moved on over it). */
    private static void judged(Minecraft mc, GroundTrial.Verdict v) {
        tries++;
        line = v.text();
        lineMade = v.made();
        if (!v.made()) return;
        makes++;
        String w = Config.world(mc);
        if (w == null) return;
        String station = lessonText();
        boolean first = !Stats.train.passed(w, station);
        Stats.train.made(w, station);
        List<String> stations = new ArrayList<>();
        for (Lessons.Lesson l : Lessons.ALL) stations.add(l.station());
        int was = Stats.school.lesson(w), now = Stats.train.school(w, was, stations);
        if (now > was) Stats.school.passed(w, now);
        if (first) {
            int next = next(mc);
            Messages.chat("train: " + station + " made, lesson " + lesson + " passed"
                    + (now > was ? " (the school's lessons up to " + now + " are passed)" : "")
                    + (next == 0 ? "; every lesson is passed here" : "; next is " + Lessons.ALL.get(next - 1).station() + " · #train next"));
        }
    }

    /** The trial's player as a ghost to draw, between the last two ticks; null when it is with you (or none). */
    static Coach.Ghost ghost(float partial) {
        if (trial == null || feet == null || !parted || !live && trial.verdict() == null) return null;
        double[] a = before == null ? feet : before;
        double[] at = {a[0] + (feet[0] - a[0]) * partial, a[1] + (feet[1] - a[1]) * partial, a[2] + (feet[2] - a[2]) * partial};
        float turn = ((yaw - yawBefore) % 360 + 540) % 360 - 180;
        double c = cycleBefore + (cycle - cycleBefore) * partial;
        return new Coach.Ghost(at, yawBefore + turn * partial, (float) (c * WalkCycle.PHASE), (float) swing);
    }

    /** The block the trial lands on (under its goal), or null. */
    static int[] landing() {
        if (trial == null) return null;
        var g = trial.goal();
        return new int[]{g.x(), g.y() - 1, g.z()};
    }

    /** The coach's line for the trainer: "train 4b · 3/7 · jumped 1 tick late · landed 0.3 short", and the plan's keys. */
    static void hud(Gfx g, Minecraft mc) {
        if (trial == null || mc.player == null || mc.options.hideGui) return;
        Font f = mc.font;
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        int y = Coach.step() >= 0 ? h - 126 : h - 84;
        String head = "train " + lessonText() + " · " + makes + "/" + tries + " · ";
        String text = !line.isEmpty() ? head + line
                : head + (live ? "run up and jump at the edge" : "stand behind the station, then run up");
        int colour = line.isEmpty() ? Screens.WHITE : lineMade ? PathRender.goodColour() : PathRender.badColour();
        centred(g, f, text, w / 2, y, colour);
        if (!planKeys.isEmpty()) centred(g, f, "plan: " + planKeys, w / 2, y + 14, Screens.GREY);
    }

    private static void centred(Gfx g, Font f, String s, int x, int y, int colour) {
        int half = f.width(s) / 2;
        g.panel(x - half - 4, y - 3, x + half + 4, y + 11);
        g.centered(f, s, x, y, colour);
    }

    /** #train list: every lesson, those passed here ticked, with the makes in the trainer. */
    static String list(Minecraft mc) {
        String w = Config.world(mc);
        StringBuilder b = new StringBuilder("ground trainer lessons (#train <number or kind>):");
        for (int i = 0; i < count(); i++) {
            Lessons.Lesson l = Lessons.ALL.get(i);
            int made = w == null ? 0 : Stats.train.makes(w, l.station());
            b.append("\n").append(passed(mc, i + 1) ? "✔ " : "  ").append(i + 1).append(". ").append(l.station())
                    .append(" (").append(l.kind()).append(")").append(made > 0 ? " · made " + made + "×" : "");
        }
        return b.toString();
    }
}
