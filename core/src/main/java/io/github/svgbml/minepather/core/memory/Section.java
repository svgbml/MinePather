package io.github.svgbml.minepather.core.memory;

import java.time.LocalDate;
import java.util.List;

/**
 * A stretch of a remembered route with one kind of movement: ground, a climb or a platform (see GLOSSARY.md).
 *
 * @param number per kind, in walking order (climb1, climb2); up and across climbs count together
 * @param route  the remembered route it belongs to (0 until it is added to a {@link RouteMemory})
 * @param at     the block positions the player stood in (feet), in walking order
 * @param most   the position stood on for the most ticks, for display
 * @param walked when it was walked
 * @param blocks per position, the blocks under the feet and at the feet (see {@link #token}); empty if not known
 */
public record Section(Kind kind, int number, int route, List<Pos> at, Pos most, LocalDate walked, List<String> blocks) {
    public enum Kind {
        GROUND("ground"), UP_CLIMB("up-climb"), ACROSS_CLIMB("across-climb"), PLATFORM("platform"), TOP_PLATFORM("top-platform");

        /** The word in the memory file. */
        public final String id;

        Kind(String id) {
            this.id = id;
        }

        public boolean climb() {
            return this == UP_CLIMB || this == ACROSS_CLIMB;
        }

        static Kind of(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            throw new IllegalArgumentException("unknown section kind " + id);
        }
    }

    /** A block position (the block the feet are in). */
    public record Pos(int x, int y, int z) {
        /** Within d blocks on every axis. */
        public boolean near(Pos o, int d) {
            return Math.abs(x - o.x) <= d && Math.abs(y - o.y) <= d && Math.abs(z - o.z) <= d;
        }

        @Override
        public String toString() {
            return x + " " + y + " " + z;
        }
    }

    public Section {
        at = List.copyOf(at);
        blocks = List.copyOf(blocks);
        if (!blocks.isEmpty() && blocks.size() != at.size())
            throw new IllegalArgumentException(blocks.size() + " blocks for " + at.size() + " positions");
    }

    /** A section whose blocks aren't known. */
    public Section(Kind kind, int number, int route, List<Pos> at, Pos most, LocalDate walked) {
        this(kind, number, route, at, most, walked, List.of());
    }

    /** A position's token: the block names under the feet and at the feet, {@code under/feet}; {@code ?} for a name not known. */
    public static String token(String under, String feet) {
        return (under == null ? "?" : under) + "/" + (feet == null ? "?" : feet);
    }

    /** The block under the feet at position i, or null if not known. */
    public String under(int i) {
        return part(i, 0);
    }

    /** The block at the feet at position i, or null if not known. */
    public String feet(int i) {
        return part(i, 1);
    }

    private String part(int i, int k) {
        if (blocks.isEmpty()) return null;
        String[] t = blocks.get(i).split("/", 2);
        if (t.length < 2 || t[k].isEmpty() || t[k].equals("?")) return null;
        return t[k];
    }

    /** This section with these blocks (one token per position, or none). */
    public Section withBlocks(List<String> b) {
        return new Section(kind, number, route, at, most, walked, b);
    }

    public Pos start() {
        return at.get(0);
    }

    public Pos end() {
        return at.get(at.size() - 1);
    }

    /** ground1, climb2, platform1, top platform. */
    public String name() {
        return switch (kind) {
            case GROUND -> "ground" + number;
            case UP_CLIMB, ACROSS_CLIMB -> "climb" + number;
            case PLATFORM -> "platform" + number;
            case TOP_PLATFORM -> "top platform";
        };
    }

    Section withRoute(int r) {
        return new Section(kind, number, r, at, most, walked, blocks);
    }
}
