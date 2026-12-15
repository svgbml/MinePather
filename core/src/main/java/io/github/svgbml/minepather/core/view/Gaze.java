package io.github.svgbml.minepather.core.view;

import java.util.List;

/**
 * Where the camera looks while a goto runs. The keys need an exact yaw every tick, often jumping by tens of degrees;
 * the camera instead looks at the planned path a moment ahead, like a player watching where they're going, and turns
 * toward it at a speed that builds up and dies down rather than snapping. Pitch goes by the floors rather than the
 * path itself: from the floor under the player to the floor at that point, each the lowest the path gets within a
 * jump's length of time, so sprint jumping over flat ground leaves it still, as a player's would, while a ladder or a
 * long drop still turns it, slowly. Changes of a few degrees leave it where it is. The yaw is never wrapped: the game draws the frames between two ticks by
 * blending their raw yaw values, and a step from 179 to -179 would spin the view the long way round.
 */
public final class Gaze {
    /** Ticks ahead on the planned path the camera looks at (0.6 s: about 3.4 blocks at a sprint). */
    public static final int LOOK_AHEAD = 12;
    /** Fastest turn in degrees per tick, and how much that speed may change per tick. */
    public static final float MAX_YAW_SPEED = 14, YAW_ACCEL = 2.5f, MAX_PITCH_SPEED = 3, PITCH_ACCEL = 0.5f;
    /** A new pitch to aim at closer than this (degrees) to the last leaves the aim where it was. */
    public static final float PITCH_DEAD = 6;
    /** Ticks of path either side of a point whose lowest height counts as the floor there (a sprint jump takes 12). */
    public static final int FLOOR_WINDOW = 6;
    /** Furthest the camera looks down and up, in degrees. */
    public static final float MAX_DOWN = 50, MAX_UP = -40;
    /** Closer than this (blocks) a point ahead says little about direction: keep the last one. */
    static final double MIN_DISTANCE = 0.6;
    /** Sideways distance never counted as less than this when working out pitch, so a point right below doesn't tip the view straight down. */
    static final double MIN_PITCH_DISTANCE = 2;

    public float yaw, pitch;
    private float yawSpeed, pitchSpeed, targetYaw, targetPitch;

    public Gaze(float yaw, float pitch) {
        this.yaw = targetYaw = yaw;
        this.pitch = targetPitch = pitch;
    }

    /** How far ahead along the ground (blocks) the camera looks: about {@link #LOOK_AHEAD} ticks at a sprint. */
    public static final double LOOK_DISTANCE = 3.5;
    /** Most ticks ahead it looks, when going slowly (sneaking, climbing). */
    public static final int MAX_LOOK_AHEAD = 40;

    /**
     * The point the camera aims at: the first point of the path at least {@link #LOOK_DISTANCE} from where it is at
     * tick {@code now}, at most {@link #MAX_LOOK_AHEAD} ticks on, or its last point. Going by distance rather than
     * ticks keeps the aim far enough ahead when slow, where a point a few ticks on sits right by the feet and each
     * little side step swings the view.
     */
    public static double[] lookPoint(List<double[]> path, int now) {
        return path.get(lookIndex(path, now));
    }

    /** Where {@link #lookPoint} looks: the index of that point on the path. */
    public static int lookIndex(List<double[]> path, int now) {
        double[] from = path.get(Math.min(now, path.size() - 1));
        int last = Math.min(now + MAX_LOOK_AHEAD, path.size() - 1);
        for (int i = now + 1; i <= last; i++) {
            double[] q = path.get(i);
            if (Math.hypot(q[0] - from[0], q[2] - from[2]) >= LOOK_DISTANCE) return i;
        }
        return last;
    }

    /** The floor at point i of the path: the lowest the feet get within {@link #FLOOR_WINDOW} ticks of it. */
    public static double floorAt(List<double[]> path, int i) {
        double lo = Double.POSITIVE_INFINITY;
        for (int k = Math.max(0, i - FLOOR_WINDOW); k <= Math.min(path.size() - 1, i + FLOOR_WINDOW); k++) lo = Math.min(lo, path.get(k)[1]);
        return lo;
    }

    /**
     * Aims along the planned path from the player at (x, z), at tick {@code now} of it, eyes {@code eyeHeight} above the
     * feet: yaw at the point {@link #lookPoint} gives, pitch from the floor here to the floor there.
     */
    public void follow(double x, double z, double eyeHeight, List<double[]> path, int now) {
        int i = lookIndex(path, now);
        double[] at = path.get(i);
        double dx = at[0] - x, dz = at[2] - z, hd = Math.sqrt(dx * dx + dz * dz);
        if (hd >= MIN_DISTANCE) targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float p = pitchTo(floorAt(path, Math.min(now, path.size() - 1)) + eyeHeight, floorAt(path, i), hd);
        if (Math.abs(p - targetPitch) >= PITCH_DEAD) targetPitch = p;
    }

    /** Aims at a point from the eye; a point almost straight above or below keeps the yaw it had. */
    public void aim(double eyeX, double eyeY, double eyeZ, double[] at) {
        double dx = at[0] - eyeX, dz = at[2] - eyeZ, hd = Math.sqrt(dx * dx + dz * dz);
        if (hd >= MIN_DISTANCE) targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        targetPitch = pitchTo(eyeY, at[1], hd);
    }

    /** Pitch looking from eye height {@code eyeY} at height {@code y} a sideways distance {@code hd} away. */
    public static float pitchTo(double eyeY, double y, double hd) {
        float p = (float) Math.toDegrees(Math.atan2(eyeY - y, Math.max(hd, MIN_PITCH_DISTANCE)));
        return Math.max(MAX_UP, Math.min(MAX_DOWN, p));
    }

    /**
     * Looks level at once, and aims there: a sprint swim goes up or down as the view points (Player.travel), and plans
     * swim with the view level.
     */
    public void level() {
        pitch = targetPitch = 0;
        pitchSpeed = 0;
    }

    /** One tick toward the aim (the last one given). */
    public void step() {
        step(targetYaw, targetPitch);
    }

    /** One tick toward the given yaw and pitch. */
    public void step(float toYaw, float toPitch) {
        targetYaw = toYaw;
        targetPitch = toPitch;
        float yawErr = wrap(toYaw - yaw);
        yawSpeed = approach(yawSpeed, yawErr, MAX_YAW_SPEED, YAW_ACCEL);
        yaw += yawSpeed;
        pitchSpeed = approach(pitchSpeed, toPitch - pitch, MAX_PITCH_SPEED, PITCH_ACCEL);
        pitch += pitchSpeed;
    }

    /**
     * The next turn speed: as fast as allowed while there's still room to slow down before the target, changed by at
     * most {@code accel} from the last.
     */
    private static float approach(float speed, float err, float max, float accel) {
        float a = Math.abs(err);
        // braking by accel each tick from speed v covers about v^2 / (2 accel) + v / 2 degrees
        float stoppable = accel * (float) (Math.sqrt(0.25 + 2 * a / accel) - 0.5);
        float want = Math.signum(err) * Math.min(Math.min(max, stoppable), a);
        float next = speed + Math.max(-accel, Math.min(accel, want - speed));
        // never past the target: the last bit closes the gap exactly
        if (Math.abs(next) > a && Math.signum(next) == Math.signum(err)) next = err;
        return next;
    }

    private static float wrap(float d) {
        d %= 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
