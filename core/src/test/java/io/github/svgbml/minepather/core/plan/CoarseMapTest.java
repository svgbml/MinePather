package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoarseMapTest {
    /** Ground at y 0 (feet at 1) from x -30..30, z -10..40, with a 3-high wall at z 5 from x -40 to wallEnd. */
    static World wall(int wallEnd) {
        World w = new World().fill(-30, 0, -10, 30, 0, 40, "stone");
        w.fill(-40, 1, 5, wallEnd, 3, 5, "stone");
        return w;
    }

    static PlayerSim at(World w, double x, double y, double z) {
        return new PlayerSim(w, x, y, z, 0);
    }

    @Test
    void theRouteGoesRoundTheWallsEnd() {
        World w = wall(20);
        Goal.Block g = new Goal.Block(0, 1, 10);
        PlayerSim p = at(w, 0.5, 1, 0.5);
        CoarseMap c = new CoarseMap(w, w.bounds(), g, 3, p);
        double straight = 10, round = 2 * Math.hypot(20, 5);
        // in ticks at sprint speed: the way round, not the straight line through the wall
        assertTrue(c.dist(p) * GuideMap.MAX_SPEED >= round * 0.9, "dist " + c.dist(p));
        assertTrue(c.dist(p) * GuideMap.MAX_SPEED > straight * 3);
        List<double[]> route = c.route(p, 1000);
        assertFalse(route.isEmpty());
        assertTrue(route.stream().anyMatch(q -> q[0] > 20), "the route passes the wall's end at x 20");
        double[] last = route.get(route.size() - 1);
        assertEquals(0, last[0], 1);
        assertEquals(10, last[2], 1);
        assertTrue(c.reachesGoal(p));
    }

    @Test
    void aGoalThatCantBeReachedIsApproachedNotLeftForAnEdge() {
        // a roof 8 up on a pillar, in the middle of ground going on past the rough map on every side
        World w = new World().fill(-100, 0, -100, 100, 0, 100, "stone");
        w.fill(0, 1, 20, 1, 8, 21, "stone");
        Goal.Block g = new Goal.Block(0, 9, 20);
        PlayerSim p = at(w, 0.5, 1, 0.5);
        CoarseMap c = new CoarseMap(w, new int[]{-60, -64, -60, 60, 319, 60}, w.bounds(), g, 3, p);
        assertFalse(c.reachesGoal(p));
        assertTrue(c.approaches());
        List<double[]> route = c.route(p, 1000);
        assertFalse(route.isEmpty());
        for (double[] q : route) assertTrue(Math.abs(q[0]) < 10 && q[2] > -5 && q[2] < 30, "off toward an edge at " + q[0] + " " + q[2]);
        double[] last = route.get(route.size() - 1);
        assertTrue(Math.hypot(last[0] - 0.5, last[2] - 20.5) < 3, "ends by the pillar, not at " + last[0] + " " + last[2]);
    }

    @Test
    void noWayWhenTheWallSpansTheGround() {
        World w = wall(40);
        PlayerSim p = at(w, 0.5, 1, 0.5);
        CoarseMap c = new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 10), 3, p);
        assertFalse(c.reachesGoal(p));
    }

    /** The wall across the whole ground, with a 1 wide, 2 high gap at x 0 holding the given lower and upper block. */
    static World gap(String lower, String upper) {
        World w = wall(40);
        w.set(0, 1, 5, lower);
        w.set(0, 2, 5, upper);
        return w;
    }

    static World door(String facing, boolean open) {
        String s = "oak_door[facing=" + facing + ",hinge=left,open=" + open + ",half=";
        return gap(s + "lower]", s + "upper]");
    }

    @Test
    void aClosedDoorIsAWallButItsBlockIsRoomToStandIn() {
        // facing north: the closed panel lies along the door block's south side, so the door block is reached from the north
        World w = door("north", false);
        PlayerSim p = at(w, 0.5, 1, 0.5);
        assertFalse(new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 10), 3, p).reachesGoal(p));
        assertTrue(new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 5), 3, p).reachesGoal(p));
        // from the far side the panel is in the way
        PlayerSim q = at(w, 0.5, 1, 10.5);
        assertFalse(new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 5), 3, q).reachesGoal(q));
    }

    @Test
    void anOpenDoorLetsThrough() {
        World w = door("north", true);
        PlayerSim p = at(w, 0.5, 1, 0.5);
        assertTrue(new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 10), 3, p).reachesGoal(p));
    }

    @Test
    void anOpenTrapdoorBlocksOnlyAcrossIt() {
        for (String facing : new String[] {"north", "south", "east", "west"}) {
            World w = gap("oak_trapdoor[facing=" + facing + ",half=bottom,open=true]", "air");
            PlayerSim p = at(w, 0.5, 1, 0.5);
            boolean along = facing.equals("east") || facing.equals("west");
            assertEquals(along, new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 10), 3, p).reachesGoal(p), facing);
        }
    }

    @Test
    void aDiagonalStepDoesNotSlipThroughAOneThickWall() {
        // a wall running diagonally, one block thick: every diagonal step across has both side columns blocked
        World w = new World().fill(-20, 0, -20, 20, 0, 20, "stone");
        for (int i = -20; i <= 20; i++) w.fill(i, 1, -i, i, 3, -i, "stone");
        PlayerSim p = at(w, -3.5, 1, -3.5);
        CoarseMap c = new CoarseMap(w, w.bounds(), new Goal.Block(3, 1, 3), 3, p);
        assertFalse(c.reachesGoal(p));
    }

    @Test
    void jumpsAGapButNotAFarOne() {
        World w = new World().fill(-5, 0, -5, 5, 0, 0, "stone");
        w.fill(-5, 0, 4, 5, 0, 10, "stone");   // a 3-block gap
        w.fill(-5, 0, 18, 5, 0, 24, "stone");  // a 7-block gap after it
        PlayerSim p = at(w, 0.5, 1, -2.5);
        assertTrue(new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 8), 3, p).reachesGoal(p));
        assertFalse(new CoarseMap(w, w.bounds(), new Goal.Block(0, 1, 20), 3, p).reachesGoal(p));
    }

    @Test
    void aGoalOutsideTheRegionIsRatedThroughTheSideFacingIt() {
        // region z -10..20; the goal at z 100 lies past its north side
        World w = wall(20);
        int[] region = {-30, -2, -10, 30, 10, 20};
        PlayerSim p = at(w, 0.5, 1, 0.5);
        CoarseMap c = new CoarseMap(w, region, new Goal.Block(0, 1, 100), 3, p);
        List<double[]> route = c.route(p, 1000);
        assertFalse(route.isEmpty());
        assertEquals(20, route.get(route.size() - 1)[2], 0.5, "ends on the north edge");
    }

    @Test
    void theBoxFollowsTheRoute() {
        World w = wall(20);
        int[] mb = w.bounds();
        PlayerSim p = at(w, 0.5, 1, 0.5);
        Goal.Block g = new Goal.Block(0, 1, 10);
        CoarseMap c = new CoarseMap(w, mb, g, 3, p);
        int[] box = PlanArea.box(mb, p, g, 8, c);
        assertTrue(box[3] >= 21, "reaches past the wall's end: " + java.util.Arrays.toString(box));
        assertTrue(box[0] >= -5, "not round the other way: " + java.util.Arrays.toString(box));
        assertTrue(box[2] <= 0 && box[5] >= 10);
        // with no rough map: the old box around player and goal
        assertArrayEquals(PlanArea.around(mb, p, g, 8), PlanArea.box(mb, p, g, 8, null));
    }

    @Test
    void aGoalTheRoughMapCannotReachKeepsTheBoxAroundPlayerAndGoal() {
        World w = wall(40);
        int[] mb = w.bounds();
        PlayerSim p = at(w, 0.5, 1, 0.5);
        Goal.Block g = new Goal.Block(0, 1, 10);
        CoarseMap c = new CoarseMap(w, mb, g, 3, p);
        int[] box = PlanArea.box(mb, p, g, 8, c), around = PlanArea.around(mb, p, g, 8);
        for (int k = 0; k < 3; k++) {
            assertTrue(box[k] <= around[k]);
            assertTrue(box[k + 3] >= around[k + 3]);
        }
    }

    /** A room with a roof (a hole in it, or none), on ground going on round it; the goal inside, the player on the roof. */
    static World roofedRoom(boolean hole) {
        World w = new World().fill(-20, 0, -20, 20, 0, 20, "stone");
        w.fill(-4, 1, -4, 4, 4, 4, "stone");    // walls and roof: the room is 1..3 high inside, the roof's top at 5
        w.fill(-3, 1, -3, 3, 3, 3, "air");
        if (hole) w.set(0, 4, 0, "air");
        return w;
    }

    @Test
    void noFallThroughARoof() {
        Goal.Block g = new Goal.Block(2, 1, 2);
        World shut = roofedRoom(false), open = roofedRoom(true);
        PlayerSim p = at(shut, -2.5, 5, -2.5);
        assertFalse(new CoarseMap(shut, shut.bounds(), g, 10, p).reachesGoal(p));
        p.world = open;
        assertTrue(new CoarseMap(open, open.bounds(), g, 10, p).reachesGoal(p), "in through the hole");
    }

    @Test
    void noWayOutThoughtOfForAPlayerHighInTheAir() {
        // in the air over open ground (no floor within 2.5 under the feet): not cut off, just not on the map
        World w = new World().fill(-20, 0, -20, 20, 0, 20, "stone");
        PlayerSim p = at(w, 0.5, 8, 0.5);
        CoarseMap c = new CoarseMap(w, w.bounds(), new Goal.Block(5, 1, 5), 3, p);
        assertFalse(c.viaEdges());
        assertTrue(c.reachesGoal(at(w, 0.5, 1, 0.5)));
    }

    @Test
    void theTopOfALadderIsNoFloor() {
        // a ladder up the side of a 3-high wall: you climb its thin top, you don't stand on it
        World w = new World().fill(-5, 0, -5, 5, 0, 5, "stone");
        w.fill(-5, 1, 1, 5, 3, 5, "stone");
        w.fill(0, 1, 0, 0, 3, 0, "ladder[facing=north]");
        PlayerSim p = at(w, 0.5, 4, 0.5);
        CoarseMap c = new CoarseMap(w, w.bounds(), new Goal.Block(0, 4, 3), 3, p);
        List<double[]> route = c.route(p, 1000);
        assertFalse(route.isEmpty());
        assertEquals(3, route.get(0)[1], 1e-6, "on the ladder's top block, not on it");
        assertTrue(c.reachesGoal(p));
    }

    @Test
    void jumpBoostReachesHigherSteps() {
        // a terrace two blocks up: out of a plain jump's reach, in Jump Boost II's
        World w = new World().fill(-10, 0, -10, 10, 0, 10, "stone");
        w.fill(3, 1, -10, 10, 2, 10, "stone");
        Goal.Block g = new Goal.Block(6, 3, 0);
        PlayerSim p = at(w, 0.5, 1, 0.5);
        assertFalse(new CoarseMap(w, w.bounds(), g, 3, p).reachesGoal(p));
        p.jumpBoost = 2;
        assertTrue(new CoarseMap(w, w.bounds(), g, 3, p).reachesGoal(p));
    }
}
