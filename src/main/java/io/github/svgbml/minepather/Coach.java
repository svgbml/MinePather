package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.view.Eta;
import io.github.svgbml.minepather.core.view.JumpGrade;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.view.Practice;
import io.github.svgbml.minepather.core.view.Splits;
import io.github.svgbml.minepather.core.view.WalkCycle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import java.util.List;
import java.util.Locale;

/**
 * Coach mode, for running a drawn route (#path) yourself: which keys the plan presses where you are now, and a ghost
 * player that runs the route a little ahead of you, so you learn the jumps instead of only following the line; each
 * jump you make is graded against the planned one. It only shows things; it never presses a key or turns the camera.
 */
final class Coach {
    private Coach() {
    }

    static boolean on = true;
    /** How far ahead of you the ghost runs, in ticks. */
    static final int LEAD = 10;
    /** Further than this from the route (blocks), the coach says to go back to it. */
    static final double OFF = 2;
    /** A jump this many ticks ahead or less is announced, so there is time to get ready for it. */
    static final int WARN = 10;

    /**
     * The route followed (the shown path, or the stretch of it practised), the step of it you are on (from point at
     * to at + 1), how far along it, and how far off; and the shown path it is from.
     */
    private static List<double[]> path, full;
    private static int at;
    private static double along, off;

    /** How long a split or a grade shows over the coach's line, in ms. */
    static final long LINE_SHOWN = 3000;
    /**
     * The run of the route: whether it has begun (the player left its start), ticks since, the next leg whose goal
     * counts a split (0-based), and the plan's ticks per leg.
     */
    private static boolean running;
    private static int runTicks, nextLeg;
    private static Splits splits;
    /** The line over the coach's (the last split or grade), its colour, and when it stops showing. */
    private static String lineText = "";
    private static int lineColour;
    private static long lineUntil;

    /** A planned jump this many steps or less from your take-off is the one graded. */
    static final int GRADE_WITHIN = 10;
    /**
     * Your jump: whether you were on the ground the tick before, the coach's step at your last tick on the ground,
     * and the step you took off from while in the air (-1 when not in a jump).
     */
    private static boolean wasGround;
    private static int groundStep, takeoff = -1;
    /** The jumps on the route the coach follows, found once per route (on the first landing). */
    private static List<double[]> jumpsFor;
    private static List<Jumps.Jump> jumps = List.of();
    /**
     * Practice (#practice): the stretch of the shown path practised (null when not practising), its keys, its lowest
     * feet height, the tries and the jumps made, whether a try is under way (taken off, not landed on the spot),
     * whether you are down after a fall, and whether "no /tp here" was said this session.
     */
    private static Practice.Segment practice;
    private static List<Inputs> practiceKeys;
    private static double practiceLow;
    private static int tries, makes;
    private static boolean trying, fallen, toldNoTp;

    /** The open sky of the level the goals are read in (an area goal on the surface needs it). */
    private static Object skyOf;
    private static io.github.svgbml.minepather.core.world.World sky;

    /** Every tick: finds where on the shown route the player is, near where they were the tick before. */
    static void tick(Minecraft mc) {
        List<double[]> p = MinePatherClient.DRIVER.shownPath();
        if (!on || p == null || p.size() < 2 || mc.player == null) {
            path = full = null;
            practice = null; // #stop, #path clear or the coach switched off end practice
            return;
        }
        if (p != full) {
            practice = null; // so does a new path
            full = p;
            follow(p);
        }
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        if (!nearest(x, y, z, Math.max(0, at - 20), Math.min(path.size() - 1, at + 100)) || off > OFF)
            nearest(x, y, z, 0, path.size() - 1); // a route that loops back, or a player who went off it
        if (!mc.isPaused()) {
            flash(mc);
            if (practice == null) run(mc);
            jump(mc);
            if (practice != null) practise(mc);
        }
    }

    /** The coach follows {@code p} from its start: no run, no jump under way. */
    private static void follow(List<double[]> p) {
        path = p;
        at = 0;
        along = 0;
        running = false;
        lineText = "";
        takeoff = -1;
        wasGround = false;
        flashed = flashStep = -1;
        flashBlock = null;
    }

