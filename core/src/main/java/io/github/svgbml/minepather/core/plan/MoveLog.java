package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Every move a search simulated ({@link PlanSettings#moveLog}): what was known before it (its {@link #FEATURES}), what
 * came of it (the change in the guide's estimate, the ticks, failed or not), and whether it is on the path of the plan
 * the search built. For training a move order (python-sim/train_order.py). Shared by the searches it is given to: a
 * search hands over its rows when it ends. Kept in memory, or (with a writer) written as CSV rows and dropped.
 */
public final class MoveLog {
    /** The kinds of move Planner.moves offers. */
    public enum Kind { RUN, JUMP, EDGE_JUMP, SNEAK, AIR, SWIM_UP, CRAWL, STAND, PRESS, NEO, EDGE_NEO, EDGE_HOP, FINE_JUMP, BOOST, WIND, RIPTIDE }

    /**
     * The features known before a move is simulated, in order (see Planner.features): the player's state (ground,
     * water, climbing, in the air, speed, vertical speed, the guide's estimate h in hundreds of ticks, sprinting, the
     * crawling pose, against a wall), the move's yaw from the guide's downhill direction, from its next cell and from
     * the way the player moves (each 0 to 1, a half turn being 1; the "nan" ones say there is no such direction), the
     * guide's next step (how far, how much up, round a wall), the neo target (there is one, the yaw from it), the
     * move's keys (jump, sneak, an edge jump, its longest hold in 30ths, its turn in the air in 12ths), whether the node
     * is the search's first and its last tick held jump, the yaw from that tick's and from the goal's direction, whether
     * the yaw is the downhill one, the next cell's (or within 10 degrees of it) or the goal's, and the two first
     * offsets squared.
     */
    public static final List<String> FEATURES = List.of("ground", "water", "climb", "air", "speed", "vy", "h", "sprinting",
            "crawl", "wall", "down_nan", "off_down", "next_nan", "off_next", "off_vel", "next_dist", "next_dy", "bent",
            "neo", "off_neo", "jump", "sneak", "edge", "hold", "turn", "first", "last_jump", "off_last", "off_goal",
            "at_down", "at_next", "near_next", "at_goal", "off_down2", "off_next2");

    /** One simulated move. The steps are kept only in memory (not in CSV). */
    public static final class Row {
        public final Kind kind;
        public final double[] features;
        /** The child's h minus the parent's (NaN when the move failed), and its ticks (0 when failed). */
        public final double dh;
        public final int ticks;
        public final boolean failed;
        public final List<Inputs> steps;
        /** Whether the move is on the path of the plan its search built. */
        public boolean onPath;

        Row(Kind kind, double[] features, double dh, int ticks, boolean failed, List<Inputs> steps) {
            this.kind = kind;
            this.features = features;
            this.dh = dh;
            this.ticks = ticks;
            this.failed = failed;
            this.steps = steps;
        }
    }

    private final Writer out;
    private final List<Row> rows = new ArrayList<>();
    /** The share of off-path rows written (every n-th one, weighted by n), so a big dump stays a size numpy reads. */
    private final int everyNth;
    private int searches, negatives;
    private String label = "";

    /** Keeps every row in memory ({@link #rows}). */
    public MoveLog() {
        this(null, 1);
    }

    /** Writes the rows as CSV to {@code out}, a header first, and of the moves off the path only every n-th. */
    public MoveLog(Writer out, int everyNth) {
        this.out = out;
        this.everyNth = Math.max(1, everyNth);
        if (out != null) {
            StringBuilder sb = new StringBuilder("label,search,kind,on_path,failed,ticks,dh,weight");
            for (String f : FEATURES) sb.append(',').append(f);
            write(sb.append('\n').toString());
        }
    }

    /** The label of the rows the next searches hand over (the lab: the station's id). */
    public synchronized void label(String l) {
        label = l;
    }

    /** The rows kept, in the order the searches handed them over (each search's in the order it simulated them). */
    public synchronized List<Row> rows() {
        return List.copyOf(rows);
    }

    public synchronized int searches() {
        return searches;
    }

    static Row row(Kind kind, double[] features, double dh, int ticks, boolean failed, List<Inputs> steps) {
        return new Row(kind, features, dh, ticks, failed, steps);
    }

    /** A search's rows, once its path is marked. */
    synchronized void add(List<Row> search) {
        searches++;
        if (out == null) {
            rows.addAll(search);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Row r : search) {
            if (!r.onPath && negatives++ % everyNth != 0) continue;
            sb.append(label).append(',').append(searches).append(',').append(r.kind.name().toLowerCase(Locale.ROOT))
                    .append(',').append(r.onPath ? 1 : 0).append(',').append(r.failed ? 1 : 0).append(',').append(r.ticks)
                    .append(',').append(r.failed ? "" : num(r.dh)).append(',').append(r.onPath ? 1 : everyNth);
            for (double v : r.features) sb.append(',').append(num(v));
            sb.append('\n');
        }
        write(sb.toString());
    }

    private static String num(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e9) return String.valueOf((long) v);
        return String.format(Locale.ROOT, "%.4f", v);
    }

    private void write(String s) {
        try {
            out.write(s);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
