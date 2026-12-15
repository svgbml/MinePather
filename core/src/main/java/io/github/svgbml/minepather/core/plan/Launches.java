package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The launches an item gives the guide map (see GuideMap.bounces): how high a launch from standing rises, and how far
 * sideways it carries you per height you land at. A wind charge's launch has no run-up, so it reaches much less far
 * than a slime bounce of the same height; a riptide's carries far. Each kind is simulated once in the physics,
 * standing on a small floor (in a pool 1 deep, for a riptide from water), sprinting at the landing from the tick after
 * the knock or the release, and the tables are kept per rules, effects and Riptide level.
 */
final class Launches {
    /** Where a launch starts: from the ground (a wind charge thrown at the feet). */
    static final byte GROUND = 0;
    /** Where a launch starts: in water (a riptide trident let go). */
    static final byte WATER = 1;
    /** Where a launch starts: on the ground in the rain (a riptide trident let go). */
    static final byte RAIN = 2;
    /** The pitches a riptide's table is made from, and the riptide moves are tried at (degrees, up). */
    static final float[] RIPTIDE_PITCHES = {-15, -30, -45, -60};
    /** The ticks before a riptide's release: aiming, then holding it 10. */
    static final int RIPTIDE_PRE = 11;
    /** Height step of the tables (blocks). */
    static final double STEP = 0.25;
    /** What the reach adds to the flight's sideways travel to go block middle to block middle (as GuideMap.bounceReach). */
    static final double BODY = 1.6;

    /**
     * One kind of launch.
     *
     * @param where  {@link #GROUND}, {@link #WATER} or {@link #RAIN}
     * @param apex   how high it rises from standing (blocks)
     * @param reach  per height landed (index × {@link #STEP} up), the sideways reach block middle to block middle
     * @param ticks  per height landed, the ticks from the knock to the landing
     * @param cost   the ticks before the knock: aiming, the throw, the wait for the knock
     */
    record Kind(byte where, double apex, float[] reach, float[] ticks, float cost) {}

    private final List<Kind> kinds;
    private final Kind wind;
    /** The furthest any riptide kind reaches (0 for none): how far round a cell the guide looks for one. */
    private final double far;

    private Launches(List<Kind> kinds, Kind wind) {
        this.kinds = kinds;
        this.wind = wind;
        double f = 0;
        for (Kind k : kinds)
            if (k.where() != GROUND) for (float v : k.reach()) f = Math.max(f, v);
        this.far = f;
    }

    /** The furthest sideways reach of the riptide kinds, 0 without them. */
    double far() {
        return far;
    }

    /** The wind charge's launch, or null. */
    Kind wind() {
        return wind;
    }

    /** Kind number i (as GuideMap's per-cell launch kind holds it). */
    Kind kind(int i) {
        return kinds.get(i);
    }

    int count() {
        return kinds.size();
    }

    private record Key(String version, JumpProfile pf, boolean wind, int riptide) {}

    private static final Map<Key, Launches> MADE = new ConcurrentHashMap<>();
    private static final Launches NONE = new Launches(List.of(), null);

    /**
     * The launches open to {@code start} with settings s: a wind charge's when s.windCharges is on, the hotbar holds
     * one and its rules have them; a riptide's from water and from rain when s.riptide is on and the hotbar holds a
     * riptide trident. Null when there are none (every caller without item flags), so the guide is as before. The
     * same object for the same rules, effects and level, so the guide cache can compare by identity.
     */
    static Launches of(PlayerSim start, PlanSettings s) {
        boolean wind = s.windCharges && start.hotbar.slotOf(Hotbar.Kind.WIND_CHARGE) >= 0;
        int riptide = s.riptide ? riptideLevel(start.hotbar) : 0;
        if (!wind && riptide == 0) return null;
        JumpProfile pf = JumpProfile.of(start, !s.allowSprint);
        Launches l = MADE.computeIfAbsent(new Key(start.rules.version, pf, wind, riptide),
                k -> make(start, !s.allowSprint, wind, riptide));
        return l == NONE ? null : l;
    }

