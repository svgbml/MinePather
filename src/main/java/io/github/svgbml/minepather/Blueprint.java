package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.lab.Build;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * A build to place by hand (#generate): yellow outlines on the blocks still to place, and "34 of 56 blocks placed"
 * over the start. Checked against the world every {@link #EVERY} ticks; once every block is in, what was waiting runs.
 */
final class Blueprint {
    private Blueprint() {
    }

    static final int EVERY = 20;
    /** Outlines are drawn on the missing blocks this near the camera. */
    static final int REACH = 48;

    private static List<Build.Block> blocks = List.of();
    /** The blocks still to place (absolute), as of the last check. */
    static List<Build.Block> missing = List.of();
    static int placed;
    private static double[] start;
    private static Runnable then;
    private static ClientLevel level;
    private static int ticks;

    /** Shows b moved by origin as a blueprint; {@code then} once all of it is built. */
    static void show(Build b, int[] origin, Runnable then) {
        Build at = b.moved(origin[0], origin[1], origin[2]);
        List<Build.Block> want = new ArrayList<>();
        for (Build.Block k : at.blocks()) if (!k.state().name.equals("air")) want.add(k);
        blocks = List.copyOf(want);
        missing = blocks;
        placed = 0;
        start = at.start().clone();
        Blueprint.then = then;
        level = Minecraft.getInstance().level;
        ticks = EVERY - 1; // the first check on the next tick
    }

    static void clear() {
        blocks = List.of();
        missing = List.of();
        start = null;
        then = null;
        level = null;
    }

    static boolean on() {
        return start != null;
    }

    static int total() {
        return blocks.size();
    }

    /** Where its count goes: over the start. */
    static double[] labelAt() {
        return start == null ? null : new double[]{start[0], start[1] + 2.3, start[2]};
    }

    static String label() {
        return placed + " of " + blocks.size() + " blocks placed";
    }

    /** Every tick: every {@link #EVERY}, what is still missing; all in runs what was waiting. Another world drops it. */
    static void tick(Minecraft mc) {
        if (start == null) return;
        if (mc.level != level) {
            clear();
            return;
        }
        if (++ticks < EVERY) return;
        ticks = 0;
        List<Build.Block> left = new ArrayList<>();
        for (Build.Block k : blocks) if (!placed(mc.level, k)) left.add(k);
        missing = List.copyOf(left);
        placed = blocks.size() - left.size();
        if (!left.isEmpty()) return;
        Runnable r = then;
        clear();
        if (r != null) r.run();
    }

    /** Whether the world has k's block (by name; water also as a bubble column). Unloaded chunks aren't built. */
    private static boolean placed(ClientLevel lvl, Build.Block k) {
        if (!Compat.loaded(lvl, k.x() >> 4, k.z() >> 4)) return false;
        String got = Snapshot.name(lvl.getBlockState(new BlockPos(k.x(), k.y(), k.z())));
        String want = "minecraft:" + k.state().name;
        return got.equals(want) || want.equals("minecraft:water") && got.equals("minecraft:bubble_column");
    }
}
