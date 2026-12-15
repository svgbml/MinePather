package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JumpCourseTest {
    @Test
    void extraStationsRun(@TempDir Path dir) throws IOException {
        JumpCourse c = new JumpCourse().build();
        int builtIn = c.stations.size(), blocks = c.world.size(), lastLaneEnd = (builtIn - 1) * JumpCourse.LANE + JumpCourse.LANE / 2;
        StationFileTest.gap("gap3").write(dir.resolve("gap3.json"));
        StationFile f = StationFile.read(dir.resolve("gap3.json"));
        c.addFromFile(f);

        JumpCourse.Station s = c.stations.get(builtIn);
        assertEquals("x-gap3", s.id);
        assertEquals("extra", s.section);
        assertEquals("normal", s.expected);
        int dx = s.bounds[0] - f.area()[0];
        assertEquals(lastLaneEnd + JumpCourse.LANE, s.bounds[0]);
        // only x moves
        assertArrayEquals(new int[]{f.area()[1], f.area()[2], f.area()[3] + dx, f.area()[4], f.area()[5]},
                java.util.Arrays.copyOfRange(s.bounds, 1, 6));
        assertArrayEquals(new int[]{f.goal()[0] + dx, f.goal()[1], f.goal()[2]}, s.goal);
        assertEquals(f.start()[0] + dx, s.start[0]);
        assertEquals(3, s.maxFallDamage);

        // its blocks sit past the last built-in lane, moved by dx
        World src = f.map().toWorld();
        assertEquals(blocks + src.size(), c.world.size());
        for (Map.Entry<Long, BlockState> e : src.blocks().entrySet()) {
            long k = e.getKey();
            int x = World.keyX(k) + dx;
            assertTrue(x > lastLaneEnd);
            assertEquals(e.getValue(), c.world.get(x, World.keyY(k), World.keyZ(k)));
        }
        MapFile.Command cmd = c.commands.get(c.commands.size() - 1);
        assertEquals(5000 + dx, cmd.x);
        assertEquals("say hi", cmd.command);

        JumpCourse.Attempt a = JumpCourse.attempt(c.world, s, new PlayerSim(c.world, s.start[0], s.start[1], s.start[2], (float) s.start[3]), 2000);
        assertTrue(a.ok(), a.plan().text());

        // a second extra gets the next lane
        c.addFromFile(StationFileTest.gap("again"));
        JumpCourse.Station t = c.stations.get(builtIn + 1);
        assertEquals("x-again", t.id);
        assertEquals(s.bounds[3] + JumpCourse.LANE, t.bounds[0]);
    }

    /** An attempt turns on the item flag of each kind in the station player's hotbar, and no other. */
    @Test
    void settingsTurnOnTheHotbarsFlags() {
        JumpCourse.Station s = new JumpCourse.Station();
        s.player = "food=6";
        io.github.svgbml.minepather.core.plan.PlanSettings ps = JumpCourse.settings(s, 2000);
        assertFalse(ps.eat || ps.drink || ps.windCharges || ps.riptide || ps.bucket || ps.pearls);
        s.player = "food=6,hotbar=bread*4|stick|potion:speed:0:3600";
        ps = JumpCourse.settings(s, 2000);
        assertTrue(ps.eat && ps.drink);
        assertFalse(ps.windCharges || ps.riptide || ps.bucket || ps.pearls);
        s.player = "hotbar=wind_charge|trident:riptide:3|water_bucket|ender_pearl*2";
        ps = JumpCourse.settings(s, 2000);
        assertTrue(ps.windCharges && ps.riptide && ps.bucket && ps.pearls);
        assertFalse(ps.eat || ps.drink);
    }

    /** The straight-line check proves the eat station after eating its bread, and not without. */
    @Test
    void hungryEatsIsPossible() {
        JumpCourse c = new JumpCourse().build();
        JumpCourse.Station s = c.stations.stream().filter(x -> x.id.equals("129-hungry-eats")).findFirst().orElseThrow();
        assertEquals("items", s.section);
        assertEquals("normal", s.expected);
        assertNull(JumpCourse.reachable(c.world, s, null), "at 6 food no sprint, so no way over");
        java.util.List<io.github.svgbml.minepather.core.plan.ItemAct> openers = JumpCourse.openers(c.world, s);
        io.github.svgbml.minepather.core.plan.ItemAct eat = openers.get(1);
        assertEquals(io.github.svgbml.minepather.core.plan.ItemAct.Kind.EAT, eat.kind());
        assertNotNull(JumpCourse.reachable(c.world, s, eat));
        JumpCourse.Reach r = JumpCourse.reachable(c.world, s);
        assertSame(eat.kind(), r.opener().kind());
    }

    /** The straight-line check proves the drink station after drinking its potion, and not without. */
    @Test
    void drinkJumpBoostIsPossible() {
        JumpCourse c = new JumpCourse().build();
        JumpCourse.Station s = c.stations.stream().filter(x -> x.id.equals("130-drink-jump-boost")).findFirst().orElseThrow();
        assertEquals("items", s.section);
        assertNull(JumpCourse.reachable(c.world, s, null), "the ledge is too high without it");
        JumpCourse.Reach r = JumpCourse.reachable(c.world, s);
        assertNotNull(r);
        assertEquals(io.github.svgbml.minepather.core.plan.ItemAct.Kind.DRINK, r.opener().kind());
        assertTrue(JumpCourse.settings(s, 2000).drink);
    }

    /** The straight-line check proves the wind charge station after a throw at the feet, and not without. */
    @Test
    void windChargeLedgeIsPossible() {
        JumpCourse c = new JumpCourse().build();
        JumpCourse.Station s = c.stations.stream().filter(x -> x.id.equals("131-wind-charge-ledge")).findFirst().orElseThrow();
        assertEquals("items", s.section);
        assertEquals("normal", s.expected);
        assertNull(JumpCourse.reachable(c.world, s, null), "5 up is over a jump");
        JumpCourse.Reach r = JumpCourse.reachable(c.world, s);
        assertNotNull(r);
        assertTrue(r.launched(), "after a throw at the feet");
        assertTrue(JumpCourse.settings(s, 2000).windCharges);
    }

    /** Roadmap 12.5: station 132 is no jump, but a riptide from the pool makes it. */
    @Test
    void riptideGapIsPossible() {
        JumpCourse c = new JumpCourse().build();
        JumpCourse.Station s = c.stations.stream().filter(x -> x.id.equals("132-riptide-gap")).findFirst().orElseThrow();
        assertEquals("items", s.section);
        assertNull(JumpCourse.reachable(c.world, s, null), "8 across and 2 up is over a jump");
        JumpCourse.Reach r = JumpCourse.reachable(c.world, s);
        assertNotNull(r);
        assertTrue(r.launch().startsWith("a riptide"), r.launch());
        assertTrue(JumpCourse.settings(s, 2000).riptide);
    }

    /** Roadmap 12.6: station 133's drop hurts, but water placed before the landing breaks it. */
    @Test
    void bucketDropIsPossible() {
        JumpCourse c = new JumpCourse().build();
        JumpCourse.Station s = c.stations.stream().filter(x -> x.id.equals("133-bucket-drop")).findFirst().orElseThrow();
        assertEquals("items", s.section);
        assertTrue(s.countFall);
        assertNotNull(JumpCourse.reachable(c.world, s, null), "with the bucket");
        assertTrue(JumpCourse.settings(s, 2000).bucket);
        String player = s.player;
        s.player = "";
        try {
            assertNull(JumpCourse.reachable(c.world, s, null), "30 blocks hurt");
        } finally {
            s.player = player;
        }
    }

    /** Roadmap 12.7: station 134 is no jump; an ender pearl onto the island makes it. */
    @Test
    void pearlIslandIsPossible() {
        JumpCourse c = new JumpCourse().build();
        JumpCourse.Station s = c.stations.stream().filter(x -> x.id.equals("134-pearl-island")).findFirst().orElseThrow();
        assertEquals("items", s.section);
        assertNull(JumpCourse.reachable(c.world, s, null), "20 blocks of void");
        JumpCourse.Reach r = JumpCourse.reachable(c.world, s);
        assertNotNull(r);
        assertEquals("an ender pearl", r.launch());
        assertTrue(JumpCourse.settings(s, 2000).pearls);
    }
}
