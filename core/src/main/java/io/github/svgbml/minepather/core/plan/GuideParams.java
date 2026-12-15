package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.memory.RouteMemory;

import java.util.Set;

/**
 * What a guide map is made for, besides the blocks and the area: one record in place of a dozen constructor
 * overloads, and the key {@link GuideCache} compares to reuse a map.
 *
 * @param goal         where it leads
 * @param aim          the block that stands in for the goal (Goal.nearest of the player): where the ways out of the
 *                     area lead when none of the goal is inside it, and the straight line's end; the goal itself for a
 *                     block
 * @param maxDrop      the highest drop it may take (PlanSettings.maxSafeDrop)
 * @param deadEnds     steps it must not use (DeadEnds)
 * @param pf           the player's effects, which change how far and high they get ({@link JumpProfile#of})
 * @param coarse       a rough map of a larger area: when the goal lies outside this one, its edge cells are rated by
 *                     how far the rough map says the goal is from there, instead of by the straight line; or null
 * @param hardCost     ticks a unit of {@link Hardness} costs (PlanSettings.hardnessCost); 0 to judge by time alone
 * @param avoidHazards whether the body keeps out of hazards (PlanSettings.avoidHazards); off, they are floors like any
 * @param memory       the route memory of this world, or null: the remembered sections that lead toward the goal make
 *                     their blocks cheaper, so the search prefers a way that worked before
 * @param neos         whether a jump may go round the end of a wall (see GuideMap.pathClear)
 * @param airTurns     whether a jump may go round a corner
 * @param fireProof    whether the player's Fire Resistance lasts longer than the fire lava leaves (300 ticks), or
 *                     for good: then lava is water to the map, and fire no hazard (StandCells.Rules)
 * @param leatherBoots whether the player wears leather boots: then powder snow is a floor from above and a climb
 *                     (StandCells.Rules)
 * @param launches     the launches the player's items give ({@link Launches}: a wind charge thrown at the feet), or
 *                     null for none, as with every item flag off
 * @param bucketDrop   whether a water bucket can break any fall (PlanSettings.bucket and one in the hotbar): then a
 *                     drop of any height onto a full block's top counts (GuideMap.allowedDrop)
 * @param avoid        the avoid toggles as {@link Avoid#mask} bits: cells whose body would be in such a block are left
 *                     out (StandCells.Rules)
 */
record GuideParams(Goal goal, Goal.Block aim, double maxDrop, Set<DeadEnds.Step> deadEnds, JumpProfile pf, CoarseMap coarse,
                          double hardCost, boolean avoidHazards, RouteMemory memory, boolean neos, boolean airTurns,
                          boolean fireProof, boolean leatherBoots, Launches launches, boolean bucketDrop, int avoid) {

    GuideParams {
        deadEnds = Set.copyOf(deadEnds);
    }

    /** No effects, no rough map, time alone, hazards avoided, no memory, neos and turns allowed. */
    static GuideParams of(Goal goal, double maxDrop, Set<DeadEnds.Step> deadEnds) {
        return new GuideParams(goal, aim(goal), maxDrop, deadEnds, JumpProfile.PLAIN, null, 0, true, null, true, true, false, false, null, false, 0);
    }

    GuideParams withGoal(Goal g) {
        return new GuideParams(g, aim(g), maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, avoid);
    }

    /** A block goal's own block; null for another kind (the map then takes the nearest to its middle). */
    private static Goal.Block aim(Goal g) {
        return g instanceof Goal.Block b ? b : null;
    }

    GuideParams withProfile(JumpProfile p) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, p, coarse, hardCost, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, avoid);
    }

    /** For a player with these jump boost and speed levels. */
    GuideParams withEffects(int jumpBoost, int speed) {
        return withProfile(JumpProfile.of(jumpBoost, speed));
    }

    GuideParams withCoarse(CoarseMap c) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, c, hardCost, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, avoid);
    }

    GuideParams withHardCost(double h) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, h, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, avoid);
    }

    GuideParams withAvoidHazards(boolean a) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, hardCost, a, memory, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, avoid);
    }

    GuideParams withMemory(RouteMemory m) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, m, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, avoid);
    }

    GuideParams withTurns(boolean neos, boolean airTurns) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, avoid);
    }

    GuideParams withFireProof(boolean f) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, memory, neos, airTurns, f, leatherBoots, launches, bucketDrop, avoid);
    }

    GuideParams withLaunches(Launches l) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, l, bucketDrop, avoid);
    }

    GuideParams withBucketDrop(boolean b) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, launches, b, avoid);
    }

    GuideParams withAvoid(int a) {
        return new GuideParams(goal, aim, maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, memory, neos, airTurns, fireProof, leatherBoots, launches, bucketDrop, a);
    }

    /** What the stand cells are found for (StandCells.Rules). */
    StandCells.Rules rules() {
        return new StandCells.Rules(avoidHazards, fireProof, leatherBoots, avoid);
    }

    /**
     * The same key for a cache: equal fields, with the rough map, the profile, the memory and the launches compared by identity
     * (a new rough map is another map, even with the same goal).
     */
    boolean sameAs(GuideParams o) {
        return o != null && goal.equals(o.goal) && java.util.Objects.equals(aim, o.aim) && maxDrop == o.maxDrop
                && deadEnds.equals(o.deadEnds) && pf == o.pf
                && coarse == o.coarse && hardCost == o.hardCost && avoidHazards == o.avoidHazards && memory == o.memory
                && neos == o.neos && airTurns == o.airTurns && fireProof == o.fireProof
                && leatherBoots == o.leatherBoots && launches == o.launches && bucketDrop == o.bucketDrop && avoid == o.avoid;
    }
}
