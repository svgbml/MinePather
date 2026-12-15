package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Glides;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.view.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * The glide map (#glide): where a fan of elytra glides from where you are lands safely, coloured by how soon, from
 * core Glides; and the best of them toward the goal shown, if there is one. A picture of one moment, as #reach is: it
 * only draws, and stays until #glide off, a new #glide or another world.
 */
final class GlideView {
    /** Cells further than this from the camera aren't drawn. */
    static final double DRAW_REACH = 128;
    /** Per cell x, y (the feet height), z, r, g, b, a; built once per result. Game thread. */
    private static float[] cells;
    private static int count;
    /** The best glide's points (x, y, z each), or null; and the points where a rocket was fired. */
    private static float[] best, rockets;
    /** The level the shown map belongs to. */
    private static java.lang.ref.WeakReference<Object> level = new java.lang.ref.WeakReference<>(null);
    /** True while a glide map is being worked out. Game thread. */
    private static boolean working;

    private GlideView() {
    }

    /**
     * Snapshots the box round the player on the game thread, then flies the fan on the tools thread; the chat says how
     * it went. Returns an error to show, or null when it started.
     */
    static String start(Minecraft mc, Glides.Options asked) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        if (!Compat.canGlide(p)) return "no elytra on";
        if (working) return "still working out the last one";
        var lvl = mc.level;
        int[] box = Glides.box(Compat.blockX(p), Compat.blockY(p), Compat.blockZ(p), Compat.minY(lvl), Compat.maxY(lvl));
        Snapshot snap = MinePatherClient.DRIVER.toolSnapshot(lvl, box);
        PlayerSim start = PlayerState.toSim(snap, p);
        PlanSettings s = MinePatherClient.DRIVER.settings;
        int health = (int) Math.ceil(p.getHealth());
        // the damage a landing (or a wall) may do: none counted with fall damage off, else what #falldamage allows and
        // #minhealth leaves
        int maxDamage = s.ignoreFallDamage ? -1 : Math.min(s.maxFallDamagePerJump, Math.max(0, health - s.minHealth));
        Glides.Options o = new Glides.Options(asked.rockets(), asked.flight(), maxDamage);
        List<Goal> goals = MinePatherClient.DRIVER.goalsToDraw();
        Goal goal = goals == null || goals.isEmpty() ? null : goals.get(goals.size() - 1);
        Palette.Scheme scheme = PathRender.looks.scheme();
        working = true;
        MinePatherClient.TOOLS.execute(() -> {
            String msg;
            float[] built = null, line = null, marks = null;
            int n = 0;
            try {
                Glides g = Glides.of(snap.world, box, start, o);
                built = cells(g, scheme);
                n = built.length / 7;
                Glides.Glide b = goal == null ? null : g.best(goal);
                if (b != null) {
                    line = new float[b.path().size() * 3];
                    for (int i = 0; i < b.path().size(); i++) {
                        double[] at = b.path().get(i);
                        line[i * 3] = (float) at[0];
                        line[i * 3 + 1] = (float) at[1];
                        line[i * 3 + 2] = (float) at[2];
                    }
                    marks = new float[b.rocketAt().length * 3];
                    for (int i = 0; i < b.rocketAt().length; i++)
                        System.arraycopy(line, Math.min(b.rocketAt()[i], b.path().size() - 1) * 3, marks, i * 3, 3);
                }
                msg = String.format(java.util.Locale.ROOT, "glide: %,d landing spots from %,d glides (%,d left the area), %,d ms",
                        g.cells(), g.glides(), g.leftTheBox(), g.millis())
                        + (b == null ? "" : String.format(java.util.Locale.ROOT, "; the best toward %s: yaw %.0f, pitch %.0f, %.1f s%s",
                        goal, b.yaw(), b.pitch(), b.ticks() / 20.0, goal.contains(snap.world, (int) Math.floor(b.end()[0]),
                                (int) Math.floor(b.end()[1] + 1e-6), (int) Math.floor(b.end()[2])) ? "" : ", landing short of it"));
            } catch (RuntimeException e) {
                msg = "glide failed: " + e;
            }
            float[] cs = built, ln = line, mk = marks;
            int k = n;
            String said = msg;
            mc.execute(() -> {
                working = false;
                if (mc.level != lvl) return; // another world by now
                if (cs != null) {
                    cells = cs;
                    count = k;
                    best = ln;
                    rockets = mk;
                    level = new java.lang.ref.WeakReference<>(lvl);
                }
                Messages.chat(said);
            });
        });
        return null;
    }

    /** The landing cells in the colours of soon to late: per cell x, feet y, z, r, g, b, a. */
    private static float[] cells(Glides g, Palette.Scheme scheme) {
        List<float[]> list = new ArrayList<>();
        int[] most = {1};
        g.forEach((x, y, z, feetY, ticks) -> {
            list.add(new float[]{x, feetY, z, ticks});
            most[0] = Math.max(most[0], ticks);
        });
        float[] good = Palette.good(scheme), bad = Palette.bad(scheme);
        float[] out = new float[list.size() * 7];
        for (int i = 0; i < list.size(); i++) {
            float[] c = list.get(i);
            float t = c[3] / most[0];
            out[i * 7] = c[0];
            out[i * 7 + 1] = c[1];
            out[i * 7 + 2] = c[2];
            out[i * 7 + 3] = good[0] + (bad[0] - good[0]) * t;
            out[i * 7 + 4] = good[1] + (bad[1] - good[1]) * t;
            out[i * 7 + 5] = good[2] + (bad[2] - good[2]) * t;
            out[i * 7 + 6] = 0.35f;
        }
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
        best = null;
        rockets = null;
        level = new java.lang.ref.WeakReference<>(null);
    }

    /** The landing cells to draw (see {@link #cells}); null when none are shown. */
    static float[] cells() {
        return on() ? cells : null;
    }

    static int count() {
        return count;
    }

    /** The best glide's points toward the goal, x, y, z each; null when none is shown. */
    static float[] best() {
        return on() ? best : null;
    }

    /** The points along the best glide where a rocket is fired, x, y, z each; null when none is shown. */
    static float[] rockets() {
        return on() ? rockets : null;
    }
}
