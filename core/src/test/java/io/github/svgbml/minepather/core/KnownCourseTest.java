package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.plan.KnownCourse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnownCourseTest {
    static final KnownCourse XMAS = KnownCourse.ALL.get(0);

    /** Blocks of the Christmas map at its markers, air everywhere else; `wrong` marker replaced by stone. */
    static KnownCourse.Blocks xmasExcept(int wrong) {
        return (x, y, z) -> {
            for (int k = 0; k < XMAS.markers().size(); k++) {
                KnownCourse.Marker m = XMAS.markers().get(k);
                if (m.x() == x && m.y() == y && m.z() == z) return k == wrong ? "minecraft:stone" : "minecraft:" + m.block();
            }
            return "minecraft:air";
        };
    }

    @Test
    void recognisesTheChristmasMapByItsMarkers() {
        assertEquals("testscen1", XMAS.id());
        assertTrue(XMAS.matchesAll(xmasExcept(-1)));
    }

    @Test
    void oneWrongMarkerIsNotTheChristmasMap() {
        assertFalse(XMAS.matchesAll(xmasExcept(2)));
        assertEquals(XMAS.markers().size() - 1, XMAS.matches(xmasExcept(2)));
    }

    @Test
    void unloadedChunksDontMatch() {
        assertFalse(XMAS.matchesAll((x, y, z) -> null));
    }
}
