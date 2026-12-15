package io.github.svgbml.minepather.core.view;

import java.util.List;

/**
 * The route flythrough's camera: it follows a path (feet positions, one a tick) from 4 blocks behind and 3 above, at 8
 * blocks a second, looking at the route 1 block over the feet. "Behind" is back along the route's heading, the
 * horizontal direction from {@link #WINDOW} blocks of path back to as many ahead, eased so a corner swings the camera
 * round instead of snapping it; a ladder, which has no horizontal direction, keeps the last heading. "Above" is over
 * the route's floor, the lowest point within {@link #FLOOR_WINDOW} blocks of path either side, eased too, so a jump's arc
 * doesn't bob the camera while a step up or a drop moves it. Yaw and pitch as Minecraft's: degrees, yaw 0 looks toward
 * +z, pitch positive looks down. The lengths and floors are worked out once; a step is a binary search and a few
 * array reads.
 */
public final class Flythrough {
    /** Blocks a second; blocks behind and above; how far over the feet it looks; the floor and heading window. */
    public static final double SPEED = 8, BACK = 4, UP = 3, LOOK_UP = 1, WINDOW = 2;
    /**
     * The floor window, blocks of path either side: 3, not 2, because a sprint jump's way up is about 2.6 blocks of
     * path, so a window of 2 lifts the floor at the top of the arc and bobs the camera.
     */
    public static final double FLOOR_WINDOW = 3;
    /** How fast the heading and the floor height follow: the part left after t seconds is exp(-rate * t). */
    public static final double TURN_RATE = 2.5, RISE_RATE = 3;
    /** Scrolling keeps the speed within these, blocks a second. */
    public static final double MIN_SPEED = 1, MAX_SPEED = 64;
    /** Under this much horizontal path within the window, the route has no heading there (a ladder). */
    private static final double NO_HEADING = 0.2;

    /**
     * Where the camera is. {@code x, y, z} are its eyes; {@code point} the route point it follows (feet);
     * {@code heading} the eased heading as a yaw; {@code step} the last path index at or before {@code point}.
     */
    public record Pose(double x, double y, double z, float yaw, float pitch, double[] point, float heading, int step) {
    }

    private final List<double[]> path;
    private final double[] cum;
    /** The floor under each path point: the lowest y within FLOOR_WINDOW blocks of path either side. */
    private final double[] floor;
    private final double length;
    private double along, speed = SPEED;
    /** The eased heading (radians, as a yaw) and floor height. */
    private double heading, ground;
    private Pose pose;

    public Flythrough(List<double[]> path) {
        this.path = List.copyOf(path);
        this.cum = RouteLine.lengths(this.path);
        this.length = cum.length == 0 ? 0 : cum[cum.length - 1];
        this.floor = floors();
        if (cum.length == 0) {
            pose = new Pose(0, 0, 0, 0, 0, new double[3], 0, 0);
            return;
        }
        Double h = headingAt(0);
        heading = h == null ? 0 : h;
        ground = floorAt(0);
        pose = make();
    }

    private double[] floors() {
        int n = cum.length;
        double[] out = new double[n];
        int lo = 0, hi = 0;
        // a monotone deque of indices with rising y over the window [cum[i] - W, cum[i] + W]
        int[] dq = new int[Math.max(1, n)];
        int head = 0, tail = 0;
        for (int i = 0; i < n; i++) {
            while (hi < n && cum[hi] - cum[i] <= FLOOR_WINDOW + 1e-9) {
                while (tail > head && path.get(dq[tail - 1])[1] >= path.get(hi)[1]) tail--;
                dq[tail++] = hi++;
            }
            while (cum[i] - cum[lo] > FLOOR_WINDOW + 1e-9) lo++;
            while (dq[head] < lo) head++;
            out[i] = path.get(dq[head])[1];
        }
        return out;
    }

    /** The last index whose length is at most {@code s}. */
    private int index(double s) {
        int lo = 0, hi = cum.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (cum[mid] <= s) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    /** The path point {@code s} blocks along (kept on the path). */
    private double[] at(double s) {
        s = Math.max(0, Math.min(length, s));
        int i = index(s);
        if (i >= cum.length - 1) return path.get(cum.length - 1).clone();
        double seg = cum[i + 1] - cum[i];
        double t = seg < 1e-12 ? 0 : (s - cum[i]) / seg;
        double[] a = path.get(i), b = path.get(i + 1);
        return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private double floorAt(double s) {
        s = Math.max(0, Math.min(length, s));
        int i = index(s);
        if (i >= cum.length - 1) return floor[cum.length - 1];
        double seg = cum[i + 1] - cum[i];
        double t = seg < 1e-12 ? 0 : (s - cum[i]) / seg;
        return floor[i] + (floor[i + 1] - floor[i]) * t;
    }

    /** The route's heading (radians, as a yaw) at {@code s}, or null where it has none (a ladder). */
    private Double headingAt(double s) {
        double[] a = at(s - WINDOW), b = at(s + WINDOW);
        double dx = b[0] - a[0], dz = b[2] - a[2];
        if (Math.hypot(dx, dz) < NO_HEADING) return null;
        return Math.atan2(-dx, dz);
    }

    private Pose make() {
        double[] p = at(along);
        double sin = Math.sin(heading), cos = Math.cos(heading);
        // yaw h faces (-sin h, cos h): behind is the opposite
        double x = p[0] + sin * BACK, z = p[2] - cos * BACK, y = ground + UP;
        double dx = p[0] - x, dy = p[1] + LOOK_UP - y, dz = p[2] - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        return new Pose(x, y, z, yaw, pitch, p, (float) Math.toDegrees(heading), index(Math.min(along, length)));
    }

    /** Flies on {@code seconds} (0 while paused) and gives the new pose. */
    public Pose step(double seconds) {
        if (seconds <= 0 || cum.length == 0) return pose;
        along = Math.min(length, along + speed * seconds);
        Double h = headingAt(along);
        if (h != null) {
            double d = h - heading;
            d = Math.IEEEremainder(d, 2 * Math.PI);
            heading += d * (1 - Math.exp(-TURN_RATE * seconds));
        }
        ground += (floorAt(along) - ground) * (1 - Math.exp(-RISE_RATE * seconds));
        pose = make();
        return pose;
    }

    public Pose pose() {
        return pose;
    }

    /** Whether it reached the end (a path under 1 block long is done at once). */
    public boolean done() {
        return length < 1 || along >= length;
    }

    public double length() {
        return length;
    }

    /** How long the whole flight takes at the current speed. */
    public double seconds() {
        return length / speed;
    }

    public double along() {
        return along;
    }

    public double speed() {
        return speed;
    }

    /** Sets the speed, kept within MIN_SPEED..MAX_SPEED. */
    public void speed(double s) {
        speed = Math.max(MIN_SPEED, Math.min(MAX_SPEED, s));
    }
}
