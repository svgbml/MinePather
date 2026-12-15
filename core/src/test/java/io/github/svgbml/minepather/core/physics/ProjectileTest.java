package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.physics.Projectile.Flight;
import io.github.svgbml.minepather.core.physics.Projectile.Kind;
import io.github.svgbml.minepather.core.physics.Projectile.Shooter;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Projectile}'s flights against the vanilla formulas worked by hand: the start, the first ticks of each way of
 * moving in both tick orders, the speeds, the bow's power, the water drag, and hits on walls, ceilings, floors and
 * entities.
 */
class ProjectileTest {
    static final MoveRules OLD = MoveRules.of("1.20.1"), NEW = MoveRules.of("1.21.4");
    /** A player standing still on the ground at (0.5, 64, 0.5): eye 1.62F. */
    static final Shooter STILL = new Shooter(0.5, 64, 0.5, 1.62F, 0, 0, 0, true);

    static Flight fly(World w, MoveRules r, Kind k, Shooter s, float yaw, float pitch) {
        return Projectile.fly(w, r, k, s, yaw, pitch, Float.NaN, 0F, null, 200, null);
    }

    static double eyeStart(Kind k) {
        return 64 + (double) 1.62F - (double) k.belowEye;
    }

    /** A snowball thrown level due south (+z), 1.20.1: hit test, move, then drag 0.99F and gravity 0.03F. */
    @Test
    void snowballOldOrder() {
        Flight f = fly(new World(), OLD, Kind.SNOWBALL, STILL, 0, 0);
        double y0 = 64 + (double) 1.62F - (double) 0.1F, d = 0.99F, g = 0.03F;
        assertArrayEquals(new double[]{0.5, y0, 0.5}, f.points().get(0), 1e-12);
        // tick 1 moves the whole 1.5; tick 2 the dragged speed, with the gravity of tick 1
        assertArrayEquals(new double[]{0.5, y0, 2.0}, f.points().get(1), 1e-12);
        assertArrayEquals(new double[]{0.5, y0 - g, 2.0 + 1.5 * d}, f.points().get(2), 1e-12);
        double vy2 = -g * d - g;
        assertArrayEquals(new double[]{0.5, y0 - g + vy2, 2.0 + 1.5 * d + 1.5 * d * d}, f.points().get(3), 1e-12);
    }

    /** The same throw on 1.21.4: gravity (the double 0.03) and drag come before the move. */
    @Test
    void snowballNewOrder() {
        Flight f = fly(new World(), NEW, Kind.SNOWBALL, STILL, 0, 0);
        double y0 = 64 + (double) 1.62F - (double) 0.1F, d = 0.99F, g = 0.03;
        double vy1 = -g * d, vz1 = 1.5 * d;
        assertArrayEquals(new double[]{0.5, y0 + vy1, 0.5 + vz1}, f.points().get(1), 1e-12);
        double vy2 = (vy1 - g) * d, vz2 = vz1 * d;
        assertArrayEquals(new double[]{0.5, y0 + vy1 + vy2, 0.5 + vz1 + vz2}, f.points().get(2), 1e-12);
    }

    /** Facing west (yaw 90): x = −sin(90°)·cos(0) = −1, z = cos(90°) ≈ 0. */
    @Test
    void yawTurnsTheThrow() {
        Flight f = fly(new World(), OLD, Kind.ENDER_PEARL, STILL, 90, 0);
        double[] p = f.points().get(1);
        assertEquals(0.5 - 1.5, p[0], 1e-6);
        assertEquals(0.5, p[2], 1e-6);
    }

