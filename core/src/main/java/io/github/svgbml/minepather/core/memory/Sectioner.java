package io.github.svgbml.minepather.core.memory;

import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.World;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits a walk (the positions the player stood on, in walking order) into the sections of a remembered route:
 * ground, climbs that go mostly up or mostly across, platforms and the top platform (see GLOSSARY.md and
 * docs/ROUTE_MEMORY.md).
 */
public final class Sectioner {
    /** How the player got onto a position: walked (or fell), jumped, climbed a ladder or vine, swam, or was teleported. */
    public enum How { WALK, JUMP, CLIMB, SWIM, TELEPORT }

    /** One tick the player stood, climbed or swam: the block the feet were in and how they got there. */
    public record Step(int x, int y, int z, How how) {
        Pos pos() {
            return new Pos(x, y, z);
        }
    }

    /** Walking at most this many blocks above or below the route's starting height is ground. */
    static final int NEAR_START = 2;
    /** At least this many positions of walking with no jump, at height, make a platform. */
    static final int PLATFORM = 4;
    /** The jumps a climb's direction is judged over. */
    static final int WINDOW = 3;
    /** A climb with fewer jumps than this that stays near the starting height (a jump over a ditch) is ground. */
    static final int MIN_CLIMB = 2;
    /** A climb only turns from up to across (or back) after at least this many jumps the new way. */
    static final int MIN_RUN = 3;
    /** A single step up with at least this much walking on both sides stays part of the walk. */
    static final int STEP_ROOM = 2;

    private static final byte WALKING = 0, EVENT = 1, STEP = 2;
    private static final byte UNSET = 0, GROUND = 1, FLAT = 2, CLIMB = 3;

    /** The blocks, to tell a hop along a floor from a jump over a gap; null takes every jump as one over a gap. */
    private final World world;

    public Sectioner(World world) {
        this.world = world;
    }

    /** Splits a walk at its teleports: each part is a remembered route of its own. */
    public static List<List<Step>> routes(List<Step> walk) {
        List<List<Step>> out = new ArrayList<>();
        List<Step> cur = new ArrayList<>();
        for (Step s : walk) {
            if (s.how() == How.TELEPORT && !cur.isEmpty()) {
                out.add(cur);
                cur = new ArrayList<>();
            }
            cur.add(s);
        }
        if (!cur.isEmpty()) out.add(cur);
        return out;
    }

