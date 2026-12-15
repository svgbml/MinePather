package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.view.Trail;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Breadcrumbs (core Trail): where you walked this session, drawn as a faint line (#looks trail), and the spot #back
 * goes to: where you were before the last teleport, or where you died. Kept in memory only; a new world (another
 * save or server) starts it again.
 */
final class Breadcrumbs {
    static final Trail trail = new Trail();
    /** Dead last tick: the death is noted once. */
    private static boolean dead;
    /** Where you died last, to tell a death from a teleport in messages. */
    private static Trail.Spot died;
    private static String world;

    private Breadcrumbs() {
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        String w = Config.world(mc);
        if (w != null && !w.equals(world)) {
            // another world: the spots of the last one mean nothing here
            if (world != null) clear();
            world = w;
        }
        String dim = Compat.dimension(mc.level);
        var p = mc.player;
        if (p.isDeadOrDying()) {
            if (!dead) {
                trail.died(dim, p.getX(), p.getY(), p.getZ());
                died = trail.back();
            }
            dead = true;
            return;
        }
        dead = false;
        trail.tick(dim, p.getX(), p.getY(), p.getZ());
    }

    static void clear() {
        trail.clear();
        died = null;
    }

    /** The trail's runs in the level's dimension. */
    static List<List<double[]>> runs(Minecraft mc) {
        return mc.level == null ? List.of() : trail.runs(Compat.dimension(mc.level));
    }

    /** Whether #back's spot is where you died (else it's where a teleport took you from). */
    static boolean backIsDeath() {
        Trail.Spot b = trail.back();
        return b != null && b.equals(died);
    }
}
