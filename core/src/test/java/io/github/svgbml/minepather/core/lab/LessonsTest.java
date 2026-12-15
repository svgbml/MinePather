package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LessonsTest {
    @Test
    void everyLessonIsAStation() {
        assertEquals(26, Lessons.ALL.size());
        for (Lessons.Lesson l : Lessons.ALL) {
            assertTrue(JumpCourse.info(l.station()) != null, l.station());
            Lessons.build(l);
            assertTrue(!l.text().isBlank());
        }
        assertEquals("3b", Lessons.forKind("3b").station());
        assertNull(Lessons.forKind("7q"));
    }

    @Test
    void noLessonIsAControl() {
        for (Lessons.Lesson l : Lessons.ALL) {
            String e = JumpCourse.info(l.station()).expected;
            assertTrue(!e.equals("impossible") && !e.equals("unknown"), l.station());
        }
    }

    @Test
    void noLessonComesFromAMap() {
        for (Lessons.Lesson l : Lessons.ALL) assertTrue(!GeneratorTest.fromAMap(JumpCourse.info(l.station())), l.station());
    }

    @Test
    void lessonsUseOnlyBlocksOfEveryVersion() {
        for (Lessons.Lesson l : Lessons.ALL)
            for (Build.Block k : Lessons.build(l).blocks())
                assertTrue(Build.ALL_VERSIONS.contains(k.state().name), l.station() + ": " + k.state().name);
    }

    @Test
    void kindsMatchTheJump() {
        for (Lessons.Lesson l : Lessons.ALL) {
            Build b = Lessons.build(l);
            World w = b.world();
            double[] s = b.start();
            JumpCheck.Result r = JumpCheck.check(w, new PlayerSim(w, s[0], s[1], s[2], (float) s[3]),
                    new Goal.Block(b.goal()[0], b.goal()[1], b.goal()[2]), new PlanSettings(), 2000);
            assertTrue(r.made(), l.station());
            assertEquals(l.kind(), r.kind(), l.station());
        }
    }
}
