package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.plan.Goal;

import java.util.ArrayList;
import java.util.List;

/**
 * The checkpoint suggester: after a long #path, its rest spots (the route memory's platforms, those at the top of a
 * climb too) offered as checkpoints, so a long route can be run in parts.
 */
public final class Suggest {
    /** Only a route of at least this many ticks (30 s) gets suggestions. */
    public static final int MIN_TICKS = 600;
    /** No two suggestions, nor a suggestion and a checkpoint or the goal, within this many blocks. */
    public static final int MIN_APART = 16;

    private Suggest() {
    }

    /**
     * The first position of each platform section, in route order, when the path is {@link #MIN_TICKS} or longer;
     * one within {@link #MIN_APART} of the one kept before it, of a checkpoint in {@code have}, or of the goal
     * {@code last} (a block or near one; other goals stand for no spot) is skipped.
     */
    public static List<Goal.Block> checkpoints(List<Section> sections, int pathTicks, List<Goal.Block> have, Goal last) {
        List<Goal.Block> out = new ArrayList<>();
        if (pathTicks < MIN_TICKS) return out;
        Goal.Block goal = last instanceof Goal.Block b ? b : last instanceof Goal.Near n ? new Goal.Block(n.x(), n.y(), n.z()) : null;
        for (Section s : sections) {
            if (s.kind() != Section.Kind.PLATFORM && s.kind() != Section.Kind.TOP_PLATFORM || s.at().isEmpty()) continue;
            Section.Pos p = s.at().get(0);
            Goal.Block c = new Goal.Block(p.x(), p.y(), p.z());
            if (!out.isEmpty() && near(c, out.get(out.size() - 1)) || goal != null && near(c, goal)) continue;
            boolean byOne = false;
            for (Goal.Block h : have) byOne |= near(c, h);
            if (!byOne) out.add(c);
        }
        return out;
    }

    private static boolean near(Goal.Block a, Goal.Block b) {
        double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz <= (double) MIN_APART * MIN_APART;
    }
}