    /**
     * #practice: from the step you are on of the shown path, the stretch around the next jump to make (its run-up,
     * the jump and its landing) is all the coach and the ghost show from now on, and the coach is switched on. What
     * to say back, and whether it failed.
     */
    static String practise(Minecraft mc, boolean[] failed) {
        List<double[]> p = MinePatherClient.DRIVER.shownPath();
        List<Inputs> keys = MinePatherClient.DRIVER.shownKeys();
        failed[0] = true;
        if (p == null || keys == null || p.size() < 2 || mc.player == null || mc.level == null)
            return "practice: no path shown; draw one with #path first";
        full = p;
        follow(p);
        practice = null;
        nearest(mc.player.getX(), mc.player.getY(), mc.player.getZ(), 0, p.size() - 1);
        Practice.Segment s = Practice.around(p, PathRender.jumps(p), at);
        if (s == null) return "practice: no jump ahead on the path";
        failed[0] = false;
        boolean wasOn = on;
        on = true;
        practice = s;
        follow(p.subList(s.from(), s.landing() + 1));
        practiceKeys = keys.subList(Math.min(s.from(), keys.size()), Math.min(s.landing(), keys.size()));
        practiceLow = Double.MAX_VALUE;
        for (double[] q : path) practiceLow = Math.min(practiceLow, q[1]);
        tries = makes = 0;
        trying = fallen = false;
        double[] t = p.get(s.takeoff());
        return String.format(Locale.ROOT, "practice: the jump at %d %d %d, from %d steps of run-up%s; #practice stop ends it",
                (int) Math.floor(t[0]), (int) Math.floor(t[1]), (int) Math.floor(t[2]), s.takeoff() - s.from(),
                wasOn ? "" : " (coach switched on)");
    }

    /** #practice stop: the coach shows the whole path again. False when there was no practice. */
    static boolean stopPractice() {
        if (practice == null) return false;
        practice = null;
        if (full != null) follow(full);
        return true;
    }

    /**
     * A fall while practising: the feet more than a block below the stretch's lowest point, or off the line and
     * below the take-off. It counts a try (unless the take-off already did) and, in singleplayer with cheats, puts
     * you back at the run-up's start facing the jump with /tp; elsewhere it says once that it can't.
     */
    private static void practise(Minecraft mc) {
        var p = mc.player;
        double y = p.getY(), up = path.get(practice.takeoff() - practice.from())[1];
        boolean fell = y < practiceLow - 1 || off > OFF && y < up - 1e-3;
        if (!fell) {
            if (fallen && Compat.onGround(p)) fallen = false;
            return;
        }
        if (fallen) return;
        fallen = true;
        if (!trying) tries++;
        trying = false;
        takeoff = -1;
        flashed = -1; // the next try flashes its take-off again, however short the run-up
        if (mc.hasSingleplayerServer() && Compat.mayCheat(p)) {
            double[] s = path.get(0);
            float yaw = practiceKeys.isEmpty() ? Compat.yaw(p) : practiceKeys.get(0).yaw();
            Compat.runCommand(mc, String.format(Locale.ROOT, "tp @s %.5f %.5f %.5f %.2f %.2f", s[0], s[1], s[2], yaw, Compat.pitch(p)));
        } else if (!toldNoTp) {
            toldNoTp = true;
            Messages.say(Messages.Source.COMMAND, "practice: no /tp here (singleplayer with cheats only)", false);
        }
    }

    /** How long the take-off flash shows, in ticks. */
    static final int FLASH_TICKS = 2;
    /** Back this many steps before the jump last flashed (a setback, another try), it may flash again. */
    static final int REARM = 3;
    /**
     * The take-off flash: the last jump onset flashed (a step of the route followed; -1: none), the step of the tick
     * before, the block flashed and the game tick it stops showing at.
     */
    private static int flashed = -1, flashStep = -1;
    private static int[] flashBlock;
    private static long flashUntil;

    /**
     * Flashes the block to jump from: on the tick your step reaches a key the plan starts a jump with (jump held,
     * and not the tick before), the block under that point of the route lights up for {@link #FLASH_TICKS} ticks.
     * Each onset flashes once; only going back {@link #REARM} steps or more before it lets it flash again, so
     * finding the step again a step back (or at the jump) after a setback doesn't flash it twice. Steps skipped
     * between two ticks (up to 3) are looked at too.
     */
    private static void flash(Minecraft mc) {
        List<Inputs> keys = practice != null ? practiceKeys : MinePatherClient.DRIVER.shownKeys();
        int i = at + (along > 0.5 ? 1 : 0);
        if (flashed >= 0 && i <= flashed - REARM) flashed = -1;
        int lo = flashStep >= 0 && i > flashStep && i - flashStep <= 3 ? flashStep + 1 : i;
        flashStep = i;
        if (keys == null || off > OFF || mc.level == null) return;
        for (int k = Math.max(1, lo); k <= i && k < keys.size() && k < path.size(); k++)
            if (k != flashed && keys.get(k).jump() && !keys.get(k - 1).jump()) {
                flashed = k;
                flashBlock = under(mc.level, path.get(k));
                flashUntil = mc.level.getGameTime() + FLASH_TICKS;
                return;
            }
    }

