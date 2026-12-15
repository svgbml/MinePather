package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The version switches of {@link MoveRules}, each on a case where the versions' own code gives different answers. */
class MoveRulesTest {
    @Test
    void versionNumbers() {
        assertEquals(1605, MoveRules.number("1.16.5"));
        assertEquals(2000, MoveRules.number("1.20"));
        assertEquals(2111, MoveRules.number("1.21.11"));
        assertEquals(9999, MoveRules.number("26.1"));
    }

    /** Falling beside a 1-block ledge: 1.20.1 steps up from where the tick began, 1.21 only from the floor it lands on. */
    @Test
    void stepUpWhileLanding() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone").fill(1, 0, -3, 3, 0, 3, "stone");
        assertEquals(1.0, landBesideLedge(w, "1.20.1"), 1e-6); // lifted 0.6F, snapped down to within 1e-7
        assertEquals(1.0, landBesideLedge(w, "1.20.6"), 1e-6);
        assertEquals(0.0, landBesideLedge(w, "1.21.1"), 1e-9);
        assertEquals(0.0, landBesideLedge(w, "1.21.11"), 1e-9);
    }

    private static double landBesideLedge(World w, String version) {
        return landBesideLedge(w, MoveRules.of(version));
    }

    private static double landBesideLedge(World w, MoveRules rules) {
        PlayerSim p = sim(rules, w, 0.69, 0.4, 0.5);
        p.vx = 0.2;
        p.vy = -0.45;
        p.tick(Inputs.none(0));
        return p.y;
    }

    /** Before 1.20 friction comes from the block under the centre: over the edge of ice, that's air. */
    @Test
    void frictionBlockAtAnEdge() {
        World w = new World().set(0, -1, 0, "ice");
        PlayerSim now = new PlayerSim(w, 1.2, 0, 0.5, 0);
        assertArrayEquals(new int[]{0, -1, 0}, now.onPos(PlayerSim.OFF_MOVEMENT));
        MoveRules.current = MoveRules.of("1.19.4");
        try {
            PlayerSim old = new PlayerSim(w, 1.2, 0, 0.5, 0);
            assertArrayEquals(new int[]{1, -1, 0}, old.onPos(PlayerSim.OFF_MOVEMENT));
        } finally {
            MoveRules.current = MoveRules.of("1.20.1");
        }
    }

    /** 1.21.5+ maps the keys onto a square: straight keys come out as before, diagonals a hair shorter. */
    @Test
    void squaredInput() {
        assertEquals(0.98F, PlayerSim.squareInput(0, 1, false, false)[1]);
        assertEquals(1F * 0.3F * 0.98F, PlayerSim.squareInput(0, 1, true, false)[1]);
        assertEquals(0.7071067094802856, (double) PlayerSim.squareInput(1, 1, false, false)[0]);
        assertEquals(0F, PlayerSim.squareInput(0, 0, false, false)[0]);
    }

    /** 1.21.11's sine by double angle agrees with the float one at right angles. */
    @Test
    void doubleSine() {
        float r = 90 * Mth.DEG;
        assertEquals(Mth.sin(r), Mth.sin((double) r), 1e-4);
        assertEquals(Mth.cos(r), Mth.cos((double) r), 1e-4);
    }

    // --- one case per switch, named after it: the version's own rules give the outcome asserted, and the same case
    // with only that switch turned the other way gives another, so each test fails if its switch stops mattering ---

    /** Every switch in MoveRules has a test of its own name here. */
    @Test
    void everySwitchHasATest() throws NoSuchMethodException {
        int n = 0;
        for (Field f : MoveRules.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getName().equals("version")) continue;
            Method m = MoveRulesTest.class.getDeclaredMethod(f.getName());
            assertNotNull(m.getAnnotation(Test.class), f.getName());
            n++;
        }
        assertEquals(37, n);
    }

    /**
     * The versions built between two others take their neighbours' rules: 1.20.2 is 1.20.1 (its movement code is the
     * same), and 1.21.3 is 1.21.2 (the same code) and 1.21.4, except for the two switches 1.21.4 alone has.
     */
    @Test
    void inBetweenVersionsTakeTheirNeighbours() throws IllegalAccessException {
        List<String> only1214 = List.of("slowStopsSprint", "clientNoFall");
        MoveRules v1201 = MoveRules.of("1.20.1"), v1202 = MoveRules.of("1.20.2");
        MoveRules v1211 = MoveRules.of("1.21.1"), v1212 = MoveRules.of("1.21.2"), v1213 = MoveRules.of("1.21.3"),
                v1214 = MoveRules.of("1.21.4");
        for (Field f : MoveRules.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getName().equals("version")) continue;
            f.setAccessible(true);
            String n = f.getName();
            assertEquals(f.get(v1201), f.get(v1202), n + " 1.20.2");
            assertEquals(f.get(v1212), f.get(v1213), n + " 1.21.3 / 1.21.2");
            if (only1214.contains(n)) {
                assertEquals(f.get(v1211), f.get(v1213), n + " 1.21.3 / 1.21.1");
                assertNotEquals(f.get(v1214), f.get(v1213), n + " 1.21.3 / 1.21.4");
            } else {
                assertEquals(f.get(v1214), f.get(v1213), n + " 1.21.3 / 1.21.4");
            }
        }
    }

    /** The rules of {@code version} with the one switch {@code name} turned the other way. */
    static MoveRules flipped(String version, String name) {
        MoveRules r = MoveRules.of(version);
        try {
            Field f = MoveRules.class.getDeclaredField(name);
            f.setAccessible(true);
            if (f.getType() == boolean.class) f.setBoolean(r, !f.getBoolean(r));
            else if (f.getType() == float.class) f.setFloat(r, f.getFloat(r) == 0.025999999F ? 0.02F + 0.006F : 0.025999999F);
            else f.setDouble(r, f.getDouble(r) == 0.001 ? 1.0E-7 : 0.001);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return r;
    }

    /**
     * Runs a case with the rules of {@code version}, then again with switch {@code name} flipped, and fails if both
     * come out the same. Returns the first outcome.
     */
    static <T> T flipMatters(String version, String name, Function<MoveRules, T> scenario) {
        T real = scenario.apply(MoveRules.of(version));
        T other = scenario.apply(flipped(version, name));
        assertNotEquals(real, other, name + " flipped changes nothing");
        return real;
    }

    /** A player made under {@code rules} (the constructor reads them too: supporting block, eye in water). */
    static PlayerSim sim(MoveRules rules, World w, double x, double y, double z) {
        MoveRules was = MoveRules.current;
        MoveRules.current = rules;
        try {
            return new PlayerSim(w, x, y, z, 0);
        } finally {
            MoveRules.current = was;
        }
    }

    static World floor() {
        return new World().fill(-3, -1, -3, 3, -1, 3, "stone");
    }

    /** A floor that ends at x = 1: a player at x = 1.25 stands on its east edge. */
    static World ledge() {
        return new World().fill(-3, -1, -3, 0, -1, 3, "stone");
    }

    /** Sliding west over the edge of ice, the centre over air: 1.20+ takes ice's friction, before that air's 0.6. */
    @Test
    void supportingBlock() {
        World w = new World().set(0, -1, 0, "ice");
        double vx = flipMatters("1.20.1", "supportingBlock", r -> {
            PlayerSim p = sim(r, w, 1.2, 0, 0.5);
            p.vx = -0.05;
            p.tick(Inputs.none(0));
            return p.vx;
        });
        assertEquals(-0.05 * 0.98F * 0.91F, vx, 1e-9);
    }

    /** Starting a sprint in the air: from 1.19.4 it speeds you up that very tick, before only from the next. */
    @Test
    void airSpeedLags() {
        double vz = flipMatters("1.20.1", "airSpeedLags", r -> {
            PlayerSim p = sim(r, new World(), 0.5, 10, 0.5);
            p.tick(Inputs.sprint(0));
            assertTrue(p.sprinting);
            return p.vz;
        });
        assertEquals(0.98 * 0.026 * 0.91, vz, 1e-6);
    }

    /** Sprinting in the air on 1.19.2: 0.02F + 0.006F, one float step off the 0.025999999F of other versions. */
    @Test
    void sprintAirSpeed() {
        double vz = flipMatters("1.19.2", "sprintAirSpeed", r -> {
            PlayerSim p = sim(r, new World(), 0.5, 10, 0.5);
            p.sprinting = p.airSprint = true;
            p.tick(Inputs.sprint(0));
            return p.vz;
        });
        assertEquals(0.98 * 0.026 * 0.91, vz, 1e-6);
    }

    /** Sprinting along a wall, turned 5 degrees into it: 1.18+ keeps the sprint (a minor hit), 1.17 stops it. */
    @Test
    void anyHitStopsSprint() {
        World w = new World().fill(-3, -1, -5, 3, -1, 5, "stone").fill(1, 0, -5, 1, 2, 5, "stone");
        boolean sprinting = flipMatters("1.20.1", "anyHitStopsSprint", r -> {
            PlayerSim p = sim(r, w, 0.7, 0, 2.5);
            p.sprinting = true;
            for (int i = 0; i < 2; i++) p.tick(Inputs.sprint(185));
            assertTrue(p.horizontalCollision && p.minorCollision);
            return p.sprinting;
        });
        assertTrue(sprinting);
    }

    /** Sliding into a corner: 1.18+ stops both ways, 1.17 keeps the x velocity when z is stopped too. */
    @Test
    void oldWallStop() {
        World w = floor().fill(1, 0, -3, 1, 2, 3, "stone").fill(-3, 0, 1, 3, 2, 1, "stone");
        double vx = flipMatters("1.20.1", "oldWallStop", r -> {
            PlayerSim p = sim(r, w, 0.7, 0, 0.7);
            p.vx = p.vz = 0.2;
            p.tick(Inputs.none(0));
            return p.vx;
        });
        assertEquals(0, vx);
    }

    /** Falling 8 ticks: summed in float (1.18+) and in double (1.17), the fall distance parts in the last bit. */
    @Test
    void fallInDouble() {
        float fd = flipMatters("1.20.1", "fallInDouble", r -> {
            PlayerSim p = sim(r, new World(), 0.5, 100, 0.5);
            for (int i = 0; i < 8; i++) p.tick(Inputs.none(0));
            return p.fallDistance;
        });
        assertEquals(2.1095526F, fd);
        assertEquals(100 - fallenTo(8), fd, 1e-5);
    }

    /** Height after {@code ticks} of falling from rest at 0. */
    private static double fallenTo(int ticks) {
        double y = 0, vy = 0;
        for (int i = 0; i < ticks; i++) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
        }
        return 100 + y;
    }

    /** Jumping off an edge while sneaking: 1.19+ lets the rising jump go over, 1.18 holds you at the edge. */
    @Test
    void backOffRising() {
        double x = flipMatters("1.20.1", "backOffRising", r -> {
            PlayerSim p = sim(r, ledge(), 1.25, 0, 0.5);
            p.vx = 0.1;
            p.tick(Inputs.none(-90).withSneak(true).withJump(true));
            return p.x;
        });
        assertEquals(1.35, x, 1e-9);
    }

    /** Touching a cobweb by 0.0005: 1.19.4+ counts that as inside (stuck), before only past 0.001. */
    @Test
    void insideInset() {
        World w = new World().fill(1, 5, 0, 1, 6, 0, "cobweb");
        double y = flipMatters("1.20.1", "insideInset", r -> {
            PlayerSim p = sim(r, w, 0.7005, 5, 0.5);
            for (int i = 0; i < 2; i++) p.tick(Inputs.none(0));
            return p.y;
        });
        assertEquals(5 - 0.08 * 0.98F * 0.05F, y, 1e-6);
    }

    /** Jump boost I on 1.19.4 adds 0.1F to 0.42F in double; 1.20 adds them in float. */
    @Test
    void jumpBoostDouble() {
        double y = flipMatters("1.19.4", "jumpBoostDouble", r -> {
            PlayerSim p = sim(r, floor(), 0.5, 0, 0.5);
            p.jumpBoost = 1;
            p.tick(Inputs.none(0).withJump(true));
            return p.y;
        });
        assertEquals((double) 0.42F + (double) 0.1F, y, 0);
    }

    /**
     * Sneaking fast over an edge towards a block at head height: 1.20.5+ looks under the feet only and holds you,
     * before that the whole body moved down hits the block, counts as ground and lets you go up to it.
     */
    @Test
    void feetProbe() {
        World w = ledge().set(2, 1, 0, "stone");
        double x = flipMatters("1.20.6", "feetProbe", r -> {
            PlayerSim p = sim(r, w, 1.25, 0, 0.5);
            p.vx = 0.5;
            p.tick(Inputs.none(-90).withSneak(true));
            return p.x;
        });
        assertEquals(1.3, x, 1e-9); // held with the body's edge on the floor's
    }

    /** A sprint jump at 30 degrees: 1.20.5+ adds the push in double, before in float. */
    @Test
    void sprintBoostDouble() {
        double x = flipMatters("1.20.6", "sprintBoostDouble", r -> {
            PlayerSim p = sim(r, floor(), 0.5, 0, 0.5);
            p.sprinting = true;
            p.tick(Inputs.sprint(30).withJump(true));
            return p.x;
        });
        // the push (0.1 west) and a tick of sprint on the ground (0.13 * 0.98 * 0.5 west)
        assertEquals(0.5 - 0.1 - 0.13 * 0.98 * 0.5, x, 1e-3);
    }

    /** Water up to 1.556 over the feet: under water for 1.20.4 (eye 1.62 less 0.111), not for 1.20.5+ (eye 1.62). */
    @Test
    void eyeNoOffset() {
        World w = floor().set(0, 0, 0, "water").set(0, 1, 0, "water[level=3]");
        boolean under = flipMatters("1.20.6", "eyeNoOffset", r -> {
            PlayerSim p = sim(r, w, 0.5, 0, 0.5);
            p.tick(Inputs.none(0));
            assertTrue(p.inWater);
            return p.underWater;
        });
        assertFalse(under);
    }

    /** Falling beside a 1-block ledge (as in stepUpWhileLanding): 1.21+ doesn't step up while landing. */
    @Test
    void newStepUp() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone").fill(1, 0, -3, 3, 0, 3, "stone");
        double y = flipMatters("1.21.1", "newStepUp", r -> landBesideLedge(w, r));
        assertEquals(0.0, y, 1e-9);
    }

    /**
     * Blinded while sprinting: 1.21.4 stops the sprint at once, other versions (1.21.2 and 1.21.3 too) only refuse to
     * start one.
     */
    @Test
    void slowStopsSprint() {
        assertFalse(flipMatters("1.21.4", "slowStopsSprint", MoveRulesTest::blindSprint));
        assertTrue(blindSprint(MoveRules.of("1.21.3")));
        assertTrue(blindSprint(MoveRules.of("1.21.5")));
    }

    private static boolean blindSprint(MoveRules r) {
        PlayerSim p = sim(r, floor(), 0.5, 0, 0.5);
        p.sprinting = true;
        p.blind = true;
        p.tick(Inputs.sprint(0));
        return p.sprinting;
    }

    /**
     * Sneaking just above the floor's edge after a short fall: 1.21.4 counts no fall distance, so the edge test reaches
     * the floor and holds you; elsewhere (1.21.2 and 1.21.3 too) the fall so far shortens it and you go over.
     */
    @Test
    void clientNoFall() {
        double x = flipMatters("1.21.4", "clientNoFall", MoveRulesTest::sneakAfterFall);
        assertEquals(1.3, x, 1e-9); // held with the body's edge on the floor's
        assertNotEquals(1.3, sneakAfterFall(MoveRules.of("1.21.3")), 1e-9);
    }

    private static double sneakAfterFall(MoveRules r) {
        PlayerSim p = sim(r, ledge(), 1.25, 0.3, 0.5);
        p.fallDistance = 0.5F;
        p.vy = -0.05;
        p.vx = 0.1;
        p.tick(Inputs.none(-90).withSneak(true));
        return p.x;
    }

    /** Sneaking onto slime from 10 blocks: no damage on 1.21.2+, full damage before. */
    @Test
    void slimeNoDamage() {
        World w = floor().set(0, -1, 0, "slime_block");
        int damage = flipMatters("1.21.4", "slimeNoDamage", r -> {
            PlayerSim p = sim(r, w, 0.5, 10, 0.5);
            for (int i = 0; i < 40; i++) p.tick(Inputs.none(0).withSneak(true));
            assertTrue(p.lastFallDistance > 9);
            return p.totalFallDamage;
        });
        assertEquals(0, damage);
    }

    /** Walking on slime: 1.21.2+ slows you by the vertical speed after gravity, before by the one before it. */
    @Test
    void effectsAfterTravel() {
        World w = new World().fill(-3, -1, -3, 3, -1, 20, "slime_block");
        double z = flipMatters("1.21.4", "effectsAfterTravel", r -> {
            PlayerSim p = sim(r, w, 0.5, 0, 0.5);
            for (int i = 0; i < 10; i++) p.tick(Inputs.walk(0));
            return p.z;
        });
        assertTrue(z > 0.5 && z < 2, "z " + z);
    }

    /**
     * Slow falling, rising into a ceiling: the bump stops you, and 1.21.2+ sees that and takes the slow gravity;
     * before, the speed before the move (rising) picks the full one.
     */
    @Test
    void gravityAfterMove() {
        World w = new World().set(0, 7, 0, "stone");
        double vy = flipMatters("1.21.4", "gravityAfterMove", r -> {
            PlayerSim p = sim(r, w, 0.5, 5, 0.5);
            p.slowFalling = true;
            p.vy = 0.3;
            p.tick(Inputs.none(0));
            assertEquals(5.2, p.y, 1e-6);
            return p.vy;
        });
        assertEquals(-0.01 * 0.98F, vy, 1e-9);
    }

    /** Rising at 0.005 a tick in a cobweb, a move of 0.00025: 1.21.2+ makes it, before it is dropped as too small. */
    @Test
    void tinyMoves() {
        double y = flipMatters("1.21.4", "tinyMoves", r -> {
            PlayerSim p = sim(r, new World(), 0.5, 5, 0.5);
            p.stuck = new double[]{0.25, 0.05F, 0.25};
            p.vy = 0.005;
            p.tick(Inputs.none(0));
            return p.y;
        });
        assertEquals(5 + 0.005 * 0.05F, y, 1e-12);
    }

    /**
     * Depth Strider II walking on the floor of water: 1.21+ reads the water_movement_efficiency attribute (0.33333334
     * a level, halved off the floor, no division by 3), before it the level over 3. The same speeds, other float
     * rounding (the push comes out a float step apart).
     */
    @Test
    void waterEfficiencyAttribute() {
        World w = new World().fill(-3, -1, -3, 3, -1, 60, "stone").fill(-3, 0, -3, 3, 2, 60, "water");
        double z = flipMatters("1.21.1", "waterEfficiencyAttribute", r -> {
            PlayerSim p = sim(r, w, 0.5, 0, 0.5);
            p.depthStrider = 2;
            for (int i = 0; i < 40; i++) p.tick(Inputs.walk(0));
            return p.z;
        });
        PlayerSim old = sim(MoveRules.of("1.20.1"), w, 0.5, 0, 0.5);
        old.depthStrider = 2;
        for (int i = 0; i < 40; i++) old.tick(Inputs.walk(0));
        assertEquals(old.z, z, 1e-6);
    }

    /** A fall of 4.5 blocks: 1.21.5+ counts the landing tick and rounds down, 1 half-heart; before it rounds up, 2. */
    @Test
    void newFallDamage() {
        int damage = flipMatters("1.21.5", "newFallDamage", r -> {
            PlayerSim p = sim(r, floor(), 0.5, 4.5, 0.5);
            for (int i = 0; i < 40; i++) p.tick(Inputs.none(0));
            return p.totalFallDamage;
        });
        assertEquals(1, damage);
    }

    /**
     * A sign over the top of a soul sand column: before 1.21.5 the top block launches only with air above it
     * (BubbleColumnBlock.entityInside: isAir), so under the sign it lifts like any other and the body stays in the
     * water; 1.21.5+ asks for an empty collision shape and no fluid, which a sign is, and throws you out.
     */
    @Test
    void bubbleTopOpen() {
        World w = new World().fill(-1, -1, -1, 1, 5, 1, "glass").set(0, -1, 0, "soul_sand")
                .fill(0, 0, 0, 0, 5, 0, "bubble_column[drag=false]").set(0, 6, 0, "oak_sign");
        double high = flipMatters("1.21.5", "bubbleTopOpen", r -> {
            PlayerSim p = sim(r, w, 0.5, 1, 0.5);
            double h = p.y;
            for (int i = 0; i < 30; i++) {
                p.tick(Inputs.none(0));
                h = Math.max(h, p.y);
            }
            return h;
        });
        assertTrue(high > 5.5, "rose to " + high);
    }

    /**
     * Leather boots, jumping under a block of powder snow: before 1.21.5 the climb asks for powder snow at the feet,
     * so the jump goes on as any jump; 1.21.5+ asks whether the box was in powder snow (wasInPowderSnow, set when the
     * head went into it the tick before), and the second tick already climbs at 0.2.
     */
    @Test
    void powderClimbInBox() {
        World w = floor().set(0, 1, 0, "powder_snow");
        double vy = flipMatters("1.21.5", "powderClimbInBox", r -> {
            PlayerSim p = sim(r, w, 0.5, 0, 0.5);
            p.leatherBoots = true;
            for (int i = 0; i < 2; i++) p.tick(Inputs.none(0).withJump(true));
            return p.vy;
        });
        assertEquals((0.2 - 0.08) * (double) 0.98F, vy, 1e-9);
    }

    /** Drifting at 0.002 east and 0.005 south: 1.21.5+ keeps both (the speed is over 0.003), before x stops alone. */
    @Test
    void jointCutoff() {
        double x = flipMatters("1.21.5", "jointCutoff", r -> {
            PlayerSim p = sim(r, new World(), 0.5, 5, 0.5);
            p.vx = 0.002;
            p.vz = 0.005;
            p.tick(Inputs.none(0));
            return p.x;
        });
        assertEquals(0.502, x, 1e-12);
    }

    /** Walking forward and left: 1.21.5+ makes a float unit vector of the keys, before a double one. */
    @Test
    void newInput() {
        List<Double> at = flipMatters("1.21.5", "newInput", r -> {
            PlayerSim p = sim(r, floor(), 0.5, 0, 0.5);
            p.tick(Inputs.walk(0).withStrafe(true, false));
            return List.of(p.x, p.z);
        });
        assertEquals(at.get(0) - 0.5, at.get(1) - 0.5, 1e-7); // 45 degrees
    }

    /**
     * Sneaking 0.600005 above a floor's edge: the 1.21.5+ probe goes 0.6 + 1e-7 deep, misses the floor and lets you go;
     * 1.20.5 to 1.21.4 reach 1e-5 further, find it, and hold you.
     */
    @Test
    void probeInset() {
        double x = flipMatters("1.21.5", "probeInset", r -> {
            PlayerSim p = sim(r, ledge(), 1.25, 0.600005, 0.5);
            p.vx = 0.1;
            p.tick(Inputs.none(-90).withSneak(true));
            return p.x;
        });
        assertEquals(1.35, x, 1e-9);
    }

    /** Walking at 337.5 degrees, where the float and the double sine tables give different values. */
    @Test
    void sinDouble() {
        double x = flipMatters("1.21.11", "sinDouble", r -> {
            PlayerSim p = sim(r, floor(), 0.5, 0, 0.5);
            p.tick(Inputs.walk(337.5F));
            return p.x;
        });
        assertTrue(x > 0.5, "x " + x);
    }
    /** A glider under {@code rules} at (x, y, z), looking along yaw 0 and {@code pitch}. */
    static PlayerSim glider(MoveRules rules, World w, double x, double y, double z, float pitch) {
        PlayerSim p = sim(rules, w, x, y, z);
        p.elytra = true;
        p.fallFlying = true;
        p.pose = PlayerSim.Pose.FALL_FLYING;
        p.pitch = pitch;
        p.vy = 0;
        p.vz = 0.5;
        return p;
    }

    /** Gliding at pitch 37: 1.16.5 and 1.17 work the lift out in float, from 1.18 in double. */
    @Test
    void floatGlideLift() {
        double vy = flipMatters("1.16.5", "floatGlideLift", r -> {
            PlayerSim p = glider(r, new World(), 0.5, 100, 0.5, 37);
            for (int t = 0; t < 3; t++) p.tick(Inputs.none(0).withPitch(37));
            return p.vy;
        });
        assertTrue(vy < 0, "vy " + vy);
    }

    /** Gliding into a ladder's block: from 1.21.5 the glide stops there and you move as in the air. */
    @Test
    void climbStopsGlide() {
        World w = new World().fill(0, 0, 0, 0, 20, 0, "ladder[facing=south]");
        List<Object> at = flipMatters("1.21.5", "climbStopsGlide", r -> {
            PlayerSim p = glider(r, w, 0.5, 10, 0.5, 20);
            p.tick(Inputs.none(0).withPitch(20));
            return List.of(p.fallFlying, p.y, p.z);
        });
        assertEquals(false, at.get(0));
    }

    /** A player on stone at (0.5, 0, 0.5) under rules r, wind charges in slot 0, the stone in w. */
    private static PlayerSim windPlayer(MoveRules r, World w) {
        PlayerSim p = sim(r, w, 0.5, 0, 0.5);
        p.hotbar = Hotbar.of(Hotbar.parse("wind_charge*4"));
        return p;
    }

    /** Wind charges from 1.21 (WindChargeItem; experimental in 1.20.5 and 1.20.6): thrown at the feet, they launch you. */
    @Test
    void windCharges() {
        double vy = flipMatters("1.21.1", "windCharges", r -> {
            PlayerSim p = windPlayer(r, floor());
            p.tick(Inputs.aim(0, 0, 90));
            p.tick(Inputs.use(0, 0, 90));
            p.tick(Inputs.none(0));
            return p.vy;
        });
        assertTrue(vy > 1, "launched: " + vy);
    }

    /**
     * Landing on a ledge above a wind charge's launch, then walking off into a pit 12 below the launch: 1.21.1
     * (Player.causeFallDamage: tryResetCurrentImpulseContext, which waits out the 40 ticks of grace) still counts that
     * fall from the launch's height, ceil(12 - 3) = 9; 1.21.4 and later (a landing at or above the impact calls
     * resetCurrentImpulseContext) count the whole fall from the ledge: 15.9 blocks before the landing tick (whose own
     * move counts only from 1.21.5), ceil(15.9 - 3) = 13.
     */
    @Test
    void impulseGrace() {
        World w = new World().fill(-3, -1, -3, 3, -1, 0, "stone").fill(-3, 0, 1, 3, 4, 3, "stone")
                .fill(-3, -13, 4, 3, -13, 20, "stone");
        int damage = flipMatters("1.21.4", "impulseGrace", r -> {
            PlayerSim p = windPlayer(r, w);
            p.tick(Inputs.aim(0, 0, 90));
            p.tick(Inputs.use(0, 0, 90));
            p.tick(Inputs.none(0));
            boolean onLedge = false;
            for (int i = 0; i < 200 && !(onLedge && p.onGround && p.y < -11); i++) {
                p.tick(Inputs.sprint(0));
                onLedge |= p.onGround && Math.abs(p.y - 5) < 1e-6;
            }
            assertTrue(onLedge && p.y < -11, "over the ledge into the pit");
            return p.totalFallDamage;
        });
        assertEquals(13, damage);
    }

    /** From 1.20.5 a bucket reaches 4.5 (the block interaction range), before 5: feet 3.2 over the floor's top. */
    @Test
    void useReachAttribute() {
        boolean placed = flipMatters("1.21.1", "useReachAttribute", r -> {
            PlayerSim p = sim(r, floor(), 0.5, 3.2, 0.5);
            p.rules = r;
            p.hotbar = Hotbar.of(Hotbar.parse("water_bucket"));
            p.tick(Inputs.use(0, 0, 90));
            return p.placedWater != null;
        });
        assertFalse(placed);
    }

    /** A pearl on a wall 20 out at pitch -20, thrown from standing (see PhysicsTest.pearlFlight). */
    static double[] pearlOnWall(MoveRules r, double[] spread) {
        World w = new World().fill(-2, 63, -2, 2, 63, 2, "stone").fill(-5, 50, 20, 5, 80, 20, "stone");
        PlayerSim p = sim(r, w, 0.5, 64, 0.5);
        p.rules = r;
        p.tick(Inputs.none(0));
        return Pearl.flight(w, r, p, 0, -20, spread, 200, null);
    }

    /** From 1.19 the spread is triangular, at most 0.0172275 per axis; before, Gaussian, its corners at 3 sigma (0.0225). */
    @Test
    void triangleSpread() {
        double c = flipMatters("1.20.1", "triangleSpread", r -> Pearl.spreadCorners(r)[0][0]);
        assertEquals(0.0172275, Math.abs(c), 1e-12);
    }

    /** From 1.21.2 a pearl moves before the hit test, and the teleport goes to the hit point (on the wall at z 20). */
    @Test
    void projectileMovesFirst() {
        double z = flipMatters("1.21.4", "projectileMovesFirst", r -> pearlOnWall(r, null)[2]);
        assertEquals(20.0, z, 1e-9);
    }

    /** From 1.20.5 a projectile's gravity is the double 0.03, before the float 0.03F. */
    @Test
    void projectileGravityDouble() {
        double y = flipMatters("1.21.1", "projectileGravityDouble", r -> pearlOnWall(r, null)[1]);
        assertTrue(y > 60, "on the wall: " + y);
    }

    /** From 1.21 a throw adds the walk of the thrower (getKnownMovement); before, the server's copy adds none. */
    @Test
    void knownShooterMotion() {
        Projectile.Shooter walking = new Projectile.Shooter(0.5, 64, 0.5, 1.62F, 0.2, 0, 0, true);
        double x = flipMatters("1.21.1", "knownShooterMotion", r -> Projectile.fly(new World(), r, Projectile.Kind.SNOWBALL,
                walking, 0, 0, Float.NaN, 0F, null, 5, null).points().get(1)[0]);
        assertEquals(0.7, x, 1e-9);
    }

    /** No version's rule but MinePather+'s (off in every version): a jump beside a fence starts at 0.47, not 0.42. */
    @Test
    void fenceJump() {
        World w = floor().set(1, 0, 0, "oak_fence");
        double vy = flipMatters("1.20.1", "fenceJump", r -> {
            PlayerSim p = sim(r, w, 0.5, 0, 0.5);
            p.tick(Inputs.none(0).withJump(true));
            return p.y;
        });
        assertEquals(0.41999998688698, vy, 1e-9);
    }
}
