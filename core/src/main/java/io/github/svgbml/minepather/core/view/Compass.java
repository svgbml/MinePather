package io.github.svgbml.minepather.core.view;

/** Where a mark goes on the compass bar: how far left or right of the way you face a spot lies. */
public final class Compass {
    private Compass() {
    }

    /**
     * Degrees from {@code yaw} (the way the camera faces, in Minecraft's yaw: 0 faces +z, 90 faces −x) to the bearing
     * of (dx, dz), wrapped to (−180, 180]. Positive is to the right, as the coach's "Turn right" is.
     */
    public static float offset(float yaw, double dx, double dz) {
        double bearing = Math.toDegrees(Math.atan2(-dx, dz));
        double d = (bearing - yaw) % 360;
        if (d > 180) d -= 360;
        if (d <= -180) d += 360;
        return (float) d;
    }
}