    /**
     * A splash potion's −20 turns only y (shootFromRotation's quirk): thrown level, the direction (0, sin 20°, 1) is
     * made a unit vector, so it leaves at atan(sin 20°) up, not 20°, at 0.5;
     * thrown straight up, cos(pitch) is 0, so it still goes straight up.
     */
    @Test
    void potionOffsetTurnsOnlyY() {
        Flight level = fly(new World(), OLD, Kind.SPLASH_POTION, STILL, 0, 0);
        double[] a = level.points().get(0), b = level.points().get(1);
        double dy = b[1] - a[1], dz = b[2] - a[2];
        assertEquals(Math.sin(Math.toRadians(20)), dy / dz, 1e-3);
        assertEquals(0.5, Math.sqrt(dy * dy + dz * dz), 1e-6);
        Flight up = fly(new World(), OLD, Kind.SPLASH_POTION, STILL, 0, -90);
        double[] c = up.points().get(1);
        assertEquals(0.5, c[0], 1e-6);
        assertEquals(0.5, c[2], 1e-6);
        assertEquals(0.5, c[1] - up.points().get(0)[1], 1e-6);
    }

    /** A bottle o' enchanting leaves at 0.7 and falls by 0.07 a tick (0.07F in 1.20.1). */
    @Test
    void experienceBottle() {
        Flight f = fly(new World(), OLD, Kind.EXPERIENCE_BOTTLE, STILL, 0, 20);
        double[] a = f.points().get(0), b = f.points().get(1), c = f.points().get(2);
        assertEquals(0.7, dist(a, b), 1e-6);
        // tick 2's vy is tick 1's × 0.99F − 0.07F
        double vy1 = b[1] - a[1];
        assertEquals(vy1 * 0.99F - 0.07F, c[1] - b[1], 1e-12);
    }

    /** BowItem.getPowerForTime: (f² + 2f) / 3 of f = ticks / 20, at most 1. */
    @Test
    void bowPowerCurve() {
        assertEquals(0F, Projectile.bowPower(0));
        assertEquals((0.15F * 0.15F + 0.15F * 2F) / 3F, Projectile.bowPower(3));
        assertTrue(Projectile.bowPower(3) >= Projectile.MIN_BOW_POWER);
        assertTrue(Projectile.bowPower(2) < Projectile.MIN_BOW_POWER);
        assertEquals((0.25F + 1F) / 3F, Projectile.bowPower(10));
        assertEquals(1F, Projectile.bowPower(20));
        assertEquals(1F, Projectile.bowPower(40));
    }

    /** A full bow shot leaves at 3.0, then drag 0.99F and gravity 0.05F (an arrow moves before both, in every version). */
    @Test
    void bowArrow() {
        for (MoveRules r : new MoveRules[]{OLD, NEW}) {
            float speed = Projectile.bowPower(20) * 3.0F;
            Flight f = Projectile.fly(new World(), r, Kind.ARROW, STILL, 0, 0, speed, 0F, null, 200, null);
            double[] a = f.points().get(0), b = f.points().get(1), c = f.points().get(2);
            assertEquals(eyeStart(Kind.ARROW), a[1], 1e-12);
            assertEquals(3.0, b[2] - a[2], 1e-12);
            assertEquals(0.0, b[1] - a[1], 1e-12);
            double g = r == OLD ? 0.05F : 0.05;
            assertEquals(3.0 * 0.99F, c[2] - b[2], 1e-12);
            assertEquals(-g, c[1] - b[1], 1e-12);
        }
    }

    /** A crossbow shoots along the view vector with no motion of yours; a bow adds it (1.21: all of it). */
    @Test
    void crossbowIgnoresTheShootersMotion() {
        Shooter walking = new Shooter(0.5, 64, 0.5, 1.62F, 0.2, 0, 0, true);
        Flight cross = fly(new World(), NEW, Kind.CROSSBOW_ARROW, walking, 0, 0);
        assertEquals(0.5, cross.points().get(1)[0], 1e-6);
        assertEquals(3.15, cross.points().get(1)[2] - 0.5, 1e-6);
        Flight bow = Projectile.fly(new World(), NEW, Kind.ARROW, walking, 0, 0, 3F, 0F, null, 200, null);
        assertEquals(0.7, bow.points().get(1)[0], 1e-6);
    }

