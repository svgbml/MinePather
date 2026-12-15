package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanArea;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.view.Measure;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * #measure and #compare: previews drawn beside the shown path (Driver side paths), in colours of their own. #measure
 * runs from one block to another (not from where you stand); #compare runs the last #path's goals at two
 * difficulties.
 */
final class SideTools {
    static final float[] CYAN = {0.3f, 0.9f, 1f};
    /** Okabe-Ito blue and orange: they read apart in both colour schemes. */
    static final float[] BLUE = {0f, 0.45f, 0.7f}, ORANGE = {0.9f, 0.62f, 0f};
    /** A jump harder than this counts in #compare's line. */
    static final double HARD = 0.7;

    /** #measure's two ends (feet blocks); null when not picked. */
    static Goal.Block from, to;
    /** The label over the far end. */
    static String label = "";

    private SideTools() {
    }

    static void clearMeasure() {
        from = to = null;
        label = "";
        MinePatherClient.DRIVER.clearSides();
    }

    /** #measure: the first call picks one end, the second the other and starts the route between them. */
    static String measure(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        Goal.Block at = MinePatherClient.lookedAt(mc);
        if (at == null) return "look at a block to measure from";
        if (from == null || to != null) {
            clearMeasure();
            from = at;
            return "measuring from " + at + ": look at the other end and #measure again";
        }
        to = at;
        Goal.Block a = from, b = at;
        int[] ai = {a.x(), a.y(), a.z()}, bi = {b.x(), b.y(), b.z()};
        label = String.format(Locale.ROOT, "%.1f blocks", Math.sqrt(sq(b.x() - a.x()) + sq(b.y() - a.y()) + sq(b.z() - a.z())));
        int[] box = PlanArea.preview(a.x(), a.y(), a.z(), List.of(b));
        if (box == null || !Compat.loaded(mc.level, b.x() >> 4, b.z() >> 4) || !Compat.loaded(mc.level, a.x() >> 4, a.z() >> 4))
            return Measure.text(ai, bi, -1) + " (too far apart, or not loaded, to look for one)";
        Driver d = MinePatherClient.DRIVER;
        Driver.SideWorld sw = d.sideWorld(mc.level, box);
        PlayerSim start = PlayerState.toSim(sw.snap(), p);
        start.x = a.x() + 0.5;
        start.y = a.y();
        start.z = a.z() + 0.5;
        start.vx = start.vy = start.vz = 0;
        start.fallDistance = 0;
        PlanSettings s = d.sideSettings(sw.snap(), p);
        World sky = Snapshot.sky(mc.level);
        d.sidePreviews(start, sw.snap().world, sw.box(), List.of(List.of(b)), List.of(s), List.of(CYAN), sides -> {
            List<double[]> path = sides.get(0).path();
            double[] end = path.get(path.size() - 1);
            boolean made = b.contains(sky, (int) Math.floor(end[0]), (int) Math.floor(end[1]), (int) Math.floor(end[2]));
            d.showSides(List.of(new Driver.Side(path, CYAN, "")));
            Messages.chat(Measure.text(ai, bi, made ? path.size() - 1 : -1));
        });
        return "measuring from " + a + " to " + b + "…";
    }

    private static double sq(double v) {
        return v * v;
    }

    /**
     * #compare d1 d2: the last #path's goal and checkpoints (or, with none, the block looked at) from where you stand,
     * found at two difficulties, drawn in blue and orange.
     */
    static String compare(Minecraft mc, int d1, int d2) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        Driver d = MinePatherClient.DRIVER;
        List<Goal> legs = d.reportStart() == null ? List.of() : d.reportStart().goals();
        if (legs.isEmpty()) {
            Goal.Block at = MinePatherClient.lookedAt(mc);
            if (at == null) return "nothing to compare: #path somewhere first, or look at a block";
            legs = List.of(at);
        }
        World sky = Snapshot.sky(mc.level);
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p);
        List<Goal.Block> aims = new ArrayList<>();
        Goal.Block prev = new Goal.Block(px, py, pz);
        for (Goal l : legs) aims.add(prev = l.nearest(sky, prev.x(), prev.y(), prev.z()));
        int[] box = PlanArea.preview(px, py, pz, aims);
        if (box == null) return "too far to compare: #path looks at most " + PlanArea.PREVIEW_REACH + " blocks from you";
        for (Goal.Block a : aims)
            if (!Compat.loaded(mc.level, a.x() >> 4, a.z() >> 4)) return "can't compare: the chunk of " + a + " isn't loaded";
        Driver.SideWorld sw = d.sideWorld(mc.level, box);
        if (legs.stream().anyMatch(l -> l instanceof Goal.Surface)) sw.snap().withSurface(mc.level);
        PlayerSim start = PlayerState.toSim(sw.snap(), p);
        PlanSettings s1 = d.sideSettings(sw.snap(), p), s2 = d.sideSettings(sw.snap(), p);
        s1.difficulty = d1;
        s2.difficulty = d2;
        Goal goal = legs.get(legs.size() - 1);
        List<Goal> l = List.copyOf(legs);
        d.sidePreviews(start, sw.snap().world, sw.box(), List.of(l, l), List.of(s1, s2), List.of(BLUE, ORANGE), sides -> {
            List<double[]> a = sides.get(0).path(), b = sides.get(1).path();
            boolean madeA = made(goal, sky, a), madeB = made(goal, sky, b);
            d.showSides(List.of(new Driver.Side(a, BLUE, "difficulty " + d1), new Driver.Side(b, ORANGE, "difficulty " + d2)));
            Messages.chat(line(d1, a, madeA, d2, b, madeB, hard(mc, b)));
        });
        return "comparing difficulty " + d1 + " and " + d2 + " to " + goal + "…";
    }

    private static boolean made(Goal g, World sky, List<double[]> path) {
        double[] end = path.get(path.size() - 1);
        return g.contains(sky, (int) Math.floor(end[0]), (int) Math.floor(end[1]), (int) Math.floor(end[2]));
    }

    private static int hard(Minecraft mc, List<double[]> path) {
        if (mc.level == null) return 0;
        int n = 0;
        for (Jumps.Jump j : Jumps.of(path, PathRender.ground(mc.level))) if (j.hardness() > HARD) n++;
        return n;
    }

    /** {@code difficulty 4: 23.4 s · difficulty 10: 19.1 s (4.3 s faster, 3 jumps harder than 0.7)}. */
    static String line(int d1, List<double[]> a, boolean madeA, int d2, List<double[]> b, boolean madeB, int hardB) {
        String ta = time(a), tb = time(b);
        String first = "difficulty " + d1 + ": " + (madeA ? ta : "no whole route");
        String second = "difficulty " + d2 + ": " + (madeB ? tb : "no whole route");
        if (!madeA || !madeB) return first + " · " + second;
        double diff = (a.size() - b.size()) / 20.0;
        String by = Math.abs(diff) < 0.05 ? "the same time"
                : String.format(Locale.ROOT, "%.1f s %s", Math.abs(diff), diff > 0 ? "faster" : "slower");
        return first + " · " + second + " (" + by + ", " + hardB + (hardB == 1 ? " jump" : " jumps") + " harder than " + HARD + ")";
    }

    private static String time(List<double[]> path) {
        return String.format(Locale.ROOT, "%.1f s", (path.size() - 1) / 20.0);
    }
}
