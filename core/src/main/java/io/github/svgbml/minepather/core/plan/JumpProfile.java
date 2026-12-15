package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

/**
 * The jump and run numbers for a player's effects (split out of GuideMap). Without any they're the measured ones in
 * GuideMap; with jump boost, slow falling or levitation the jump arc is worked out tick by tick, and every distance
 * run or jumped grows with speed. That's on the generous side (in the air speed counts for less), which only means
 * the planner's search, which simulates the real thing, gets to try a little more. A player who can't sprint (6 food
 * or less, or sprinting turned off) has a travel table of its own, a walking jump run through the physics. Depth
 * Strider and Dolphin's Grace raise the swimming speed (simulated too), and Soul Speed the running and jumping off soul
 * sand and soul soil ({@link #soulK}, which the guide map applies only where it finds such a floor).
 */
final class JumpProfile {
    static final JumpProfile PLAIN = new JumpProfile(new Key(0, 0, false, 0, 0, false));
    private static final java.util.Map<Key, JumpProfile> MADE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * What the profile is made from: effect levels, slow falling, levitation with the ticks it has left (in tens, at
     * most the arc's length), whether the player walks (can't sprint), the Depth Strider level (at most 3, as the game
     * caps it), Dolphin's Grace, the Soul Speed level, the Swift Sneak level, and whether jumps beside a fence go
     * higher (MoveRules.fenceJump).
     */
    record Key(int jumpBoost, int speed, boolean slowFalling, int levitation, int levitationTicks, boolean walk,
               int depthStrider, boolean dolphin, int soulSpeed, int swiftSneak, boolean fenceJump) {
        Key(int jumpBoost, int speed, boolean slowFalling, int levitation, int levitationTicks, boolean walk) {
            this(jumpBoost, speed, slowFalling, levitation, levitationTicks, walk, 0, false, 0, 0, false);
        }
    }

    final Key key;
    final boolean plain;
    final double peak, k, maxSpeed;
    /** Horizontal speed in the air, blocks a tick, without speed: about 0.29 sprinting (see GuideMap.walkOff). */
    final double airSpeed;
    /**
     * Swimming speed in blocks a tick: {@link GuideMap#SWIM_SPEED} without Depth Strider or Dolphin's Grace, else the
     * fastest the physics settles at, walking or sprinting, on the floor of shallow water or afloat in deep water.
     */
    final double swimSpeed;
    /**
     * How much faster Soul Speed runs on soul sand and soul soil: the speed attribute with its bonus over the plain
     * 0.1 (1.20.1 LivingEntity.tryAddSoulSpeed, 0.03F * (1 + level * 0.35F)), 1.615 at level 3; 1 without it.
     */
    final double soulK;
    /**
     * Crawling speed in blocks a tick: {@link GuideMap#CRAWL_SPEED}, a walk at the sneak factor 0.3, raised by Swift
     * Sneak to 0.3 + 0.15 a level (PlayerSim.sneakFactor).
     */
    final double crawlSpeed;
    /** Walking: the travel after t ticks of a walking jump, from the physics; null for a sprinting player. */
    private final double[] walkTravel;
    final double[] arc = new double[400];
    /** The tick a jump comes back down to its take-off height. */
    final int land;

    static JumpProfile of(int jumpBoost, int speed) {
        return of(new Key(jumpBoost, Math.max(0, speed), false, 0, 0, false));
    }

    /** For this player's effects. */
    static JumpProfile of(PlayerSim p) {
        return of(p, false);
    }

    /**
     * Dolphin's Grace counts for the swimming speed only with this many ticks left, or for good: a guide that swims at
     * 0.49 a tick where the effect has run out sends the search out over the whole lake.
     */
    static final int DOLPHIN_TICKS = 200;

    /** For this player's effects and food; {@code noSprint}: sprinting is turned off (PlanSettings.allowSprint). */
    static JumpProfile of(PlayerSim p, boolean noSprint) {
        int lt = p.levitation == 0 ? 0 : p.levitationTicks < 0 ? 400 : Math.min(400, p.levitationTicks / 10 * 10);
        return of(new Key(p.jumpBoost, Math.max(0, p.speedEffect), p.slowFalling, lt == 0 ? 0 : p.levitation, lt,
                noSprint || p.food <= PlayerSim.SPRINT_FOOD, Math.max(0, Math.min(3, p.depthStrider)),
                p.dolphinsGrace && (p.dolphinsGraceTicks < 0 || p.dolphinsGraceTicks >= DOLPHIN_TICKS), Math.max(0, p.soulSpeed),
                Math.max(0, Math.min(5, p.swiftSneak)), p.rules.fenceJump()));
    }

    private static JumpProfile of(Key key) {
        if (key.equals(PLAIN.key)) return PLAIN;
        return MADE.computeIfAbsent(key, JumpProfile::new);
    }

