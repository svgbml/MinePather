package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.Inputs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import java.util.List;
import java.util.Locale;

/**
 * Coach mode, for running a drawn route (#path) yourself: which keys the plan presses where you are now, and a ghost
 * player that runs the route a little ahead of you, so you learn the jumps instead of only following the line. It
 * only shows things; it never presses a key or turns the camera.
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

    /** The route followed, the step of it you are on (from point at to at + 1), how far along it, and how far off. */
    private static List<double[]> path;
    private static int at;
    private static double along, off;

    /** Every tick: finds where on the shown route the player is, near where they were the tick before. */
    static void tick(Minecraft mc) {
        List<double[]> p = MinePatherClient.DRIVER.shownPath();
        if (!on || p == null || p.size() < 2 || mc.player == null) {
            path = null;
            return;
        }
        if (p != path) {
            path = p;
            at = 0;
        }
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        if (!nearest(x, y, z, Math.max(0, at - 20), Math.min(p.size() - 1, at + 100)) || off > OFF)
            nearest(x, y, z, 0, p.size() - 1); // a route that loops back, or a player who went off it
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
        return on && path != null && path == MinePatherClient.DRIVER.shownPath();
    }

    /** The ghost's feet, {@link #LEAD} ticks ahead of you on the route; null when the coach is off. */
    static double[] ghost() {
        if (!showing()) return null;
        int g = Math.min(path.size() - 1, at + LEAD);
        double[] a = path.get(g), b = path.get(Math.min(path.size() - 1, g + 1));
        return new double[]{a[0] + (b[0] - a[0]) * along, a[1] + (b[1] - a[1]) * along, a[2] + (b[2] - a[2]) * along};
    }

    /** The keys to show, over the hotbar: those the plan presses here, which way to turn, and the next jump. */
    static void hud(Gfx g, Minecraft mc) {
        List<Inputs> keys = MinePatherClient.DRIVER.shownKeys();
        if (!showing() || keys == null || mc.player == null || mc.options.hideGui) return;
        Font f = mc.font;
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight(), y = h - 84;
        int i = at + (along > 0.5 ? 1 : 0);
        if (i >= keys.size()) {
            centred(g, f, "Route done", w / 2, y, Screens.WHITE);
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
        int x = w / 2 - total / 2;
        for (int k = 0; k < names.length; k++) {
            int kw = f.width(names[k]) + 4;
            g.fill(x, y - 2, x + kw, y + 10, down[k] ? 0xC0FFFF55 : 0x90000000);
            g.text(f, names[k], x + 2, y, down[k] ? 0xFF000000 : Screens.GREY);
            x += kw + 4;
        }
        float turn = wrap(in.yaw() - Compat.yaw(mc.player));
        String way = Math.abs(turn) < 8 ? "Facing the right way"
                : String.format(Locale.ROOT, "Turn %s %d°", turn > 0 ? "right" : "left", Math.round(Math.abs(turn)));
        int next = -1;
        for (int k = i + 1; k < Math.min(keys.size(), i + WARN + 1) && next < 0; k++) if (keys.get(k).jump() && !keys.get(k - 1).jump()) next = k - i;
        if (next > 0 && !in.jump()) way += String.format(Locale.ROOT, " · jump in %.1f s", next / 20.0);
        centred(g, f, way, w / 2, y - 14, Math.abs(turn) < 8 ? Screens.WHITE : Screens.YELLOW);
    }

    private static void centred(Gfx g, Font f, String s, int x, int y, int colour) {
        int half = f.width(s) / 2;
        g.fill(x - half - 2, y - 2, x + half + 2, y + 10, 0x90000000);
        g.centered(f, s, x, y, colour);
    }

    private static float wrap(float degrees) {
        float d = degrees % 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
