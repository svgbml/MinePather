package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Hardness;
import io.github.svgbml.minepather.core.plan.JumpKind;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.view.Jumps;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The jump card's names ({@link JumpKind}) for the course's stations: each station is planned, and its jump, the one
 * on the plan's path that crosses the longest gap ({@link Hardness#span}), gets the station's own name.
 */
class JumpKindTest {
    private static JumpCourse c;

    @BeforeAll
    static void build() {
        c = new JumpCourse().build();
    }

    /** The name of station {@code id} (without its number) in {@code section}. */
    private static String kind(String section, String id) {
        JumpCourse.Station s = null;
        for (JumpCourse.Station t : c.stations)
            if (t.section.equals(section) && t.id.substring(t.id.indexOf('-') + 1).equals(id)) s = t;
        assertNotNull(s, section + " " + id);
        PlanSettings ps = new PlanSettings();
        ps.ignoreFallDamage = true;
        ps.cpuTimeBudget = true;
        ps.timeBudgetMs = 10_000;
        Plan plan = new Planner(c.world, s.bounds, new Goal.Block(s.goal[0], s.goal[1], s.goal[2]), ps, 20)
                .plan(s.playerAt(c.world, s.start));
        assertTrue(plan.complete(), s.id + ": " + plan.text());
        List<double[]> path = plan.predicted();
        Jumps.Jump best = null;
        double far = -1;
        Jumps.Ground g = Jumps.ground(c.world);
        for (Jumps.Jump j : Jumps.of(path, g)) {
            if (j.hardness() < 0 && !j.climb()) continue;
            double[] a = path.get(j.takeoff()), b = path.get(j.landing());
            double lo = Math.min(a[1], b[1]), hi = Math.max(a[1], b[1]);
            double d = Hardness.span(a[0], a[2], b[0], b[2], (x, z) -> g.open(x, z, lo - 1.05, hi - 1e-4));
            if (d > far) {
                far = d;
                best = j;
            }
        }
        assertNotNull(best, s.id + ": no jump on " + Jumps.of(path, Jumps.ground(c.world)));
        return JumpKind.classify(c.world, path, best.takeoff(), best.landing());
    }

    @Test
    void straight() {
        assertEquals("4b", kind("straight", "4b"));
        assertEquals("3+1", kind("straight", "3+1"));
        assertEquals("4-1", kind("straight", "4-1"));
        assertEquals("3+0.5", kind("straight", "3+0.5"));
        assertEquals("3x1", kind("straight", "3x1"));
    }

    @Test
    void ceiling() {
        assertEquals("headhitter", kind("ceiling", "hh"));
    }

    @Test
    void neo() {
        assertEquals("neo", kind("neo", "neo-1"));
    }

    @Test
    void landing() {
        assertEquals("2+0.5", kind("landing", "slab"));
    }

    @Test
    void climb() {
        assertEquals("ladder", kind("climb", "ladder-jump"));
    }

    @Test
    void bounce() {
        assertEquals("slime", kind("bounce", "slime"));
    }

    @Test
    void floor() {
        assertEquals("5b", kind("floor", "ice-5b"));
    }

    @Test
    void drop() {
        assertEquals("6-5", kind("drop", "6-5"));
    }

    @Test
    void momentum() {
        assertEquals("3b", kind("momentum", "backwall-3b"));
    }

    @Test
    void map() {
        assertEquals("momentum", kind("map", "momentum-chain"));
    }

    @Test
    void player() {
        assertEquals("2b", kind("player", "hungry-2b"));
    }
}
