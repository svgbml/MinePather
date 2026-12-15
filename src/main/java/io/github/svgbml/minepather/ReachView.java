package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.GoalPick;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Reach;
import io.github.svgbml.minepather.core.view.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * The reach map (#reach): every spot you can run to within some seconds, coloured near to far, from core Reach (the
 * guide's forward search). A picture of one moment: it stays until #reach off, a new #reach or another world. Also
 * the spot #path forward picks (core GoalPick), on the same thread.
 */
final class ReachView {
    /** Most cells kept to draw. */
    static final int MAX_CELLS = 24_000;
    /** Cells further than this from the camera aren't drawn. */
    static final double DRAW_REACH = 96;
    /** Per cell x, y (the feet height), z, r, g, b, a; built once per result. Game thread. */
    private static float[] cells;
    private static int count;
    /** The level the shown map belongs to. */
    private static java.lang.ref.WeakReference<Object> level = new java.lang.ref.WeakReference<>(null);
    /** True while a reach is being worked out. Game thread. */
    private static boolean working;

    private ReachView() {
    }

    /**
     * Snapshots the box round the player on the game thread, then works out the reach on the tools thread; the chat
     * says how it went. Returns an error to show, or null when it started.
     */
    static String start(Minecraft mc, int seconds) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        if (working) return "still working out the last one";
        var lvl = mc.level;
        int[] box = Reach.box(Compat.blockX(p), Compat.blockY(p), Compat.blockZ(p), Compat.minY(lvl), Compat.maxY(lvl));
        Snapshot snap = MinePatherClient.DRIVER.toolSnapshot(lvl, box);
        PlayerSim start = PlayerState.toSim(snap, p);
        PlanSettings s = MinePatherClient.DRIVER.settings.copy();
        int health = (int) Math.ceil(p.getHealth());
        int maxTicks = seconds * 20;
        Palette.Scheme scheme = PathRender.looks.scheme();
        working = true;
        MinePatherClient.TOOLS.execute(() -> {
            String msg;
            float[] built = null;
            int n = 0;
            try {
                Reach r = Reach.of(snap.world, box, start, s, health, maxTicks);
                List<float[]> list = list(r, start, maxTicks, scheme);
                n = list.size();
                built = new float[n * 7];
                for (int i = 0; i < n; i++) System.arraycopy(list.get(i), 0, built, i * 7, 7);
                msg = String.format(java.util.Locale.ROOT, "reach: %,d spots within %d s of running (%,d within %d blocks), %,d ms",
                        r.reached(), seconds, r.cells(), Reach.RADIUS, r.millis());
            } catch (RuntimeException e) {
                msg = "reach failed: " + e;
            }
            float[] cs = built;
            int k = n;
            String line = msg;
            mc.execute(() -> {
                working = false;
                if (mc.level != lvl) return; // another world by now
                if (cs != null) {
                    cells = cs;
                    count = k;
                    level = new java.lang.ref.WeakReference<>(lvl);
                }
                Messages.chat(line);
            });
        });
        return null;
    }

    /**
     * #path forward (and the goto to the same spot): snapshots the box round the player (the strip ahead and its sides) on the game
     * thread, then finds the farthest spot reached along the view (core GoalPick) on the tools thread, and hands it to
     * {@code then} on the game thread (null for none). Returns an error to show, or null when it started.
     */
    static String forward(Minecraft mc, int blocks, java.util.function.Consumer<Goal.Block> then) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        var lvl = mc.level;
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p), across = blocks + GoalPick.SIDE + 2;
        int[] full = Reach.box(px, py, pz, Compat.minY(lvl), Compat.maxY(lvl));
        int[] box = {px - across, full[1], pz - across, px + across, full[4], pz + across};
        Snapshot snap = MinePatherClient.DRIVER.toolSnapshot(lvl, box);
        PlayerSim start = PlayerState.toSim(snap, p);
        PlanSettings s = MinePatherClient.DRIVER.settings.copy();
        int health = (int) Math.ceil(p.getHealth());
        double x = p.getX(), z = p.getZ();
        float yaw = Compat.yaw(p);
        MinePatherClient.TOOLS.execute(() -> {
            Goal.Block g = null;
            String failed = null;
            try {
                g = GoalPick.forward(Reach.of(snap.world, box, start, s, health, blocks * 20), x, z, yaw, blocks);
            } catch (RuntimeException e) {
                failed = "finding the spot ahead failed: " + e;
            }
            Goal.Block got = g;
            String why = failed;
            mc.execute(() -> {
                if (mc.level != lvl || mc.player == null) return; // another world by now
                if (why != null) Messages.say(Messages.Source.COMMAND, why, true);
                else then.accept(got);
            });
        });
        return null;
    }

    /**
     * The cells to draw: the reached ones first, nearest the start first, in the colours of near to far, then the
     * stand cells out of reach, grey and fainter; MAX_CELLS at most.
     */
    private static List<float[]> list(Reach r, PlayerSim start, int maxTicks, Palette.Scheme scheme) {
        List<float[]> reached = new ArrayList<>(), not = new ArrayList<>();
        float[] good = Palette.good(scheme), bad = Palette.bad(scheme);
        r.forEach((x, y, z, feetY, ticks) -> {
            float dx = (float) (x + 0.5 - start.x), dz = (float) (z + 0.5 - start.z);
            float d2 = dx * dx + dz * dz;
            if (ticks == Float.POSITIVE_INFINITY) {
                not.add(new float[]{x, feetY, z, 0.5f, 0.5f, 0.5f, 0.12f, d2});
                return;
            }
            float t = Math.min(1, ticks / maxTicks);
            reached.add(new float[]{x, feetY, z, good[0] + (bad[0] - good[0]) * t, good[1] + (bad[1] - good[1]) * t,
                    good[2] + (bad[2] - good[2]) * t, 0.35f, d2});
        });
        java.util.Comparator<float[]> near = java.util.Comparator.comparingDouble(c -> c[7]);
        reached.sort(near);
        not.sort(near);
        List<float[]> out = new ArrayList<>(Math.min(MAX_CELLS, reached.size() + not.size()));
        for (float[] c : reached) if (out.size() < MAX_CELLS) out.add(c);
        for (float[] c : not) if (out.size() < MAX_CELLS) out.add(c);
        return out;
    }

    /** Whether a map is shown (in this world). */
    static boolean on() {
        Object l = level.get();
        if (cells != null && (l == null || l != Minecraft.getInstance().level)) clear();
        return cells != null;
    }

    static void clear() {
        cells = null;
        count = 0;
        level = new java.lang.ref.WeakReference<>(null);
    }

    /** The cells to draw (see {@link #cells}), and how many; null when none are shown. */
    static float[] cells() {
        return on() ? cells : null;
    }

    static int count() {
        return count;
    }
}