    /** Multishot's side arrows turn 10° about the up vector, both ways; a level shot stays level. */
    @Test
    void multishotTurnsTenDegrees() {
        for (float angle : new float[]{-10F, 10F}) {
            Flight f = Projectile.fly(new World(), OLD, Kind.CROSSBOW_ARROW, STILL, 0, 0, Float.NaN, angle, null, 200, null);
            double[] a = f.points().get(0), b = f.points().get(1);
            double turn = Math.toDegrees(Math.atan2(Math.abs(b[0] - a[0]), b[2] - a[2]));
            assertEquals(10.0, turn, 1e-3);
            assertEquals(0.0, b[1] - a[1], 1e-6);
        }
    }

    /** A crossbow's firework starts 0.15 below the eye and flies straight at 1.6, with no gravity. */
    @Test
    void fireworkFliesStraight() {
        Flight f = Projectile.fly(new World(), NEW, Kind.FIREWORK, STILL, 0, -30, Float.NaN, 0F, null, 20, null);
        assertEquals(eyeStart(Kind.FIREWORK), f.points().get(0)[1], 1e-12);
        assertEquals(64 + (double) 1.62F - (double) 0.15F, f.points().get(0)[1], 1e-12);
        for (int i = 1; i < f.points().size(); i++) assertEquals(1.6, dist(f.points().get(i - 1), f.points().get(i)), 1e-6);
        assertEquals(20, f.ticks());
        assertNull(f.hit());
    }

    /** A wind charge starts at the eye itself and flies straight at 1.5. */
    @Test
    void windChargeFromTheEye() {
        Flight f = fly(new World(), NEW, Kind.WIND_CHARGE, STILL, 0, 0);
        assertEquals(64 + (double) 1.62F, f.points().get(0)[1], 1e-12);
        assertEquals(1.5, dist(f.points().get(1), f.points().get(2)), 1e-6);
    }

    /** In water an arrow keeps 0.6F of its speed a tick, a trident 0.99F, a snowball 0.8F. */
    @Test
    void waterDrag() {
        World w = new World().fill(-3, 50, -3, 3, 70, 60, "water");
        assertEquals((double) 0.6F, ratio(w, Kind.CROSSBOW_ARROW), 1e-9);
        assertEquals((double) 0.99F, ratio(w, Kind.TRIDENT), 1e-9);
        assertEquals((double) 0.8F, ratio(w, Kind.SNOWBALL), 1e-9);
        assertTrue(fly(w, OLD, Kind.TRIDENT, STILL, 0, 0).water());
        assertFalse(fly(new World(), OLD, Kind.TRIDENT, STILL, 0, 0).water());
    }

    /** The z step of tick 2 over tick 1's, level and in water all the way, in 1.20.1 (wet from the first tick). */
    private static double ratio(World w, Kind k) {
        List<double[]> p = fly(w, OLD, k, STILL, 0, 0).points();
        return (p.get(2)[2] - p.get(1)[2]) / (p.get(1)[2] - p.get(0)[2]);
    }

    /** From 1.21.2 the water flag comes from the end of the tick before, so a throw's first tick is dry. */
    @Test
    void firstTickDryFrom1212() {
        World w = new World().fill(-3, 50, -3, 3, 70, 60, "water");
        List<double[]> p = fly(w, NEW, Kind.TRIDENT, STILL, 0, 0).points();
        // tick 1 drags 0.99F (dry), tick 2 0.99F (a trident's water inertia): an arrow shows the difference
        List<double[]> a = fly(w, NEW, Kind.CROSSBOW_ARROW, STILL, 0, 0).points();
        assertEquals((double) 0.99F, (a.get(2)[2] - a.get(1)[2]) / (a.get(1)[2] - a.get(0)[2]), 1e-9);
        assertEquals((double) 0.6F, (a.get(3)[2] - a.get(2)[2]) / (a.get(2)[2] - a.get(1)[2]), 1e-9);
        assertTrue(p.size() > 3);
    }

