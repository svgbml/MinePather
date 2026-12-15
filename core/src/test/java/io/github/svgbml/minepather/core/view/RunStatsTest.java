package io.github.svgbml.minepather.core.view;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RunStatsTest {
    private static final String W = "world:test";

    /** A tick on foot, moving. */
    private static void at(RunStats r, double y, boolean ground, float health) {
        r.tick(W, y, ground, false, false, false, 0.2, health);
    }

    @Test
    void aJumpIsALandingAfterARise() {
        RunStats r = new RunStats();
        at(r, 64, true, 20);
        double[] arc = {64.42, 64.75, 65.0, 65.17, 65.24, 65.17, 65.0, 64.75, 64.42};
        for (double y : arc) at(r, y, false, 20);
        at(r, 64, true, 20);
        at(r, 64, true, 20);
        assertEquals(1, r.of(W).jumps());
        // a hop of 2 ticks in the air isn't one
        at(r, 64.2, false, 20);
        at(r, 64.1, false, 20);
        at(r, 64, true, 20);
        assertEquals(1, r.of(W).jumps());
    }

    @Test
    void aStepDownIsNoJump() {
        RunStats r = new RunStats();
        at(r, 64, true, 20);
        for (double y : new double[]{63.92, 63.77, 63.55, 63.27}) at(r, y, false, 20);
        at(r, 63, true, 20);
        assertEquals(0, r.of(W).jumps());
        assertEquals(0, r.of(W).falls());
    }

    @Test
    void aFallTakesHealth() {
        RunStats r = new RunStats();
        at(r, 69, true, 20);
        for (double y = 68.9; y > 64; y -= 0.6) at(r, y, false, 20);
        at(r, 64, true, 20);
        at(r, 64, true, 16); // the damage shows a tick later
        assertEquals(1, r.of(W).falls());
        at(r, 64, true, 16);
        assertEquals(1, r.of(W).falls());
        // the same drop with no health lost, and into water: no fall
        at(r, 69, true, 16);
        for (double y = 68.9; y > 64; y -= 0.6) at(r, y, false, 16);
        at(r, 64, true, 16);
        at(r, 64, true, 16);
        for (double y = 68.9; y > 64; y -= 0.6) at(r, y, false, 16);
        r.tick(W, 64, false, true, false, false, 0.2, 12);
        r.tick(W, 63.9, false, true, false, false, 0.2, 12);
        assertEquals(1, r.of(W).falls());
    }

    @Test
    void footTimeLeavesFlyingOut() {
        RunStats r = new RunStats();
        at(r, 64, true, 20);
        at(r, 64, true, 20);
        r.tick(W, 64, true, false, false, false, 0, 20); // standing still
        r.tick(W, 70, false, false, false, true, 0.5, 20); // flying
        r.tick(W, 60, false, true, false, false, 0.2, 20); // swimming
        r.tick(W, 61, false, false, true, false, 0.1, 20); // a ladder: on foot
        assertEquals(3, r.of(W).footTicks());
    }

    @Test
    void perWorld() {
        RunStats r = new RunStats();
        r.route(W);
        r.route(W);
        r.route("server:other");
        r.hardest(W, 0.4);
        r.hardest(W, 0.81);
        r.hardest(W, 0.5);
        assertEquals(2, r.of(W).routes());
        assertEquals(0.81, r.of(W).hardest(), 1e-9);
        assertEquals(1, r.of("server:other").routes());
        assertEquals(0, r.of("world:none").routes());
        assertEquals(3, r.all().routes());
        assertEquals(0.81, r.all().hardest(), 1e-9);
        JsonObject o = new JsonObject();
        r.write(o);
        RunStats back = RunStats.read(o);
        assertEquals(r.of(W), back.of(W));
        assertEquals(r.of("server:other"), back.of("server:other"));
    }

    @Test
    void readsTheOldFormat() {
        assertEquals(new RunStats.Totals(0, 0, 0, 0, 0), RunStats.read(new JsonObject()).of(W));
        JsonObject o = JsonParser.parseString("{\"runs\": {\"" + W + "\": {\"routes\": 3, \"jumps\": \"many\", \"falls\": 2,"
                + " \"hardest\": 0.5}, \"bad\": 4}}").getAsJsonObject();
        assertEquals(new RunStats.Totals(3, 0, 2, 0, 0.5), RunStats.read(o).of(W));
        assertEquals(new RunStats.Totals(0, 0, 0, 0, 0), RunStats.read(JsonParser.parseString("{\"runs\": 1}").getAsJsonObject()).of(W));
    }
}
