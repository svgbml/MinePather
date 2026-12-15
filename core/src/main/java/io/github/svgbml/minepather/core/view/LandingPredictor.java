package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;

/**
 * Where a jump under way will come down (the landing predictor): a copy of the player in the air, played on with
 * the keys held now, by the physics' own rules.
 */
public final class LandingPredictor {
    private LandingPredictor() {
    }

    /**
     * Ticks a copy of {@code now} with {@code held} until it is on the ground, in water or on a climbable: {x, y, z,
     * damage} there, damage being the fall damage (half-hearts) taken on the way; null when it is still in the air
     * after {@code maxTicks}.
     */
    public static double[] land(PlayerSim now, Inputs held, int maxTicks) {
        PlayerSim p = now.copy();
        int before = p.totalFallDamage;
        for (int k = 0; k < maxTicks; k++) {
            p.tick(held);
            if (p.onGround || p.inWater || p.onClimbable()) return new double[]{p.x, p.y, p.z, p.totalFallDamage - before};
        }
        return null;
    }
}
