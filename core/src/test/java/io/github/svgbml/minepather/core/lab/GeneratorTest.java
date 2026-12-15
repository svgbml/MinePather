package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratorTest {
    private static final Generator.Checker ALWAYS = (w, s, g) -> true;

    private static String layout(Generator.Course c) {
        StringBuilder b = new StringBuilder(c.jumps().toString());
        for (Build.Block k : c.build().blocks()) b.append(k.x()).append(',').append(k.y()).append(',').append(k.z()).append(k.state()).append(';');
        return b.toString();
    }

    @Test
    void sameSeedSameCourse() {
        assertEquals(layout(Generator.generate(4411, 12, 2, ALWAYS)), layout(Generator.generate(4411, 12, 2, ALWAYS)));
        assertTrue(!layout(Generator.generate(4411, 12, 2, ALWAYS)).equals(layout(Generator.generate(4412, 12, 2, ALWAYS))));
    }

    @Test
    void everyJumpChecks() {
        for (int difficulty = 1; difficulty <= 2; difficulty++) {
            Generator.Course c = Generator.generate(7 + difficulty, 4, difficulty);
            assertEquals(4, c.jumps().size(), c.jumps().toString());
            World w = c.build().world();
            for (int k = 0; k < c.goals().size(); k++) {
                double[] s = k == 0 ? c.build().start() : Generator.standing(w, c.goals().get(k - 1));
                int[] g = c.goals().get(k);
                assertTrue(JumpCheck.check(w, new PlayerSim(w, s[0], s[1], s[2], (float) s[3]), new Goal.Block(g[0], g[1], g[2]),
                        new PlanSettings(), 2000).made(), c.jumps().get(k) + " at " + k);
            }
        }
    }

    @Test
    void placedTurnsTheGoalsWithTheBlocks() {
        Generator.Course c = Generator.generate(31, 6, 1, ALWAYS);
        Generator.Course p = c.placed(1, 10, 64, -5);
        int[] g = c.goals().get(0), q = p.goals().get(0);
        assertEquals(List.of(-g[2] + 10, g[1] + 64, g[0] - 5), List.of(q[0], q[1], q[2]));
        assertEquals(List.of(p.build().goal()[0], p.build().goal()[1], p.build().goal()[2]),
                List.of(p.goals().get(5)[0], p.goals().get(5)[1], p.goals().get(5)[2]));
        assertEquals(c.jumps(), p.jumps());
        assertEquals(10.5, p.build().start()[0], 1e-9);
        assertEquals(-4.5, p.build().start()[2], 1e-9);
    }

    @Test
    void jumpsAreOfThatDifficulty() {
        Generator.Course c = Generator.generate(99, 20, 3, ALWAYS);
        assertEquals(20, c.jumps().size());
        for (String j : c.jumps()) assertTrue(Generator.POOL.get(3).contains(j), j);
    }

    @Test
    void nothingOverlaps() {
        for (int difficulty = 1; difficulty <= 4; difficulty++) {
            Generator.Course c = Generator.generate(5 + difficulty, 30, difficulty, ALWAYS);
            Set<Long> blocks = new HashSet<>();
            for (Build.Block k : c.build().blocks()) assertTrue(blocks.add(World.key(k.x(), k.y(), k.z())), k.toString());
            // each station's own cells: none is in an earlier station, and none covers an earlier goal's feet or head
            Set<Long> earlier = new HashSet<>(), goals = new HashSet<>();
            for (int k = 0; k < c.jumps().size(); k++) {
                Build b = JumpCourse.station(c.jumps().get(k));
                if (k > 0) {
                    int[] g = c.goals().get(k - 1);
                    b = b.moved(g[0], g[1], g[2] + 1);
                }
                long floor = Generator.floorUnderStart(b);
                for (Build.Block x : b.blocks()) {
                    long key = World.key(x.x(), x.y(), x.z());
                    assertTrue(!goals.contains(key), c.jumps().get(k) + " covers an earlier goal");
                    if (key == floor && earlier.contains(key)) continue; // the floor it shares with the last landing
                    assertTrue(earlier.add(key), c.jumps().get(k));
                }
                int[] g = c.goals().get(k);
                goals.add(World.key(g[0], g[1], g[2]));
                goals.add(World.key(g[0], g[1] + 1, g[2]));
            }
            assertEquals(blocks, earlier);
        }
    }

    @Test
    void capsTheJumps() {
        assertThrows(IllegalArgumentException.class, () -> Generator.generate(1, Generator.MAX_JUMPS + 1, 1, ALWAYS));
        assertThrows(IllegalArgumentException.class, () -> Generator.generate(1, 0, 1, ALWAYS));
        assertThrows(IllegalArgumentException.class, () -> Generator.generate(1, 4, 5, ALWAYS));
        assertEquals(Generator.MAX_JUMPS, Generator.generate(1, Generator.MAX_JUMPS, 1, ALWAYS).jumps().size());
    }

    @Test
    void everyPoolStationIsInTheCourse() {
        for (List<String> pool : Generator.POOL.values())
            for (String n : pool) {
                JumpCourse.Station s = JumpCourse.info(n);
                assertTrue(s != null, n);
                JumpCourse.station(n); // throws for one with commands, boats or a player spec
                assertTrue(!s.expected.equals("impossible") && !s.expected.equals("unknown"), n);
            }
    }

    /** Jumps modelled on a third-party map stay in the lab course; nothing the mod builds in a world comes from one. */
    static boolean fromAMap(JumpCourse.Station s) {
        String n = s.notes == null ? "" : s.notes;
        return s.section.equals("map") || n.contains("Ascend") || n.contains("Doomsday") || n.contains("Limbo");
    }

    @Test
    void noPoolStationComesFromAMap() {
        for (List<String> pool : Generator.POOL.values())
            for (String n : pool) assertTrue(!fromAMap(JumpCourse.info(n)), n);
    }

    @Test
    void poolUsesOnlyBlocksOfEveryVersion() {
        for (List<String> pool : Generator.POOL.values())
            for (String n : pool)
                for (Build.Block k : JumpCourse.station(n).blocks())
                    assertTrue(Build.ALL_VERSIONS.contains(k.state().name), n + ": " + k.state().name);
    }
}
