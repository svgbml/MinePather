package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.MapNotes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.List;

/**
 * Map notes (core MapNotes, kept in the config per world and dimension): #note pins a text to the block looked at,
 * and the nearest notes show over their blocks. The list drawn is worked out once a second, not every frame.
 */
final class Notes {
    /** The notes drawn: at most this many, within this many blocks. */
    static final int SHOWN = 32, REACH = 48;
    /** The notes to draw now. */
    static List<MapNotes.Note> shown = List.of();
    private static int clock;

    private Notes() {
    }

    /** The world and dimension the notes here belong to, null outside a world. */
    static String place(Minecraft mc) {
        String w = Config.world(mc);
        return w == null || mc.level == null ? null : w + "|" + Compat.dimension(mc.level);
    }

    static void tick(Minecraft mc) {
        if (++clock < 20) return;
        clock = 0;
        String place = place(mc);
        if (place == null || mc.player == null) {
            shown = List.of();
            return;
        }
        List<MapNotes.Note> near = new java.util.ArrayList<>();
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        for (MapNotes.Note n : Config.notes.near(place, x, y, z, SHOWN))
            if (MapNotes.dist2(n, x, y, z) <= REACH * REACH) near.add(n);
        shown = near;
    }

    /** The block looked at (the block hit, not the spot on it), null when none. */
    static BlockPos lookedAt(Minecraft mc) {
        var hit = FreecamMod.eye(mc).pick(MinePatherClient.LOOK_REACH, Compat.partialTick(mc), false);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult b) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK)
            return null;
        return b.getBlockPos();
    }

    /** Draws again from the next tick on (after a change). */
    static void refresh() {
        clock = 19;
    }
}