    /**
     * The block under the feet at {@code feet}: the one below them, or, when that has nothing to stand on, the
     * nearest of the others the 0.6-wide body stands over that has; null when none has.
     */
    private static int[] under(net.minecraft.world.level.Level level, double[] feet) {
        int y = (int) Math.floor(feet[1] - 0.01);
        int[] best = null;
        double bestD = Double.MAX_VALUE;
        net.minecraft.core.BlockPos.MutableBlockPos pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (double dx : new double[]{0, -0.3, 0.3})
            for (double dz : new double[]{0, -0.3, 0.3}) {
                int x = (int) Math.floor(feet[0] + dx), z = (int) Math.floor(feet[2] + dz);
                pos.set(x, y, z);
                if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) continue;
                double d = Math.hypot(x + 0.5 - feet[0], z + 0.5 - feet[2]);
                if (d < bestD) {
                    bestD = d;
                    best = new int[]{x, y, z};
                }
            }
        return best;
    }

    /** The block the take-off flash lights up ({x, y, z}) while it shows; else null. */
    static int[] flash() {
        var level = Minecraft.getInstance().level;
        return showing() && flashBlock != null && level != null && level.getGameTime() < flashUntil ? flashBlock : null;
    }

    /** Shows {@code text} over the coach's line for {@link #LINE_SHOWN} ms. */
    private static void line(String text, int colour) {
        lineText = text;
        lineColour = colour;
        lineUntil = System.currentTimeMillis() + LINE_SHOWN;
    }

    /**
     * Grades the jumps you make yourself. A take-off is a tick off the ground going up, on the route; it is from the
     * coach's step at your last tick on the ground. On the first tick down again (on the ground, in water or on a
     * ladder or vine) the planned jump whose take-off is nearest yours, within {@link #GRADE_WITHIN} steps, is the
     * one graded, and the grade shows over the coach's line, green when made, red when not.
     */
    private static void jump(Minecraft mc) {
        var p = mc.player;
        boolean ground = Compat.onGround(p);
        if (takeoff >= 0 && (ground || p.isInWater() || p.onClimbable())) {
            Jumps.Jump planned = planned(mc);
            JumpGrade.Grade g = planned == null ? null : JumpGrade.grade(path, planned.takeoff(), takeoff, new double[]{p.getX(), p.getY(), p.getZ()});
            takeoff = -1;
            if (g != null) line(JumpGrade.text(g), g.made() ? PathRender.goodColour() : PathRender.badColour());
            if (g != null && !GRADED.isEmpty()) {
                Graded heard = new Graded(g, JumpCard.name(mc, path, planned), planned.hardness());
                for (java.util.function.Consumer<Graded> l : GRADED) l.accept(heard);
            }
            if (g != null && g.made() && practice != null) {
                makes++;
                trying = false;
            }
        } else if (!ground && wasGround && off <= OFF && p.getDeltaMovement().y > 0) {
            takeoff = groundStep;
            if (practice != null) {
                tries++;
                trying = true;
            }
        }
        if (ground) groundStep = at + (along > 0.5 ? 1 : 0);
        wasGround = ground;
    }

    /** A grade with its planned jump's kind ({@code JumpKind}) and hardness (below 0 for a climb). */
    record Graded(JumpGrade.Grade grade, String kind, double hardness) {
    }

    /** Told each grade that has a planned jump (the skill profile, run statistics, the school); game thread. */
    static final List<java.util.function.Consumer<Graded>> GRADED = new java.util.ArrayList<>();

    /** The planned jump nearest your take-off at step {@link #takeoff}, within {@link #GRADE_WITHIN} steps; or null. */
    private static Jumps.Jump planned(Minecraft mc) {
        if (jumpsFor != path) {
            if (mc.level == null) return null;
            jumps = Jumps.of(path, PathRender.ground(mc.level));
            jumpsFor = path;
        }
        Jumps.Jump best = null;
        for (Jumps.Jump j : jumps)
            if ((j.hardness() >= 0 || j.climb()) && Math.abs(j.takeoff() - takeoff) <= GRADE_WITHIN
                    && (best == null || Math.abs(j.takeoff() - takeoff) < Math.abs(best.takeoff() - takeoff)))
                best = j;
        return best;
    }

    /**
     * The run's clock and its splits. It starts on the first tick the player is past the route's start (on the line),
     * from the ticks the route took to get there; back at the start it waits for a new run. In the goal of the next
     * leg, the split against the plan goes to chat and over the coach's line.
     */
    private static void run(Minecraft mc) {
        if (off > OFF) {
            if (running) runTicks++;
            return;
        }
        if (at == 0 && along < 0.5) {
            running = false;
            return;
        }
        if (!running) {
            running = true;
            runTicks = at + (int) Math.round(along);
            nextLeg = 0;
            Driver d = MinePatherClient.DRIVER;
            List<Integer> ends = d.shownLegEnds();
            splits = new Splits(d.goalsToDraw().size());
            for (int k = 0; k < ends.size(); k++) splits.plan(k + 1, ends.get(k) - (k == 0 ? 0 : ends.get(k - 1)));
            return;
        }
        runTicks++;
        List<Goal> legs = MinePatherClient.DRIVER.goalsToDraw();
        if (nextLeg >= legs.size()) return;
        if (skyOf != mc.level) {
            skyOf = mc.level;
            sky = Snapshot.sky(mc.level);
        }
        var b = mc.player.blockPosition();
        if (!legs.get(nextLeg).contains(sky, b.getX(), b.getY(), b.getZ())) return;
        nextLeg++;
        String split = Splits.text(splits.reached(nextLeg, runTicks), legs.size());
        line(split, Screens.WHITE);
        Messages.say(Messages.Source.COMMAND, split, false);
    }

    /** The closest step from..to - 1 to (x, y, z) into at, along and off; false when there was none. */
    private static boolean nearest(double x, double y, double z, int from, int to) {
        double best = Double.MAX_VALUE;
        for (int i = from; i < to; i++) {
            double[] a = path.get(i), b = path.get(i + 1);
            double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], len = dx * dx + dy * dy + dz * dz;
            double t = len < 1e-9 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy + (z - a[2]) * dz) / len));
            double ex = a[0] + dx * t - x, ey = a[1] + dy * t - y, ez = a[2] + dz * t - z, d = ex * ex + ey * ey + ez * ez;
            if (d < best) {
                best = d;
                at = i;
                along = t;
            }
        }
        off = Math.sqrt(best);
        return best < Double.MAX_VALUE;
    }

    private static boolean showing() {
        return on && path != null && full == MinePatherClient.DRIVER.shownPath();
    }

    /**
     * The point of the shown path at the start of the step you are on (counted on the whole path while practising),
     * while the coach shows it; else -1.
     */
    static int step() {
        return showing() ? (practice != null ? practice.from() : 0) + at : -1;
    }

    /** The ghost's feet, {@link #LEAD} ticks ahead of you on the route; null when the coach is off. */
    static double[] ghost() {
        if (!showing()) return null;
        int g = Math.min(path.size() - 1, at + LEAD);
        double[] a = path.get(g), b = path.get(Math.min(path.size() - 1, g + 1));
        return new double[]{a[0] + (b[0] - a[0]) * along, a[1] + (b[1] - a[1]) * along, a[2] + (b[2] - a[2]) * along};
    }

    /**
     * The ghost as a player to draw: its feet ({@link #ghost}), the way it faces (the plan's yaw at its step), and its
     * arms' and legs' swing ({@link WalkCycle}: the angle before the cosine, and how full, 0 to 1).
     */
    record Ghost(double[] feet, float yaw, float limb, float swing) {
    }

    /** The route the walk cycle below was worked out for, and the cycle at each of its points. */
    private static List<double[]> cycleFor;
    private static double[] cycle;

    /** The ghost ({@link #ghost}) with its facing and swing; null when the coach is off. */
    static Ghost ghostPose() {
        double[] feet = ghost();
        if (feet == null) return null;
        int g = Math.min(path.size() - 1, at + LEAD);
        if (path != cycleFor) {
            cycle = WalkCycle.cycle(path);
            cycleFor = path;
        }
        List<Inputs> keys = practice != null ? practiceKeys : MinePatherClient.DRIVER.shownKeys();
        float yaw;
        if (keys != null && !keys.isEmpty()) {
            yaw = keys.get(Math.min(g, keys.size() - 1)).yaw();
        } else {
            // no keys: the way the path goes (the route has two points or more)
            int i = Math.min(g, path.size() - 2);
            double[] a = path.get(i), b = path.get(i + 1);
            yaw = (float) Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[2] - a[2]));
        }
        return new Ghost(feet, yaw, (float) WalkCycle.limb(cycle, g, along), (float) WalkCycle.swing(path, g + 1));
    }

    /** The keys to show, over the hotbar: those the plan presses here, which way to turn, and the next jump. */
    static void hud(Gfx g, Minecraft mc) {
        List<Inputs> keys = practice != null ? practiceKeys : MinePatherClient.DRIVER.shownKeys();
        if (!showing() || keys == null || mc.player == null || mc.options.hideGui) return;
        Font f = mc.font;
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight(), y = h - 84;
        if (!lineText.isEmpty() && System.currentTimeMillis() < lineUntil)
            centred(g, f, lineText, w / 2, h - 112, lineColour);
        int i = at + (along > 0.5 ? 1 : 0);
        String count = practice == null ? "" : "practice " + makes + "/" + tries;
        if (i >= keys.size()) {
            centred(g, f, practice == null ? "Route done" : count + " · back to the run-up for another go", w / 2, y, Screens.WHITE);
            return;
        }
        if (off > OFF) {
            centred(g, f, "Off the route: go back to the line", w / 2, y, Screens.RED);
            return;
        }
        Inputs in = keys.get(i);
        String[] names = {"W", "A", "S", "D", "Sprint", "Jump", "Sneak"};
        boolean[] down = {in.forward(), in.left(), in.back(), in.right(), in.sprint(), in.jump(), in.sneak()};
        int total = -4;
        for (String n : names) total += f.width(n) + 8;
        int x0 = w / 2 - total / 2, x = x0;
        for (int k = 0; k < names.length; k++) {
            int kw = f.width(names[k]) + 4;
            if (down[k]) g.fill(x, y - 2, x + kw, y + 10, 0xE0FFFF55);
            else g.panel(x, y - 2, x + kw, y + 10);
            g.text(f, names[k], x + 2, y, down[k] ? 0xFF000000 : Gfx.MUTED);
            x += kw + 4;
        }
        if (Hud.on("keys")) {
            // the keys held now, in a row under the coach's: a key it wants that isn't held gets a yellow frame
            var o = mc.options;
            boolean[] held = {o.keyUp.isDown(), o.keyLeft.isDown(), o.keyDown.isDown(), o.keyRight.isDown(),
                    o.keySprint.isDown(), o.keyJump.isDown(), o.keyShift.isDown()};
            int ky = h - 72;
            x = x0;
            for (int k = 0; k < names.length; k++) {
                int kw = f.width(names[k]) + 4;
                if (held[k]) g.fill(x, ky - 2, x + kw, ky + 10, 0xE0E8E8E8);
                else g.panel(x, ky - 2, x + kw, ky + 10);
                g.text(f, names[k], x + 2, ky, held[k] ? 0xFF000000 : Gfx.MUTED);
                if (down[k] && !held[k]) g.outline(x, ky - 2, x + kw, ky + 10, Screens.YELLOW);
                x += kw + 4;
            }
        }
        float turn = wrap(in.yaw() - Compat.yaw(mc.player));
        String way = Math.abs(turn) < 8 ? "Facing the right way"
                : String.format(Locale.ROOT, "Turn %s %d°", turn > 0 ? "right" : "left", Math.round(Math.abs(turn)));
        int next = -1;
        for (int k = i + 1; k < Math.min(keys.size(), i + WARN + 1) && next < 0; k++) if (keys.get(k).jump() && !keys.get(k - 1).jump()) next = k - i;
        if (next > 0 && !in.jump()) way += String.format(Locale.ROOT, " · jump in %.1f s", next / 20.0);
        String left = Eta.text(path.size() - 1 - i, practice != null || MinePatherClient.DRIVER.shownWhole());
        if (!left.isEmpty()) way += " · " + left;
        if (practice != null) way += " · " + count;
        centred(g, f, way, w / 2, y - 14, Math.abs(turn) < 8 ? Screens.WHITE : Screens.YELLOW);
    }

    private static void centred(Gfx g, Font f, String s, int x, int y, int colour) {
        int half = f.width(s) / 2;
        g.panel(x - half - 4, y - 3, x + half + 4, y + 11);
        g.centered(f, s, x, y, colour);
    }

    private static float wrap(float degrees) {
        float d = degrees % 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
