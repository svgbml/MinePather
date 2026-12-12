package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;

import java.util.List;
import java.util.TreeSet;

/** Compares collision shapes by the space they fill, however that space is split into boxes. */
public final class Shapes {
    private Shapes() {}

    /** True when both box lists cover exactly the same space (to within 1e-6). */
    public static boolean same(List<Box> a, List<Box> b) {
        double[][] cuts = new double[3][];
        for (int axis = 0; axis < 3; axis++) {
            TreeSet<Double> s = new TreeSet<>();
            for (Box x : a) { s.add(round(x.min(axis))); s.add(round(x.max(axis))); }
            for (Box x : b) { s.add(round(x.min(axis))); s.add(round(x.max(axis))); }
            cuts[axis] = s.stream().mapToDouble(Double::doubleValue).toArray();
        }
        // every cell between neighbouring cuts is either fully inside a shape or fully outside it
        for (int i = 0; i + 1 < cuts[0].length; i++)
            for (int j = 0; j + 1 < cuts[1].length; j++)
                for (int k = 0; k + 1 < cuts[2].length; k++) {
                    double x = (cuts[0][i] + cuts[0][i + 1]) / 2, y = (cuts[1][j] + cuts[1][j + 1]) / 2,
                            z = (cuts[2][k] + cuts[2][k + 1]) / 2;
                    if (inside(a, x, y, z) != inside(b, x, y, z)) return false;
                }
        return true;
    }

    private static boolean inside(List<Box> boxes, double x, double y, double z) {
        for (Box b : boxes) {
            if (x > b.x0() && x < b.x1() && y > b.y0() && y < b.y1() && z > b.z0() && z < b.z1()) return true;
        }
        return false;
    }

    private static double round(double v) {
        return Math.round(v * 1e6) / 1e6;
    }
}
