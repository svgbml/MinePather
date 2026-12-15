package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.view.Jumps;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * The route's height profile (#hud profile), bottom centre over the coach's rows: the feet height along the drawn
 * route from its start to its end, a white dot where you are, and a red tick at each hard jump. Worked out once per
 * path object.
 */
final class HeightProfile {
    private HeightProfile() {
    }

    /** The strip's size in GUI pixels, and how far up from the bottom of the screen its top is. */
    static final int W = 200, H = 30, UP = 148;
    /** A flat route is a flat line: the heights are scaled over at least this many blocks. */
    static final double MIN_RANGE = 4;
    /** A jump harder than this gets a tick in the hardest jump colour (red, or orange in the colour-blind scheme). */
    static final double HARD = 0.6;

    /** The path the profile was worked out for, its pixel row per column, each point's column, and the hard jumps' columns. */
    private static List<double[]> madeFor;
    private static int[] rows;
    private static int[] columnOf;
    private static List<Integer> ticks = List.of();

    /** Makes the profile of {@code path}: false when it has no horizontal length to draw. */
    private static boolean make(List<double[]> path) {
        if (path == madeFor) return rows != null;
        madeFor = path;
        rows = null;
        int n = path.size();
        double[] along = new double[n];
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double[] q = path.get(i);
            if (i > 0) along[i] = along[i - 1] + Math.hypot(q[0] - path.get(i - 1)[0], q[2] - path.get(i - 1)[2]);
            lo = Math.min(lo, q[1]);
            hi = Math.max(hi, q[1]);
        }
        double total = along[n - 1];
        if (total < 1e-6) return false;
        if (hi - lo < MIN_RANGE) {
            double mid = (hi + lo) / 2;
            lo = mid - MIN_RANGE / 2;
            hi = mid + MIN_RANGE / 2;
        }
        int[] r = new int[W];
        int i = 0;
        for (int c = 0; c < W; c++) {
            double d = total * c / (W - 1);
            while (i < n - 2 && along[i + 1] < d) i++;
            double seg = along[i + 1] - along[i], t = seg < 1e-9 ? 1 : Math.max(0, Math.min(1, (d - along[i]) / seg));
            double y = path.get(i)[1] + (path.get(i + 1)[1] - path.get(i)[1]) * t;
            r[c] = (int) Math.round((hi - y) / (hi - lo) * (H - 3)) + 1; // 1 to H - 2 from the top
        }
        int[] col = new int[n];
        for (int k = 0; k < n; k++) col[k] = (int) Math.round(along[k] / total * (W - 1));
        List<Integer> t = new ArrayList<>();
        for (Jumps.Jump j : PathRender.jumps(path))
            if (j.hardness() > HARD) t.add((col[j.takeoff()] + col[j.landing()]) / 2);
        rows = r;
        columnOf = col;
        ticks = t;
        return true;
    }

    /** The strip, under a dark background; nothing without a drawn route. */
    static void draw(Gfx g, Minecraft mc) {
        List<double[]> path = MinePatherClient.DRIVER.pathToDraw();
        if (path == null || path.size() < 2 || !make(path)) return;
        int w = Compat.guiWidth(mc), x0 = w / 2 - W / 2, y0 = mc.getWindow().getGuiScaledHeight() - UP;
        g.panel(x0 - 2, y0 - 2, x0 + W + 2, y0 + H + 2);
        for (int c = 0; c < W; c++) {
            // a column from this height to the last one's, so steep steps stay joined
            int a = rows[c], b = c > 0 ? rows[c - 1] : a;
            g.fill(x0 + c, y0 + Math.min(a, b), x0 + c + 1, y0 + Math.max(a, b) + 1, Gfx.MUTED);
        }
        int hard = PathRender.hardColour(1);
        for (int c : ticks) g.fill(x0 + c, y0 + H - 5, x0 + c + 1, y0 + H, hard);
        int step = Hud.step();
        if (step >= 0 && step < columnOf.length) {
            int c = columnOf[step];
            g.fill(x0 + c - 1, y0 + rows[c] - 1, x0 + c + 2, y0 + rows[c] + 2, Screens.WHITE);
        }
    }
}
