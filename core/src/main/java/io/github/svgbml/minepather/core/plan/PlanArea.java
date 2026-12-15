package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;

import java.util.List;

/**
 * Where the planner looks: the box around player and goal it has always used, and, with a {@link CoarseMap}, a box
 * along the rough route instead. A route that winds far from both ends (a basement whose only stairs are at the end
 * of a long tunnel, a wall whose end is far off) fits in a long, narrow box along it, where a box around player and
 * goal would have to be huge to hold it.
 */
public final class PlanArea {
    private PlanArea() {}

    /** How far around the player the rough map reaches, sideways (twelve chunks, a usual render distance). */
    public static final int COARSE_RADIUS = 192;
    /** How far above and below player and goal the rough map reaches. */
    public static final int COARSE_HEIGHT = 48;
    /**
     * Furthest along the rough route a box reaches, measured as its width or depth: past that the goal is approached
     * in parts, as before (see PlanSettings.RADIUS).
     */
    public static final int ROUTE_SPAN = 2 * PlanSettings.RADIUS;

    /**
     * How far #path (the whole route found before moving) looks from the player, sideways. The client holds the
     * world only as far as its render distance; #path copies what lies between player and goal, so this is a limit on
     * that copy (a route there takes a second or so to copy at most).
     */
    public static final int PREVIEW_REACH = 256;
    /**
     * Room #path leaves around player, checkpoints and goal for a way round: the only bridge over a river, or the end
     * of a cliff, can be well off the straight line. With 48 (AREA_MARGIN, as a goto's boxes use) one in ten of short
     * routes over generated terrain had no way in the box; a goto finds those by walking and looking again.
     */
    public static final int PREVIEW_MARGIN = 96;
    /** Blocks copied past the sides of the #path box: a player at its edge still bumps into what stands just past it. */
    public static final int PREVIEW_SKIN = 2;

    /**
     * The box #path searches, as map bounds: around the player at (px, py, pz) and every leg with {@link #PREVIEW_MARGIN};
     * null when a leg lies more than {@link #PREVIEW_REACH} from the player sideways or PlanSettings.HEIGHT up or
     * down. Even a leg at that reach keeps half the margin past it (a way in from its far side). The world copied for it must hold {@link #PREVIEW_SKIN} more blocks on each side, and every column
     * up to its top: a hill cut off at the top of the box is a floor that isn't there, and a route found over it
     * walks into the hill. The bounds handed to the search then reach that top too (the box's own top, 16 above
     * player and goal, kept the rough map from every way over a higher ridge).
     */
    public static int[] preview(int px, int py, int pz, List<Goal.Block> legs) {
        int m = PREVIEW_MARGIN, r = PREVIEW_REACH + PREVIEW_MARGIN / 2, h = PlanSettings.HEIGHT;
        int x1 = px, y1 = py, z1 = pz, x2 = px, y2 = py, z2 = pz;
        for (Goal.Block l : legs) {
            if (Math.abs(l.x() - px) > PREVIEW_REACH || Math.abs(l.z() - pz) > PREVIEW_REACH || Math.abs(l.y() - py) > h) return null;
            x1 = Math.min(x1, l.x());
            y1 = Math.min(y1, l.y());
            z1 = Math.min(z1, l.z());
            x2 = Math.max(x2, l.x());
            y2 = Math.max(y2, l.y());
            z2 = Math.max(z2, l.z());
        }
        return new int[]{Math.max(x1 - m, px - r), Math.max(y1 - 24, py - h), Math.max(z1 - m, pz - r),
                Math.min(x2 + m, px + r), Math.min(y2 + 16, py + h), Math.min(z2 + m, pz + r)};
    }

    /** The box around player and goal with margin m, at most RADIUS from the player, clipped to the map bounds mb. */
    public static int[] around(int[] mb, PlayerSim p, Goal.Block g, int m) {
        int px = (int) Math.floor(p.x), py = (int) Math.floor(p.y), pz = (int) Math.floor(p.z);
        return new int[]{
                Math.max(Math.max(Math.min(px, g.x()) - m, PlanSettings.boxLo(px, g.x(), m)), mb[0]),
                Math.max(Math.max(Math.min(py, g.y()) - 24, py - PlanSettings.HEIGHT), mb[1]),
                Math.max(Math.max(Math.min(pz, g.z()) - m, PlanSettings.boxLo(pz, g.z(), m)), mb[2]),
                Math.min(Math.min(Math.max(px, g.x()) + m, PlanSettings.boxHi(px, g.x(), m)), mb[3]),
                Math.min(Math.min(Math.max(py, g.y()) + 16, py + PlanSettings.HEIGHT), mb[4] + 2),
                Math.min(Math.min(Math.max(pz, g.z()) + m, PlanSettings.boxHi(pz, g.z(), m)), mb[5])};
    }

