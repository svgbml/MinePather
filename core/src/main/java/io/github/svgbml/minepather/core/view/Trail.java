package io.github.svgbml.minepather.core.view;

import java.util.ArrayList;
import java.util.List;

/**
 * Breadcrumbs: where you walked, a point every {@link #EVERY} ticks in a ring of the last {@link #SIZE}, split into
 * runs at teleports so no line is drawn across the map. A teleport is a step of more than {@link #JUMP} blocks between
 * two ticks (more than an elytra or a trident covers) or a change of dimension; the spot before it is kept for #back,
 * as is where you died.
 */
public final class Trail {
    public static final int SIZE = 2000, EVERY = 10;
    public static final double JUMP = 8;

    /** A spot #back can go to. */
    public record Spot(String dimension, double x, double y, double z) {
    }

    private final String[] dims = new String[SIZE];
    private final double[][] points = new double[SIZE][];
    private final int[] runOf = new int[SIZE];
    /** The next slot of the ring, and how many are kept. */
    private int at, kept;
    private int run, ticks;
    private String lastDim;
    private double lx, ly, lz;
    /** After a death: the next tick starts a new run without counting as a teleport. */
    private boolean broken;
    private Spot back;

    /** Every tick: the feet where they are now. */
    public void tick(String dimension, double x, double y, double z) {
        if (lastDim != null) {
            double dx = x - lx, dy = y - ly, dz = z - lz;
            boolean teleport = !dimension.equals(lastDim) || dx * dx + dy * dy + dz * dz > JUMP * JUMP;
            if (broken || teleport) {
                if (!broken) back = new Spot(lastDim, lx, ly, lz);
                run++;
                ticks = 0;
            }
        }
        broken = false;
        lastDim = dimension;
        lx = x;
        ly = y;
        lz = z;
        if (ticks++ % EVERY != 0) return;
        dims[at] = dimension;
        points[at] = new double[]{x, y, z};
        runOf[at] = run;
        at = (at + 1) % SIZE;
        kept = Math.min(SIZE, kept + 1);
    }

    /** You died here: #back goes here, and the line breaks (the respawn is no teleport). */
    public void died(String dimension, double x, double y, double z) {
        back = new Spot(dimension, x, y, z);
        broken = true;
    }

    /** The kept points of that dimension, oldest first, split at teleports. */
    public List<List<double[]>> runs(String dimension) {
        List<List<double[]>> out = new ArrayList<>();
        List<double[]> cur = null;
        int curRun = -1;
        for (int i = 0; i < kept; i++) {
            int k = (at - kept + i + SIZE) % SIZE;
            if (!dimension.equals(dims[k])) {
                cur = null;
                continue;
            }
            if (cur == null || runOf[k] != curRun) {
                cur = new ArrayList<>();
                out.add(cur);
                curRun = runOf[k];
            }
            cur.add(points[k]);
        }
        return out;
    }

    /** The spot before the last teleport, or where you last died; null when neither happened. */
    public Spot back() {
        return back;
    }

    public void clear() {
        java.util.Arrays.fill(dims, null);
        java.util.Arrays.fill(points, null);
        at = 0;
        kept = 0;
        ticks = 0;
        lastDim = null;
        broken = false;
        back = null;
    }
}
