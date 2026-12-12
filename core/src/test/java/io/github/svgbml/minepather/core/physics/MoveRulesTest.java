package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The version switches of {@link MoveRules}, each on a case where the versions' own code gives different answers. */
class MoveRulesTest {
    @Test
    void versionNumbers() {
        assertEquals(1605, MoveRules.number("1.16.5"));
        assertEquals(2000, MoveRules.number("1.20"));
        assertEquals(2111, MoveRules.number("1.21.11"));
        assertEquals(9999, MoveRules.number("26.1"));
    }

    /** Falling beside a 1-block ledge: 1.20.1 steps up from where the tick began, 1.21 only from the floor it lands on. */
    @Test
    void stepUpWhileLanding() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone").fill(1, 0, -3, 3, 0, 3, "stone");
        assertEquals(1.0, landBesideLedge(w, "1.20.1"), 1e-6); // lifted 0.6F, snapped down to within 1e-7
        assertEquals(1.0, landBesideLedge(w, "1.20.6"), 1e-6);
        assertEquals(0.0, landBesideLedge(w, "1.21.1"), 1e-9);
        assertEquals(0.0, landBesideLedge(w, "1.21.11"), 1e-9);
    }

    private static double landBesideLedge(World w, String version) {
        PlayerSim p = new PlayerSim(w, 0.69, 0.4, 0.5, 0);
        p.rules = MoveRules.of(version);
        p.vx = 0.2;
        p.vy = -0.45;
        p.tick(Inputs.none(0));
        return p.y;
    }

    /** Before 1.20 friction comes from the block under the centre: over the edge of ice, that's air. */
    @Test
    void frictionBlockAtAnEdge() {
        World w = new World().set(0, -1, 0, "ice");
        PlayerSim now = new PlayerSim(w, 1.2, 0, 0.5, 0);
        assertArrayEquals(new int[]{0, -1, 0}, now.onPos(PlayerSim.OFF_MOVEMENT));
        MoveRules.current = MoveRules.of("1.19.4");
        try {
            PlayerSim old = new PlayerSim(w, 1.2, 0, 0.5, 0);
            assertArrayEquals(new int[]{1, -1, 0}, old.onPos(PlayerSim.OFF_MOVEMENT));
        } finally {
            MoveRules.current = MoveRules.of("1.20.1");
        }
    }

    /** 1.21.5+ maps the keys onto a square: straight keys come out as before, diagonals a hair shorter. */
    @Test
    void squaredInput() {
        assertEquals(0.98F, PlayerSim.squareInput(0, 1, false, false)[1]);
        assertEquals(1F * 0.3F * 0.98F, PlayerSim.squareInput(0, 1, true, false)[1]);
        assertEquals(0.7071067094802856, (double) PlayerSim.squareInput(1, 1, false, false)[0]);
        assertEquals(0F, PlayerSim.squareInput(0, 0, false, false)[0]);
    }

    /** 1.21.11's sine by double angle agrees with the float one at right angles. */
    @Test
    void doubleSine() {
        float r = 90 * Mth.DEG;
        assertEquals(Mth.sin(r), Mth.sin((double) r), 1e-4);
        assertEquals(Mth.cos(r), Mth.cos((double) r), 1e-4);
    }
}