    /** Thrown level at a wall at z 10: the hit is on its north face (normal −z), at z 10. */
    @Test
    void hitsAWall() {
        World w = new World().fill(-5, 60, 10, 5, 70, 10, "stone");
        for (MoveRules r : new MoveRules[]{OLD, NEW}) {
            Flight f = fly(w, r, Kind.SNOWBALL, STILL, 0, 0);
            assertNotNull(f.hit());
            assertEquals(10.0, f.hit()[2], 1e-9);
            assertArrayEquals(new double[]{0, 0, -1}, f.normal(), 0);
            assertEquals(-1, f.entity());
            assertArrayEquals(f.hit(), f.points().get(f.points().size() - 1), 0);
        }
    }

    /** Thrown straight up under a ceiling at y 70: the hit is on its underside (normal −y). */
    @Test
    void hitsACeiling() {
        World w = new World().fill(-5, 70, -5, 5, 70, 5, "stone");
        Flight f = fly(w, OLD, Kind.ENDER_PEARL, STILL, 0, -90);
        assertEquals(70.0, f.hit()[1], 1e-9);
        assertArrayEquals(new double[]{0, -1, 0}, f.normal(), 0);
    }

    /** Thrown straight down at the floor it stands on: the hit is on its top (normal +y) at y 64. */
    @Test
    void hitsAFloor() {
        World w = new World().fill(-5, 63, -5, 5, 63, 5, "stone");
        Flight f = fly(w, NEW, Kind.SPLASH_POTION, STILL, 0, 90);
        assertEquals(64.0, f.hit()[1], 1e-9);
        assertArrayEquals(new double[]{0, 1, 0}, f.normal(), 0);
    }

    /** With nothing under it, a flight ends 64 below the world's lowest block, with no hit. */
    @Test
    void fallsBelowTheWorld() {
        World w = new World();
        Flight f = fly(w, OLD, Kind.SNOWBALL, STILL, 0, 90);
        assertNull(f.hit());
        assertTrue(f.ticks() < 200);
        assertTrue(f.points().get(f.points().size() - 1)[1] < w.minY - 64);
    }

    /** An entity in front of the wall is hit first, on its box grown by 0.3. */
    @Test
    void hitsAnEntityBeforeTheWall() {
        World w = new World().fill(-5, 60, 10, 5, 70, 10, "stone");
        double[] zombie = {0.2, 64, 5.2, 0.8, 65.95, 5.8};
        Flight f = Projectile.fly(w, OLD, Kind.SNOWBALL, STILL, 0, 0, Float.NaN, 0F, zombie, 200, null);
        assertEquals(0, f.entity());
        assertEquals(5.2 - Projectile.ENTITY_MARGIN, f.hit()[2], 1e-9);
        assertArrayEquals(new double[]{0, 0, -1}, f.normal(), 0);
        // one behind the wall is never reached
        double[] behind = {0.2, 64, 12.2, 0.8, 65.95, 12.8};
        assertEquals(-1, Projectile.fly(w, OLD, Kind.SNOWBALL, STILL, 0, 0, Float.NaN, 0F, behind, 200, null).entity());
    }

    /** An ender pearl's {@code at} is where Pearl.flight teleports you: before the move up to 1.21.1, the hit from 1.21.2. */
    @Test
    void pearlLandsWherePearlSays() {
        World w = new World().fill(-2, 63, -2, 2, 63, 2, "stone").fill(-5, 50, 20, 5, 80, 20, "stone");
        for (MoveRules r : new MoveRules[]{OLD, MoveRules.of("1.21.1"), NEW, MoveRules.of("1.21.11")}) {
            PlayerSim p = MoveRulesTest.sim(r, w, 0.5, 64, 0.5);
            p.rules = r;
            p.tick(Inputs.none(0));
            double[] pearl = Pearl.flight(w, r, p, 0, -20, null, 200, null);
            Flight f = Projectile.fly(w, r, Kind.ENDER_PEARL, Shooter.of(p), 0, -20, Float.NaN, 0F, null, 200, null);
            assertArrayEquals(new double[]{pearl[0], pearl[1], pearl[2]}, f.at(), 1e-12, r.version);
            assertEquals((int) pearl[3], f.ticks(), r.version);
        }
        assertEquals(20.0, fly(w, NEW, Kind.ENDER_PEARL, STILL, 0, -20).at()[2], 1e-9);
        assertTrue(fly(w, OLD, Kind.ENDER_PEARL, STILL, 0, -20).at()[2] < 20.0);
    }