    private JumpProfile(Key key) {
        this.key = key;
        plain = new Key(key.jumpBoost, key.speed, key.slowFalling, key.levitation, key.levitationTicks, key.walk)
                .equals(new Key(0, 0, false, 0, 0, false)) && !key.fenceJump;
        k = 1 + 0.2 * key.speed;
        swimSpeed = key.depthStrider == 0 && !key.dolphin ? GuideMap.SWIM_SPEED
                : swimming(key.depthStrider, key.dolphin, key.speed);
        soulK = key.soulSpeed == 0 ? 1 : (0.1F + 0.03F * (1.0F + key.soulSpeed * 0.35F)) / 0.1F;
        crawlSpeed = GuideMap.CRAWL_SPEED * Math.min(1.0, 0.3 + 0.15 * key.swiftSneak) / 0.3;
        if (key.walk) {
            walkTravel = walkingJump(arc.length);
            double fastest = 0;
            for (int t = 1; t < walkTravel.length; t++) fastest = Math.max(fastest, walkTravel[t] - walkTravel[t - 1]);
            airSpeed = walkTravel[walkTravel.length - 1] - walkTravel[walkTravel.length - 2];
            maxSpeed = fastest * k;
        } else {
            walkTravel = null;
            airSpeed = 0.29;
            maxSpeed = GuideMap.MAX_SPEED * k;
        }
        // with fence jumps on, every jump is taken as one beside a fence (0.05 more up): generous, as the class says,
        // since where a jump goes higher depends on the fences around it
        double y = 0, vy = 0.42 + 0.1 * key.jumpBoost + (key.fenceJump ? 0.05 : 0), top = 0;
        int l = 0;
        for (int t = 1; t < arc.length; t++) {
            y += vy;
            // levitation pulls up while it lasts (PlayerSim.travel), slow falling falls at an eighth of gravity
            if (t <= key.levitationTicks) vy = (vy + (0.05 * key.levitation - vy) * 0.2) * 0.98;
            else vy = (vy - (vy <= 0 && key.slowFalling ? 0.01 : 0.08)) * 0.98;
            arc[t] = y;
            top = Math.max(top, y);
            if (l == 0 && y < 0) l = t;
        }
        peak = top;
        land = l == 0 ? arc.length - 1 : l;
    }

    int jumpBoost() {
        return key.jumpBoost;
    }

    int speed() {
        return key.speed;
    }

    /**
     * Jump travel after t ticks: sprinting, the measured table past the 12th tick, in proportion before it; walking,
     * the physics' own.
     */
    double travel(int t) {
        if (walkTravel != null) return k * walkTravel[Math.min(t, walkTravel.length - 1)];
        return k * (t >= 12 ? GuideMap.TRAVEL[Math.min(t, GuideMap.TRAVEL.length - 1)] : GuideMap.TRAVEL[12] * t / 12);
    }

    /**
     * Horizontal travel after t ticks of a walking jump (no sprint) taken at the edge of a long floor at full walking
     * speed, falling on into the void: about 2.0 blocks by the 12th tick, about 0.218 a tick in the air after that.
     */
    static double[] walkingJump(int ticks) {
        World w = new World().fill(-1, -1, -80, 1, -1, -1, "stone");
        PlayerSim p = new PlayerSim(w, 0.5, 0, -70.5, 0);
        Inputs walk = Inputs.walk(0);
        for (int i = 0; i < 400; i++) { // the last tick still on the floor: one more would walk off it
            PlayerSim q = p.copy();
            q.tick(walk);
            if (!q.onGround) break;
            p = q;
        }
        double[] out = new double[ticks];
        double z0 = p.z;
        for (int t = 1; t < ticks; t++) {
            p.tick(t == 1 ? walk.withJump(true) : walk);
            out[t] = p.z - z0;
        }
        return out;
    }

    /**
     * The fastest swimming speed with these levels (blocks a tick): walking and sprinting along the floor of water 2
     * deep and afloat in water 40 deep, 300 ticks each, at least {@link GuideMap#SWIM_SPEED}.
     */
    static double swimming(int depthStrider, boolean dolphin, int speed) {
        double best = GuideMap.SWIM_SPEED;
        for (int deep : new int[]{2, 40})
            for (boolean sprint : new boolean[]{false, true}) {
                World w = new World().fill(-2, -1, -5, 2, -1, 200, "stone").fill(-2, 0, -5, 2, deep - 1, 200, "water");
                PlayerSim p = new PlayerSim(w, 0.5, deep == 2 ? 0 : 30, 0.5, 0);
                p.depthStrider = depthStrider;
                p.dolphinsGrace = dolphin;
                p.speedEffect = speed;
                Inputs in = sprint ? Inputs.sprint(0) : Inputs.walk(0);
                double z = p.z;
                for (int t = 0; t < 300; t++) {
                    z = p.z;
                    p.tick(in);
                }
                best = Math.max(best, p.z - z);
            }
        return best;
    }

    /** The tick a jump lands on a floor {@code up} blocks above take-off: the first tick past the top below it. */
    int landing(double up) {
        int t = 1;
        while (t < arc.length - 1 && (arc[t] >= up || arc[t] > arc[t - 1])) t++;
        return t;
    }

    double reach(double up) {
        if (up > peak) return 0;
        // a landing at or above take-off: scaled like the measured 5.3 blocks flat (travel 4.323 by tick 12)
        double scale = up >= 0 ? 3.7 / GuideMap.TRAVEL[12] : 1;
        return travel(landing(up)) * scale + 1.6;
    }
}
