package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Shapes;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Checks the built-in shape library (used for hand-built test worlds and the offline lab) against the
 * game's own collision shape of every block state. The mod itself always uses the game's shapes.
 */
final class HitboxScan {
    int states, matched, skipped;
    final List<String> mismatches = new ArrayList<>();

    HitboxScan run() {
        World empty = new World();
        for (Block block : Compat.blocks()) {
            for (var st : block.getStateDefinition().getPossibleStates()) {
                states++;
                String name = Snapshot.name(st);
                // shapes that move with the position (bamboo, dripstone) or depend on the player
                if (Compat.hasOffset(st) || Blocks.CONTEXT_SHAPES.contains(name.replace("minecraft:", ""))) {
                    skipped++;
                    continue;
                }
                Map<String, String> props = Snapshot.props(st);
                List<Box> game = Snapshot.boxes(st, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                List<Box> ours = Blocks.collision(empty, 0, 0, 0, new BlockState(name, props, null), null);
                if (Shapes.same(game, ours)) matched++;
                else mismatches.add(name + props + "\n    game: " + fmt(game) + "\n    ours: " + fmt(ours));
            }
        }
        return this;
    }

    void write(Path file) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "%d block states: %d match, %d differ, %d skipped (offset or player-dependent)%n%n",
                states, matched, mismatches.size(), skipped));
        for (String m : mismatches) sb.append(m).append("\n");
        Files.createDirectories(file.getParent());
        Files.writeString(file, sb.toString());
    }

    /** Boxes in pixels, like Block.box(). */
    private static String fmt(List<Box> boxes) {
        if (boxes.isEmpty()) return "none";
        StringBuilder sb = new StringBuilder();
        for (Box b : boxes) {
            sb.append(String.format(Locale.ROOT, "[%s %s %s - %s %s %s] ", px(b.x0()), px(b.y0()), px(b.z0()),
                    px(b.x1()), px(b.y1()), px(b.z1())));
        }
        return sb.toString().trim();
    }

    private static String px(double v) {
        double p = Math.round(v * 16 * 1000) / 1000.0;
        return p == Math.rint(p) ? String.valueOf((long) p) : String.valueOf(p);
    }
}
