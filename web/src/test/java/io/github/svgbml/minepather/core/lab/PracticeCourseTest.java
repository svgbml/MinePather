package io.github.svgbml.minepather.core.lab;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeCourseTest {
    @Test
    void everyJumpHasItsWay() {
        int[] placed = {0};
        PracticeCourse.Made m = PracticeCourse.make(42, 6, 2, "1.20.1", n -> placed[0] = n);
        assertEquals(6, m.course().jumps().size());
        assertEquals(6, placed[0]);
        assertEquals(6, m.ways().size());
        for (int k = 0; k < 6; k++) {
            double[] end = m.ways().get(k).path().get(m.ways().get(k).path().size() - 1);
            int[] g = m.course().goals().get(k);
            assertEquals(List.of(g[0], g[1], g[2]),
                    List.of((int) Math.floor(end[0]), (int) Math.floor(end[1] + 1e-6), (int) Math.floor(end[2])), m.course().jumps().get(k));
        }
        assertEquals(Generator.generate(42, 6, 2).jumps(), m.course().jumps(), "the course #generate makes");
    }

    @Test
    void theFunctionBuildsRoundThePlayer() {
        Generator.Course c = Generator.generate(5, 4, 1, (w, s, g) -> true);
        List<String> plain = PracticeCourse.function(c, false), cleared = PracticeCourse.function(c, true);
        assertEquals(c.build().blocks().size() + 1, plain.size());
        assertTrue(cleared.size() > plain.size());
        for (String line : cleared)
            assertTrue(line.matches("fill( ~-?\\d*){6} minecraft:air|setblock( ~-?\\d*){3} minecraft:\\S+|execute align xz run tp @s( ~-?[\\d.]+){3} 0 0"), line);
        assertTrue(cleared.get(0).startsWith("fill"));
        assertEquals("setblock ~ ~-1 ~12 minecraft:stone", PracticeCourse.relative("setblock 0 -1 12 minecraft:stone", 3));
    }
}
