package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Golden digests of whole guide maps, taken before the stand cells and the guide's arrays were sized by the cells
 * instead of the box: every stand cell, in box-index order, with its index, height, kind, floor, distance, next cell
 * and bend. A change to how the map is stored must leave them as they are.
 */
class GuideDigestTest {
    static long digest(GuideMap m) {
        long h = 0xcbf29ce484222325L;
        int n = m.sx * m.sy * m.sz;
        for (int i = 0; i < n; i++) {
            if (m.kindAt(i) == GuideMap.NONE) continue;
            h = mix(h, i);
            h = mix(h, Float.floatToIntBits(m.standAt(i)));
            h = mix(h, m.kindAt(i));
            h = mix(h, m.floorAt(i));
            h = mix(h, Float.floatToIntBits(m.distAt(i)));
            h = mix(h, m.nextAt(i));
            h = mix(h, m.bentAt(i) ? 1 : 0);
        }
        return h;
    }

    private static long mix(long h, int v) {
        for (int k = 0; k < 4; k++, v >>>= 8) h = (h ^ (v & 0xff)) * 0x100000001b3L;
        return h;
    }

    /** The map the first plan of the scenario builds without a rough map: the box round start and goal. */
    static GuideMap map(String name, boolean slime) {
        HardRoutes.Scenario s = HardRoutes.named(name);
        World w = s.world().get();
        if (slime) {
            // every 40th floor block slime, so the bounces count too
            int[] b = w.bounds();
            int k = 0;
            for (int x = b[0]; x <= b[3]; x++)
                for (int z = b[2]; z <= b[5]; z++)
                    if (++k % 40 == 0) w.set(x, HardRoutes.forestTop(w, x, z), z, "slime_block");
        }
        PlayerSim p = s.player(w);
        int[] box = PlanArea.box(w.bounds(), p, (Goal.Block) s.goal(), PlanSettings.AREA_MARGIN, null);
        return new GuideMap(w, box, GuideParams.of(s.goal(), 3, Set.of()));
    }

    @ParameterizedTest(name = "{0} slime {1}")
    @CsvSource({
            "forest-200,    false, dc746d28ae7ac476", // was 2cc3de91cbfc299c until floors with room only to crawl were cells
            // was 33e5186cee734dba until a swimmer slid under the slime set into ponds, then 91cea49b3cd2feae until crawl cells
            "forest-200,    true,  9c859668017b6660",
            "house-to-roof, false, 6f6f0094a93dd540",
            "switchbacks,   false, cb79d990be5a475c", // was 7d93e21eb439b9df until the swimming speed went 0.19 -> 0.2
    })
    void theGuideMapIsAsBefore(String name, boolean slime, String hex) {
        assertEquals(hex, Long.toHexString(digest(map(name, slime))), name);
    }
}
