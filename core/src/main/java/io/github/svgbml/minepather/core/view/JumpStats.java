package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.util.List;

/**
 * Parkour numbers for the jumps a player makes (the stats overlay), fed the player's feet every tick. A jump is a
 * tick off the ground going up, then a tick on the ground again, as {@link Jumps} counts one: take-off is the last
 * tick on the ground, landing the first one back. The offsets are measured from the edges of the blocks under the
 * player's box (a block's edges, not its shape's), along the jump's main horizontal axis.
 */
public final class JumpStats {
    /** Half the player's width. */
    static final double HALF = 0.3;
    /** A jump longer than this (ticks) or further (blocks) is a fall, a flight or a teleport: no stats. */
    static final int MAX_AIR = 100;
    static final double MAX_DISTANCE = 8;

    /**
     * One jump: {@code speed}, blocks a tick into the take-off point; {@code takeoffOffset}, from the far edge of the
     * floor you took off from to the box's back edge (positive: you jumped that much before the last spot you could
     * still stand on); {@code landingOffset}, from the near edge of the floor you landed on to the box's front edge
     * (positive: you made it by that much); {@code angle}, the yaw at take-off (±180); {@code airTicks}, landing tick
     * − take-off tick; {@code margin}, the box's smallest overlap with the landing floor on either axis.
     */
    public record Stats(double speed, double takeoffOffset, double landingOffset, float angle, int airTicks, double margin) {
    }

    /** The feet the tick before and the one before that, and whether the tick before was on the ground. */
    private double px = Double.NaN, py, pz, ppx = Double.NaN, ppz;
    private boolean wasGround;
    /** The jump under way: its take-off feet, speed, yaw, the floor under it ({x0, z0, x1, z1}), and ticks since. */
    private boolean inJump;
    private double tx, ty, tz, speed;
    private float yaw;
    private int[] floor;
    private int air;

    /**
     * Feeds one tick: the feet now, whether they are on the ground, and the yaw. Returns the jump's stats on the tick
     * it lands, else null.
     */
    public Stats tick(World w, double x, double y, double z, boolean onGround, float yaw) {
        Stats out = null;
        if (inJump) {
            air++;
            if (onGround) {
                inJump = false;
                out = landed(w, x, y, z);
            } else if (air > MAX_AIR) {
                inJump = false;
            }
        } else if (wasGround && !onGround && !Double.isNaN(px) && y > py) {
            int[] f = floor(w, px, py, pz);
            if (f != null) {
                inJump = true;
                tx = px;
                ty = py;
                tz = pz;
                speed = Double.isNaN(ppx) ? 0 : Math.hypot(px - ppx, pz - ppz);
                this.yaw = wrap(yaw);
                floor = f;
                air = 1;
            }
        }
        ppx = px;
        ppz = pz;
        px = x;
        py = y;
        pz = z;
        wasGround = onGround;
        return out;
    }

    private Stats landed(World w, double x, double y, double z) {
        int[] to = floor(w, x, y, z);
        double dx = x - tx, dz = z - tz;
        if (to == null || Math.hypot(dx, dz) > MAX_DISTANCE) return null;
        boolean alongX = Math.abs(dx) >= Math.abs(dz);
        double d = alongX ? dx : dz, t = alongX ? tx : tz, l = alongX ? x : z;
        int lo = alongX ? 0 : 1, hi = alongX ? 2 : 3;
        double takeoff, landing;
        if (d >= 0) {
            takeoff = (floor[hi] + 1) - (t - HALF);
            landing = (l + HALF) - to[lo];
        } else {
            takeoff = (t + HALF) - floor[lo];
            landing = (to[hi] + 1) - (l - HALF);
        }
        double margin = Math.min(overlap(x, to[0], to[2] + 1), overlap(z, to[1], to[3] + 1));
        return new Stats(speed, takeoff, landing, yaw, air, margin);
    }

    /** How much of the box's span around {@code c} lies within [a, b]. */
    private static double overlap(double c, double a, double b) {
        return Math.max(0, Math.min(c + HALF, b) - Math.max(c - HALF, a));
    }

    /**
     * The blocks the box at feet (x, y, z) stands on, as the columns they span: {x0, z0, x1, z1} (inclusive); null
     * when nothing is under it.
     */
    static int[] floor(World w, double x, double y, double z) {
        Box under = new Box(x - HALF, y - 0.01, z - HALF, x + HALF, y, z + HALF);
        List<World.Hit> hits = w.shapesIn(under, new Ctx(y, false, 0));
        int[] f = null;
        for (World.Hit h : hits) {
            boolean touches = false;
            for (Box b : h.boxes()) touches |= b.intersects(under);
            if (!touches) continue;
            if (f == null) f = new int[]{h.x(), h.z(), h.x(), h.z()};
            f[0] = Math.min(f[0], h.x());
            f[1] = Math.min(f[1], h.z());
            f[2] = Math.max(f[2], h.x());
            f[3] = Math.max(f[3], h.z());
        }
        return f;
    }

    private static float wrap(float degrees) {
        float d = degrees % 360;
        if (d > 180) d -= 360;
        if (d <= -180) d += 360;
        return d;
    }
}