    /**
     * Whether a rough map is worth building (it takes up to a second or two on a big hilly area): when the goal lies
     * outside the box around player and goal (more than {@link PlanSettings#RADIUS} away), or when that box had no
     * way and the margin grew (see DeadEnds). Otherwise the box around player and goal holds the way, as it always
     * has. A rough map built before for the same goal is used either way (see GuideCache.coarse).
     */
    public static boolean needsCoarse(int[] mb, PlayerSim p, Goal.Block g, int m) {
        if (m > PlanSettings.AREA_MARGIN) return true;
        int[] a = around(mb, p, g, m);
        return g.x() < a[0] || g.x() > a[3] || g.z() < a[2] || g.z() > a[5] || g.y() < a[1] || g.y() > a[4];
    }

    /** The area the rough map covers for a player at p: {@link #COARSE_RADIUS} around, clipped to the map bounds mb. */
    public static int[] coarseRegion(int[] mb, PlayerSim p, Goal.Block g) {
        int px = (int) Math.floor(p.x), py = (int) Math.floor(p.y), pz = (int) Math.floor(p.z);
        return new int[]{Math.max(px - COARSE_RADIUS, mb[0]), Math.max(Math.min(py, g.y()) - COARSE_HEIGHT, mb[1]),
                Math.max(pz - COARSE_RADIUS, mb[2]), Math.min(px + COARSE_RADIUS, mb[3]),
                Math.min(Math.max(py, g.y()) + COARSE_HEIGHT, mb[4]), Math.min(pz + COARSE_RADIUS, mb[5])};
    }

    /**
     * The box to plan in: along the rough route from the player (up to {@link #ROUTE_SPAN} across) with half the
     * margin m around it, as high as {@link #around} reaches above and below; or {@link #around} when the rough map
     * has no route from here, and joined with it when the rough route doesn't reach a goal inside the rough map.
     * Clipped to the map bounds mb.
     */
    public static int[] box(int[] mb, PlayerSim p, Goal.Block g, int m, CoarseMap c) {
        if (c == null) return around(mb, p, g, m);
        List<double[]> route = c.route(p, ROUTE_SPAN);
        if (route.isEmpty()) return around(mb, p, g, m);
        int px = (int) Math.floor(p.x), py = (int) Math.floor(p.y), pz = (int) Math.floor(p.z);
        int lx = px, hx = px, lz = pz, hz = pz, ly = py, hy = py;
        for (double[] r : route) {
            lx = Math.min(lx, (int) r[0]);
            hx = Math.max(hx, (int) r[0]);
            ly = Math.min(ly, (int) Math.floor(r[1]));
            hy = Math.max(hy, (int) Math.floor(r[1]));
            lz = Math.min(lz, (int) r[2]);
            hz = Math.max(hz, (int) r[2]);
        }
        int h = m / 2;
        // inside the rough map's area too: past it nothing rates the ways out
        int[] b = {Math.max(Math.max(lx - h, mb[0]), c.x0), Math.max(Math.max(ly - 24, py - PlanSettings.HEIGHT), mb[1]),
                Math.max(Math.max(lz - h, mb[2]), c.z0), Math.min(Math.min(hx + h, mb[3]), c.x0 + c.sx - 1),
                Math.min(Math.min(hy + 16, py + PlanSettings.HEIGHT), mb[4] + 2), Math.min(Math.min(hz + h, mb[5]), c.z0 + c.sz - 1)};
        // the rough map knows no neos or odd jumps: where it finds no way to a goal in its own area, the way may
        // still be there, so the box around player and goal stays in
        boolean goalInside = g.x() >= c.x0 && g.x() < c.x0 + c.sx && g.z() >= c.z0 && g.z() < c.z0 + c.sz;
        if (goalInside && !c.reachesGoal(p)) {
            int[] a = around(mb, p, g, m);
            for (int k = 0; k < 3; k++) {
                b[k] = Math.min(b[k], a[k]);
                b[k + 3] = Math.max(b[k + 3], a[k + 3]);
            }
        }
        return b;
    }
}
