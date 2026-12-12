package io.github.svgbml.minepather.core.physics;

/** Axis-aligned box, like Minecraft's AABB. */
public record Box(double x0, double y0, double z0, double x1, double y1, double z1) {

    public static final Box FULL = new Box(0, 0, 0, 1, 1, 1);

    /** Box in pixels (0-16), like Block.box(). */
    public static Box px(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new Box(x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16);
    }

    public Box move(double dx, double dy, double dz) {
        return new Box(x0 + dx, y0 + dy, z0 + dz, x1 + dx, y1 + dy, z1 + dz);
    }

    public Box expandTowards(double dx, double dy, double dz) {
        double ax0 = x0, ay0 = y0, az0 = z0, ax1 = x1, ay1 = y1, az1 = z1;
        if (dx < 0) ax0 += dx; else if (dx > 0) ax1 += dx;
        if (dy < 0) ay0 += dy; else if (dy > 0) ay1 += dy;
        if (dz < 0) az0 += dz; else if (dz > 0) az1 += dz;
        return new Box(ax0, ay0, az0, ax1, ay1, az1);
    }

    public Box deflate(double d) {
        return new Box(x0 + d, y0 + d, z0 + d, x1 - d, y1 - d, z1 - d);
    }

    public boolean intersects(Box o) {
        return x0 < o.x1 && x1 > o.x0 && y0 < o.y1 && y1 > o.y0 && z0 < o.z1 && z1 > o.z0;
    }

    public double min(int axis) {
        return axis == 0 ? x0 : axis == 1 ? y0 : z0;
    }

    public double max(int axis) {
        return axis == 0 ? x1 : axis == 1 ? y1 : z1;
    }
}