    /** The loader is asked for every block a tick reads, and a world filled by it alone gives the same flight. */
    @Test
    void theLoaderFillsWhatTheFlightReads() {
        World full = new World().fill(-5, 60, 10, 5, 70, 10, "stone").fill(-5, 40, -5, 5, 63, 5, "stone");
        World lazy = new World();
        List<int[]> asked = new ArrayList<>();
        Flight f = Projectile.fly(lazy, NEW, Kind.SNOWBALL, STILL, 0, -10, Float.NaN, 0F, null, 200, (x0, y0, z0, x1, y1, z1) -> {
            asked.add(new int[]{x0, y0, z0, x1, y1, z1});
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) if (full.get(x, y, z) != null) lazy.set(x, y, z, full.get(x, y, z));
        });
        Flight g = fly(full, NEW, Kind.SNOWBALL, STILL, 0, -10);
        assertFalse(asked.isEmpty());
        assertArrayEquals(g.hit(), f.hit(), 0);
        assertEquals(g.points().size(), f.points().size());
    }

    /** The landing zone: the spread per axis (0.0172275 from 1.19, 0.0225 before) over the length flown. */
    @Test
    void landingZone() {
        World w = new World().fill(-5, 60, 10, 5, 70, 10, "stone");
        Flight f = fly(w, OLD, Kind.SNOWBALL, STILL, 0, 0);
        double sum = 0;
        for (int i = 1; i < f.points().size(); i++) sum += dist(f.points().get(i - 1), f.points().get(i));
        assertEquals(sum, f.length(), 1e-9);
        assertTrue(f.length() > 9.5 && f.length() < 9.6, "a little more than the 9.5 to the wall: " + f.length());
        assertEquals(sum * 0.0172275, f.zone(OLD), 1e-12);
        assertEquals(sum * 0.0225, f.zone(MoveRules.of("1.18.2")), 1e-12);
    }

    /** A client's player: from 1.21 the last tick's move counts, y included; before, the motion's y. */
    @Test
    void shooterSeenFromTheClient() {
        Shooter s = Shooter.ofClient(MoveRules.of("1.21.1"), 1, 2, 3, 1.62, 0.2, -0.1, 0.3, -0.0784, false);
        assertEquals(new Shooter(1, 2, 3, 1.62, 0.2, -0.1, 0.3, false), s);
        s = Shooter.ofClient(MoveRules.of("1.20.1"), 1, 2, 3, 1.62, 0.2, -0.1, 0.3, -0.0784, false);
        assertEquals(new Shooter(1, 2, 3, 1.62, 0.2, -0.0784, 0.3, false), s);
    }

    @Test
    void kindsOfItems() {
        assertEquals(Kind.SNOWBALL, Kind.ofItem("snowball"));
        assertEquals(Kind.EGG, Kind.ofItem("brown_egg"));
        assertEquals(Kind.ENDER_PEARL, Kind.ofItem("ender_pearl"));
        assertEquals(Kind.LINGERING_POTION, Kind.ofItem("lingering_potion"));
        assertEquals(Kind.EXPERIENCE_BOTTLE, Kind.ofItem("experience_bottle"));
        assertEquals(Kind.ARROW, Kind.ofItem("bow"));
        assertEquals(Kind.CROSSBOW_ARROW, Kind.ofItem("crossbow"));
        assertEquals(Kind.TRIDENT, Kind.ofItem("trident"));
        assertEquals(Kind.WIND_CHARGE, Kind.ofItem("wind_charge"));
        assertNull(Kind.ofItem("potion"));
        assertNull(Kind.ofItem("stone"));
        assertNull(Kind.ofItem(null));
    }

    private static double dist(double[] a, double[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
