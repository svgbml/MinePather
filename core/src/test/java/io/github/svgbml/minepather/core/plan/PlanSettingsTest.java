package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanSettingsTest {

    /**
     * Damage allowed 2: bare a drop of 5 (ceil(fd - 3) = 2); Feather Falling IV (0.52) 6 (3 * 0.52 = 1.56, counted as 2);
     * with Protection 16 on top (0.2) 13 (10 * 0.2 = 2).
     */
    @Test
    void reductionRaisesTheSafeDrop() {
        PlanSettings s = new PlanSettings();
        s.maxFallDamagePerJump = 2;
        assertEquals(5, s.maxSafeDrop(20), 1e-9);
        assertEquals(5, s.maxSafeDrop(20, 1.0F), 1e-9);
        assertEquals(6, s.maxSafeDrop(20, 0.52F), 1e-9);
        assertEquals(13, s.maxSafeDrop(20, 0.2F), 1e-9);
        s.maxFallDamagePerJump = 0; // the default: no damage at all, which no armour makes more of
        assertEquals(3, s.maxSafeDrop(20, 0.2F), 1e-9);
    }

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

    @Test
    void copyKeepsThreads() {
        PlanSettings s = new PlanSettings();
        assertEquals(1, s.threads, "one thread unless asked: the course and the lab");
        s.threads = 3;
        assertEquals(3, s.copy().threads);
    }

    /** The item flags (phase 12) are off unless the client turns them on, and a copy keeps each. */
    @Test
    void copyKeepsTheItemFlags() {
        PlanSettings s = new PlanSettings();
        assertFalse(s.eat || s.drink || s.windCharges || s.riptide || s.bucket || s.pearls, "all off by default");
        s.eat = s.drink = s.windCharges = s.riptide = s.bucket = s.pearls = true;
        PlanSettings c = s.copy();
        assertTrue(c.eat && c.drink && c.windCharges && c.riptide && c.bucket && c.pearls);
        s.drink = false;
        assertTrue(s.copy().eat);
        assertFalse(s.copy().drink);
    }
}