    /** The highest Riptide level of the hotbar's tridents, 0 for none. */
    static int riptideLevel(Hotbar h) {
        int best = 0;
        for (int k = 0; k < Hotbar.SLOTS; k++) {
            Hotbar.Stack st = h.get(k);
            if (st != null && st.kind() == Hotbar.Kind.TRIDENT) best = Math.max(best, st.riptide());
        }
        return best;
    }

    private static Launches make(PlayerSim start, boolean walk, boolean wind, int riptide) {
        List<Kind> kinds = new ArrayList<>();
        Kind w = wind ? windLaunch(start, walk) : null;
        if (w != null) kinds.add(w);
        if (riptide > 0) {
            Kind k = riptideLaunch(start, walk, riptide, false);
            if (k != null) kinds.add(k);
            k = riptideLaunch(start, walk, riptide, true);
            if (k != null) kinds.add(k);
        }
        return kinds.isEmpty() ? NONE : new Launches(List.copyOf(kinds), w);
    }

    /**
     * The wind charge's launch, simulated: on a 3 × 3 floor, a throw straight down, no keys until the knock, then
     * forward from the tick after it (sprinting unless {@code walk}). Null when the throw does nothing (no wind charges
     * on these rules).
     */
    static Kind windLaunch(PlayerSim start, boolean walk) {
        PlayerSim c = standIn(start, start.rules);
        c.hotbar = Hotbar.of(Hotbar.parse("wind_charge"));
        c.tick(Inputs.aim(0, 0, 90));
        c.tick(Inputs.use(0, 0, 90));
        if (c.failedUses > 0) return null;
        int pre = 2;
        for (int k = 0; k < 4 && c.vy <= 0.3; k++, pre++) c.tick(Inputs.none(0));
        if (c.vy <= 0.3) return null;
        Inputs go = walk ? Inputs.walk(0) : Inputs.sprint(0);
        List<double[]> path = new ArrayList<>(); // {y, sideways travel} after each tick of the flight
        double z0 = c.z;
        for (int t = 0; t < 80 && c.y > -2; t++) {
            c.tick(go);
            path.add(new double[]{c.y, c.z - z0});
        }
        float[][] tt = table(path);
        return new Kind(GROUND, apexOf(path), tt[0], tt[1], pre);
    }

    /** The highest point of a flight's path (0 at least). */
    private static double apexOf(List<double[]> path) {
        double apex = 0;
        for (double[] at : path) apex = Math.max(apex, at[0]);
        return apex;
    }

    /**
     * A flight's tables: per height (index × {@link #STEP} up to its apex), the sideways travel where it comes back
     * down through that height, plus {@link #BODY}, and the ticks to there.
     */
    private static float[][] table(List<double[]> path) {
        int n = (int) Math.floor(apexOf(path) / STEP) + 1;
        float[] reach = new float[n], ticks = new float[n];
        int top = 0;
        for (int t = 0; t < path.size(); t++) if (path.get(t)[0] >= path.get(top)[0]) top = t;
        for (int i = 0; i < n; i++) {
            double up = i * STEP;
            int t = top;
            while (t < path.size() - 1 && path.get(t)[0] > up) t++;
            reach[i] = (float) (path.get(t)[1] + BODY);
            ticks[i] = t + 1;
        }
        return new float[][]{reach, ticks};
    }