    /**
     * What a walk stopped by the user keeps: the sections of each route of {@link #routes}. A teleport ended every
     * route before the last, so those keep all their sections; the last drops its last section, the one the player
     * was in. Routes left with no sections are left out.
     */
    public List<List<Section>> stoppedRoutes(List<Step> walk, LocalDate walked) {
        List<List<Step>> routes = routes(walk);
        List<List<Section>> out = new ArrayList<>();
        for (int r = 0; r < routes.size(); r++) {
            List<Section> s = sections(routes.get(r), walked);
            if (r == routes.size() - 1) s = s.isEmpty() ? s : new ArrayList<>(s.subList(0, s.size() - 1));
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    /** The sections of one route, numbered per kind in walking order. */
    public List<Section> sections(List<Step> route, LocalDate walked) {
        // one entry per block, not per tick; the ticks say which block was stood on most
        List<Pos> p = new ArrayList<>();
        List<How> how = new ArrayList<>();
        Map<Pos, Integer> ticks = new HashMap<>();
        for (Step s : route) {
            Pos q = s.pos();
            ticks.merge(q, 1, Integer::sum);
            if (!p.isEmpty() && p.get(p.size() - 1).equals(q)) continue;
            p.add(q);
            how.add(s.how());
        }
        int n = p.size();
        if (n == 0) return List.of();

        // which arrivals are climbing: a jump up or over a gap, a ladder or vine up, swimming up
        byte[] ev = new byte[n];
        for (int i = 1; i < n; i++) ev[i] = event(p.get(i - 1), p.get(i), how.get(i));
        // a single step up with walking on both sides (a step on a roof, a terrace on a hill) is walking
        for (int i = 1; i < n; i++)
            if (ev[i] == STEP) ev[i] = walkRun(ev, i, -1) >= STEP_ROOM && walkRun(ev, i, 1) >= STEP_ROOM ? WALKING : EVENT;

        // walking: ground before the first climb and near the starting height, a platform when long enough at
        // height, else part of the climb before it
        int base = p.get(0).y();
        byte[] label = new byte[n];
        boolean climbed = false;
        for (int i = 0; i < n; ) {
            if (ev[i] == EVENT) {
                label[i++] = CLIMB;
                climbed = true;
                continue;
            }
            int j = i;
            if (!climbed) {
                while (j < n && ev[j] != EVENT) j++;
                for (; i < j; i++) label[i] = GROUND;
                continue;
            }
            boolean near = near(p.get(i), base);
            while (j < n && ev[j] != EVENT && near(p.get(j), base) == near) j++;
            byte l = near ? GROUND : j - i >= PLATFORM ? FLAT : label[i - 1] == CLIMB ? CLIMB : GROUND;
            for (; i < j; i++) label[i] = l;
        }

        // a climb of a jump or so that never leaves the starting height is a jump over a ditch: ground
        for (int a = 0; a < n; ) {
            if (label[a] != CLIMB) {
                a++;
                continue;
            }
            int b = a, jumps = 0;
            boolean low = true;
            for (; b < n && label[b] == CLIMB; b++) {
                if (ev[b] == EVENT) jumps++;
                low &= near(p.get(b), base);
            }
            if (jumps < MIN_CLIMB && low) for (int i = a; i < b; i++) label[i] = GROUND;
            a = b;
        }

        // each climb split where its jumps switch between mostly up and mostly across
        boolean[] up = new boolean[n];
        for (int a = 0; a < n; ) {
            if (label[a] != CLIMB) {
                a++;
                continue;
            }
            int b = a;
            while (b < n && label[b] == CLIMB) b++;
            direction(p, how, ev, a, b, up);
            a = b;
        }

        List<Section> out = new ArrayList<>();
        int grounds = 0, climbs = 0, platforms = 0;
        for (int a = 0; a < n; ) {
            int b = a + 1;
            while (b < n && label[b] == label[a] && (label[a] != CLIMB || up[b] == up[a])) b++;
            Kind k = label[a] == GROUND ? Kind.GROUND : label[a] == FLAT ? Kind.PLATFORM : up[a] ? Kind.UP_CLIMB : Kind.ACROSS_CLIMB;
            int number = k == Kind.GROUND ? ++grounds : k == Kind.PLATFORM ? ++platforms : ++climbs;
            List<Pos> at = p.subList(a, b);
            out.add(new Section(k, number, 0, at, most(at, ticks), walked));
            a = b;
        }
        int last = out.size() - 1;
        if (out.get(last).kind() == Kind.PLATFORM) {
            Section s = out.get(last);
            out.set(last, new Section(Kind.TOP_PLATFORM, s.number(), 0, s.at(), s.most(), walked));
        }
        return out;
    }

    /**
     * Marks up[] for the climb at positions a..b-1: each jump is judged with the {@link #WINDOW} jumps up to it, by
     * the height gained against the distance across; ladders, vines and swimming up always go up. The walking
     * after a jump goes with it.
     */
    private static void direction(List<Pos> p, List<How> how, byte[] ev, int a, int b, boolean[] up) {
        List<Integer> jumps = new ArrayList<>();
        for (int i = a; i < b; i++) if (ev[i] == EVENT) jumps.add(i);
        boolean[] dir = new boolean[jumps.size()];
        for (int k = 0; k < jumps.size(); k++) {
            int e = jumps.get(k);
            if (how.get(e) == How.CLIMB || how.get(e) == How.SWIM) {
                dir[k] = true;
                continue;
            }
            Pos from = p.get(jumps.get(Math.max(0, k - WINDOW + 1)) - 1), to = p.get(e);
            dir[k] = to.y() - from.y() >= Math.hypot(to.x() - from.x(), to.z() - from.z());
        }
        // fewer than MIN_RUN jumps one way, with jumps the other way next to them, follow those: the shortest such
        // run first, until every run is long enough or the climb is one run
        while (true) {
            int bestStart = -1, bestLen = Integer.MAX_VALUE;
            int runs = 0;
            for (int k = 0; k < dir.length; ) {
                int e = k;
                while (e < dir.length && dir[e] == dir[k]) e++;
                runs++;
                if (e - k < MIN_RUN && e - k < bestLen) {
                    bestStart = k;
                    bestLen = e - k;
                }
                k = e;
            }
            if (runs <= 1 || bestStart < 0) break;
            for (int k = bestStart; k < bestStart + bestLen; k++) dir[k] = !dir[k];
        }
        boolean cur = dir.length > 0 && dir[0];
        for (int i = a, k = 0; i < b; i++) {
            if (k < jumps.size() && jumps.get(k) == i) cur = dir[k++];
            up[i] = cur;
        }
    }

    /** Whether arriving at b from a by {@code h} is climbing (EVENT), walking, or a step up (STEP, decided later). */
    private byte event(Pos a, Pos b, How h) {
        switch (h) {
            case CLIMB:
                return b.y() >= a.y() ? EVENT : WALKING;
            case SWIM:
                return b.y() > a.y() ? EVENT : WALKING;
            case JUMP:
                break;
            default:
                return WALKING;
        }
        int rise = b.y() - a.y(), across = Math.max(Math.abs(b.x() - a.x()), Math.abs(b.z() - a.z()));
        if (rise >= 2) return EVENT;
        boolean floor = across <= 1 || floorBetween(a, b);
        if (rise <= 0) return floor ? WALKING : EVENT; // a hop along a floor, or a jump over a gap
        return floor ? STEP : EVENT;
    }

    /** Positions of plain walking next to i, going backward (dir -1) or forward; the route's start or end counts as enough. */
    private static int walkRun(byte[] ev, int i, int dir) {
        int c = 0;
        for (int j = i + dir; j >= 0 && j < ev.length; j += dir) {
            if (ev[j] != WALKING) return c;
            c++;
        }
        return Math.max(c, STEP_ROOM);
    }

    /** Every column between a and b (their own columns left out) has a floor at a's or b's height. */
    private boolean floorBetween(Pos a, Pos b) {
        if (world == null) return false;
        double dx = b.x() - a.x(), dz = b.z() - a.z();
        int steps = (int) Math.ceil(Math.hypot(dx, dz) * 4);
        for (int s = 1; s < steps; s++) {
            double t = s / (double) steps;
            int x = (int) Math.floor(a.x() + 0.5 + dx * t), z = (int) Math.floor(a.z() + 0.5 + dz * t);
            if ((x == a.x() && z == a.z()) || (x == b.x() && z == b.z())) continue;
            if (!floorAt(x, a.y(), z) && !floorAt(x, b.y(), z)) return false;
        }
        return true;
    }

    /** Something to stand on with the feet in block y of column (x, z): a block right under it or low in it. */
    private boolean floorAt(int x, int y, int z) {
        return !world.noCollision(new Box(x + 0.25, y - 0.25, z + 0.25, x + 0.75, y + 0.5, z + 0.75), null);
    }

    private static boolean near(Pos q, int base) {
        return Math.abs(q.y() - base) <= NEAR_START;
    }

    private static Pos most(List<Pos> at, Map<Pos, Integer> ticks) {
        Pos best = at.get(0);
        for (Pos q : at) if (ticks.get(q) > ticks.get(best)) best = q;
        return best;
    }
}
