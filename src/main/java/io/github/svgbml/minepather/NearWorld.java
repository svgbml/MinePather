package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * A small copy of the blocks around the player, for the HUD parts that run the physics near you outside a goto (the
 * fall warning, the stats panel, the landing predictor): x and z ± {@link #XZ}, y from the feet {@link #DOWN} down to {@link #UP} up. It is remade every
 * {@link #EVERY} ticks, or at once when the player is {@link #MOVED} blocks from where it was made, and only kept
 * while a part that reads it is on. Unloaded chunks read as air.
 */
final class NearWorld {
    private NearWorld() {
    }

    static final int XZ = 6, DOWN = 64, UP = 6, EVERY = 10;
    static final double MOVED = 3;

    private static Snapshot snap;
    private static ClientLevel level;
    private static int age;
    private static double mx, my, mz;

    /** Whether a part that reads the copy is on. */
    static boolean needed() {
        return Hud.on("falls") || Hud.on("stats") || Hud.on("landing");
    }

    /** Every tick: drops the copy when nothing reads it, else remakes it when it is old or the player moved away. */
    static void tick(Minecraft mc) {
        if (!needed() || mc.player == null || mc.level == null) {
            snap = null;
            level = null;
            return;
        }
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        age++;
        double dx = x - mx, dy = y - my, dz = z - mz;
        if (snap != null && level == mc.level && age < EVERY && dx * dx + dy * dy + dz * dz < MOVED * MOVED) return;
        int bx = Compat.blockX(mc.player), by = Compat.blockY(mc.player), bz = Compat.blockZ(mc.player);
        snap = new Snapshot(mc.level, bx - XZ, by - DOWN, bz - XZ, bx + XZ, by + UP, bz + XZ);
        level = mc.level;
        age = 0;
        mx = x;
        my = y;
        mz = z;
    }

    /** The copy, or null when there is none. */
    static World world() {
        return snap == null ? null : snap.world;
    }
}
