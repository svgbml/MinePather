package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlanSettingsTest {

    @Test
    void longPlanGetsFullBudget() {
        PlanSettings s = new PlanSettings();
        assertEquals(s.timeBudgetMs, s.aheadBudget(1000));
    }

    @Test
    void shortPlanGetsNothing() {
        PlanSettings s = new PlanSettings();
        for (int t = 0; t <= 10; t++) assertEquals(0, s.aheadBudget(t), "ticks=" + t);
    }

    @Test
    void switchesOnAtElevenTicks() {
        PlanSettings s = new PlanSettings();
        // 10 ticks: 500 - 250 = 250 < MIN_AHEAD_MS; 11 ticks: 550 - 250 = 300 = MIN_AHEAD_MS
        assertEquals(0, s.aheadBudget(10));
        assertEquals(PlanSettings.MIN_AHEAD_MS, s.aheadBudget(11));
        assertEquals(350, s.aheadBudget(12));
    }

    @Test
    void smallerTimeBudgetCaps() {
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 500;
        assertEquals(500, s.aheadBudget(100));
        assertEquals(450, s.aheadBudget(14)); // 700 - 250 is below the cap
    }

    @Test
    void copySharesGuidesAndDeadEnds() {
        PlanSettings s = new PlanSettings();
        s.guides = new GuideCache();
        Set<DeadEnds.Step> dead = new HashSet<>();
        s.deadEnds = dead;
        PlanSettings c = s.copy();
        assertSame(s.guides, c.guides);
        assertSame(dead, c.deadEnds);
    }
}