    /**
     * A riptide trident's launch at Riptide {@code level}, simulated: standing in a pool 1 deep (or, with {@code rain},
     * on a floor in the rain), aim at each of {@link #RIPTIDE_PITCHES}, hold the use 10 ticks and let go, then
     * forward (sprinting unless {@code walk}) until it comes down. Per height the furthest of the four, cut to
     * GuideMap.MAX_REACH. Null if no release launches.
     */
    static Kind riptideLaunch(PlayerSim start, boolean walk, int level, boolean rain) {
        PlayerSim base = standIn(start, start.rules);
        if (rain) base.world.rainFrom(0, 0, -1);
        else base.world.set(0, 0, 0, "water");
        base.hotbar = Hotbar.of(Hotbar.parse("trident:riptide:" + level));
        base.tick(Inputs.none(0));
        Inputs go = walk ? Inputs.walk(0) : Inputs.sprint(0);
        double apex = 0;
        List<float[][]> tables = new ArrayList<>();
        List<Double> apexes = new ArrayList<>();
        for (float pitch : RIPTIDE_PITCHES) {
            PlayerSim c = base.copy();
            c.tick(Inputs.aim(0, 0, pitch));
            for (int t = 0; t < 10; t++) c.tick(Inputs.use(0, 0, pitch));
            if (c.failedUses > 0) return null;
            double z0 = c.z;
            List<double[]> path = new ArrayList<>(); // from the release tick on
            c.tick(Inputs.aim(0, 0, pitch));
            if (c.spinTicks == 0) return null;
            path.add(new double[]{c.y, c.z - z0});
            for (int t = 0; t < 160 && c.y > -2 && !(c.onGround && t > 0); t++) {
                c.tick(go);
                path.add(new double[]{c.y, c.z - z0});
            }
            tables.add(table(path));
            apexes.add(apexOf(path));
            apex = Math.max(apex, apexOf(path));
        }
        int n = (int) Math.floor(apex / STEP) + 1;
        float[] reach = new float[n], ticks = new float[n];
        for (int k = 0; k < tables.size(); k++) {
            float[][] tt = tables.get(k);
            for (int i = 0; i < tt[0].length; i++)
                if (tt[0][i] > reach[i]) {
                    reach[i] = Math.min(tt[0][i], GuideMap.MAX_REACH);
                    ticks[i] = tt[1][i];
                }
        }
        return new Kind(rain ? RAIN : WATER, apex, reach, ticks, RIPTIDE_PRE);
    }

    /** A player like {@code start} (its effects, food and rules) standing at (0.5, 0, 0.5) on a 3 × 3 stone floor. */
    private static PlayerSim standIn(PlayerSim start, MoveRules rules) {
        World w = new World().fill(-1, -1, -1, 1, -1, 1, "stone"); // its own: a riptide's stand-in adds water or rain
        PlayerSim c = new PlayerSim(w, 0.5, 0, 0.5, 0);
        c.rules = rules;
        c.speedEffect = start.speedEffect;
        c.speedTicks = start.speedTicks;
        c.slowness = start.slowness;
        c.slownessTicks = start.slownessTicks;
        c.jumpBoost = start.jumpBoost;
        c.jumpTicks = start.jumpTicks;
        c.slowFalling = start.slowFalling;
        c.slowFallingTicks = start.slowFallingTicks;
        c.levitation = start.levitation;
        c.levitationTicks = start.levitationTicks;
        c.food = start.food;
        return c;
    }

    /**
     * How far sideways (block middle to block middle) launch k carries you to a landing {@code up} blocks above where
     * it starts; -1 above its apex. Below the start it is taken as level: a jump goes further there anyway.
     */
    float reach(Kind k, double up) {
        if (up > k.apex()) return -1;
        return k.reach()[index(k, up)];
    }

    /** Ticks of launch k from the knock to a landing {@code up} blocks up (see {@link #reach}). */
    float ticks(Kind k, double up) {
        return k.ticks()[index(k, Math.min(up, k.apex()))];
    }

    /** The table entry for {@code up}: the next step up (the shorter reach), within the table. */
    private static int index(Kind k, double up) {
        int i = (int) Math.ceil(Math.max(0, up) / STEP - 1e-9);
        return Math.min(i, k.reach().length - 1);
    }
}
