package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

/**
 * Where a plan leads: the feet blocks it counts as there. A {@link Block}, a {@link Height} in any column, the
 * {@link Surface} (open sky above) or an {@link Area} of columns at any height.
 */
public interface Goal {
    /** Whether a player with their feet in block (x, y, z) is there. */
    boolean contains(World w, int x, int y, int z);

    /** In the goal and standing (on the ground, in water or on a climbable). */
    default boolean reached(PlayerSim p) {
        return contains(p.world, p.bx(), p.by(), p.bz()) && (p.onGround || p.inWater || p.onClimbable());
    }

    /**
     * The block that stands in for the goal where one point is needed (the box, the rough map, the straight line, a
     * yaw), seen from (x, y, z).
     */
    Block nearest(World w, int x, int y, int z);

    /** Reads what toString writes: {@code x y z}, {@code y H}, {@code surface} or {@code area x1 z1 x2 z2}. */
    static Goal parse(String text) {
        String[] t = text.trim().split("\\s+");
        try {
            if (t.length == 3) return new Block(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
            if (t.length == 2 && t[0].equals("y")) return new Height(Integer.parseInt(t[1]));
            if (t.length == 1 && t[0].equals("surface")) return new Surface();
            if (t.length == 5 && t[0].equals("area"))
                return new Area(Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4]));
        } catch (NumberFormatException e) {
            // below
        }
        throw new IllegalArgumentException("not a goal: " + text);
    }

    /** Stand with your feet in block (x, y, z), like the coordinates F3 shows. */
    record Block(int x, int y, int z) implements Goal {
        @Override
        public boolean contains(World w, int x, int y, int z) {
            return x == this.x && y == this.y && z == this.z;
        }

        @Override
        public boolean reached(PlayerSim p) {
            return p.bx() == x && p.by() == y && p.bz() == z && (p.onGround || p.inWater || p.onClimbable());
        }

        @Override
        public Block nearest(World w, int x, int y, int z) {
            return this;
        }

        @Override
        public String toString() {
            return x + " " + y + " " + z;
        }
    }

    /** Feet at height y, in any column; the nearest is straight up or down. */
    record Height(int y) implements Goal {
        @Override
        public boolean contains(World w, int x, int y, int z) {
            return y == this.y;
        }

        @Override
        public Block nearest(World w, int x, int y, int z) {
            return new Block(x, this.y, z);
        }

        @Override
        public String toString() {
            return "y " + y;
        }
    }

    /** Feet under the open sky: at or above {@link World#surfaceY} of the column; the nearest is its own column's. */
    record Surface() implements Goal {
        @Override
        public boolean contains(World w, int x, int y, int z) {
            return y >= w.surfaceY(x, z);
        }

        @Override
        public Block nearest(World w, int x, int y, int z) {
            return new Block(x, w.surfaceY(x, z), z);
        }

        @Override
        public String toString() {
            return "surface";
        }
    }

    /** Any column from (x1, z1) to (x2, z2), inclusive, at any height; the corners are kept sorted. */
    record Area(int x1, int z1, int x2, int z2) implements Goal {
        public Area {
            int lx = Math.min(x1, x2), hx = Math.max(x1, x2), lz = Math.min(z1, z2), hz = Math.max(z1, z2);
            x1 = lx;
            x2 = hx;
            z1 = lz;
            z2 = hz;
        }

        @Override
        public boolean contains(World w, int x, int y, int z) {
            return x >= x1 && x <= x2 && z >= z1 && z <= z2;
        }

        /** (x, z) brought into the area, at the same height. */
        @Override
        public Block nearest(World w, int x, int y, int z) {
            return new Block(Math.max(x1, Math.min(x2, x)), y, Math.max(z1, Math.min(z2, z)));
        }

        @Override
        public String toString() {
            return "area " + x1 + " " + z1 + " " + x2 + " " + z2;
        }
    }

    /**
     * The feet cells from which a block (x, y, z) is within {@code reach} of the eyes (1.62 above the middle of the
     * cell's floor) to the block's middle: where a plan to a lever ends (see Levers). Internal, not a command; the
     * nearest is the block itself.
     */
    record Near(int x, int y, int z, double reach) implements Goal {
        @Override
        public boolean contains(World w, int x, int y, int z) {
            double dx = x - this.x, dy = y + Doors.EYE - 0.5 - this.y, dz = z - this.z;
            return dx * dx + dy * dy + dz * dz <= reach * reach;
        }

        @Override
        public Block nearest(World w, int x, int y, int z) {
            return new Block(this.x, this.y, this.z);
        }

        @Override
        public String toString() {
            return "near " + x + " " + y + " " + z;
        }
    }
}
