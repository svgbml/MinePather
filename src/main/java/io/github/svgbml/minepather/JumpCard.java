package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.plan.JumpKind;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Locale;

/**
 * The jump card (#hud card), top right: the next jump on the drawn route by its parkour name ({@link JumpKind}: 4b,
 * 3+1, neo, headhitter…), how hard it is, and how far along the route it is taken. The name is worked out once per
 * jump, from a copy of the blocks around it.
 */
final class JumpCard {
    private JumpCard() {
    }

    /**
     * The path and take-off the copy of the blocks (and the name) was made for, the copy, and the name (null until
     * the card shows).
     */
    private static List<double[]> namedFor;
    private static int namedAt = -1;
    private static Snapshot near;
    private static String name;
    /** The next jump to make on the drawn route, and the copy of the blocks around it; null with none. */
    private static Next next;

    /** The next jump to make on {@code path}, with a copy of the blocks around it (its points ± 4, 2 below, 3 above). */
    record Next(List<double[]> path, Jumps.Jump jump, World world) {}

    /** The next jump to make on the drawn route (the landing zone reads it), as of the last tick; null with none. */
    static Next next() {
        return next;
    }
    /** What the card shows (null: nothing), worked out each tick. */
    private static String[] lines;
    private static int hardColour;

    /**
     * Every tick, after the coach: on the drawn route, the first jump to make (hardness 0 or more, or a climb) taken
     * at or after the point you are at, and a copy of the blocks around it (made only for a new jump). With the card
     * on ({@code card}), also its name (worked out once per jump) and the blocks along the route to its take-off.
     */
    static void tick(Minecraft mc, boolean card) {
        lines = null;
        next = null;
        List<double[]> path = MinePatherClient.DRIVER.pathToDraw();
        int step = Hud.step();
        if (path == null || step < 0 || mc.level == null) return;
        Jumps.Jump next = null;
        for (Jumps.Jump j : PathRender.jumps(path))
            if (j.takeoff() >= step && (j.hardness() >= 0 || j.climb())) {
                next = j;
                break;
            }
        if (next == null) return;
        if (path != namedFor || next.takeoff() != namedAt) {
            near = near(mc, path, next);
            name = null;
            namedFor = path;
            namedAt = next.takeoff();
        }
        JumpCard.next = new Next(path, next, near.world);
        if (!card) return;
        if (name == null) name = JumpKind.classify(near.world, path, next.takeoff(), next.landing());
        double blocks = 0;
        for (int i = step + 1; i <= next.takeoff(); i++)
            blocks += Math.hypot(path.get(i)[0] - path.get(i - 1)[0], path.get(i)[2] - path.get(i - 1)[2]);
        String hard = next.hardness() < 0 ? "climb" : "hard " + Math.round(next.hardness() * 100) + "%";
        hardColour = next.hardness() < 0 ? Screens.GREY : PathRender.hardColour(next.hardness());
        lines = new String[]{"Next: " + name, hard, String.format(Locale.ROOT, "in %.1f blocks", blocks)};
    }

    /** The jump's parkour name ({@link JumpKind}) from a small copy of the blocks round it; game thread. */
    static String name(Minecraft mc, List<double[]> path, Jumps.Jump j) {
        return JumpKind.classify(near(mc, path, j).world, path, j.takeoff(), j.landing());
    }

    /**
     * A copy of the blocks around the jump's points: 4 to the sides (the landing zone shifts the jump up to 3 along it,
     * and the body is 0.3 wide), 2 below, 3 above.
     */
    private static Snapshot near(Minecraft mc, List<double[]> path, Jumps.Jump j) {
        double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
        for (int i = j.takeoff(); i <= j.landing(); i++) {
            double[] q = path.get(i);
            x0 = Math.min(x0, q[0]);
            y0 = Math.min(y0, q[1]);
            z0 = Math.min(z0, q[2]);
            x1 = Math.max(x1, q[0]);
            y1 = Math.max(y1, q[1]);
            z1 = Math.max(z1, q[2]);
        }
        return new Snapshot(mc.level, (int) Math.floor(x0) - 4, (int) Math.floor(y0) - 2, (int) Math.floor(z0) - 4,
                (int) Math.floor(x1) + 4, (int) Math.floor(y1) + 3, (int) Math.floor(z1) + 4);
    }

    /**
     * The card at the top right from {@code y} down, right-aligned, hidden with F3; the y under it (with a gap), or
     * {@code y} when it shows nothing.
     */
    static int draw(Gfx g, Minecraft mc, int y) {
        String[] l = lines;
        if (l == null || Compat.debugShown(mc)) return y;
        int w = Compat.guiWidth(mc), width = 0;
        for (String s : l) width = Math.max(width, mc.font.width(s));
        g.accentPanel(w - width - 8, y, w - 2, y + 4 + 10 * l.length);
        int[] colours = {Screens.WHITE, hardColour, Gfx.MUTED};
        for (int k = 0; k < l.length; k++)
            g.text(mc.font, l[k], w - 4 - mc.font.width(l[k]), y + 2 + 10 * k, colours[k]);
        return y + 6 + 10 * l.length;
    }
}
