package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;

/** Stand with your feet in block (x, y, z), like the coordinates F3 shows. */
public record Goal(int x, int y, int z) {
    public boolean reached(PlayerSim p) {
        return p.bx() == x && p.by() == y && p.bz() == z && (p.onGround || p.inWater || p.onClimbable());
    }

    @Override
    public String toString() {
        return x + " " + y + " " + z;
    }
}
