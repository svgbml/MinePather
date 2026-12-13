package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A block: its name, its properties, and optionally its collision boxes as the game reports them.
 * When {@code boxes} is null the shape comes from {@link Blocks}' built-in library.
 */
public final class BlockState {
    public final String name;
    public final Map<String, String> props;
    /** Local collision boxes (0-1) copied from the game, or null to use the built-in shape. */
    public final List<Box> boxes;

    public BlockState(String name, Map<String, String> props, List<Box> boxes) {
        this.name = name.startsWith("minecraft:") ? name.substring(10) : name;
        this.props = props == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(props));
        this.boxes = boxes == null ? null : List.copyOf(boxes);
    }

    public BlockState(String name) {
        this(name, null, null);
    }

    /**
     * Parses /setblock syntax: {@code oak_stairs[facing=north,half=top]}.
     *
     * @throws IllegalArgumentException naming the spec, if it isn't that syntax or a number property isn't a number
     */
    public static BlockState parse(String spec) {
        String s = spec.trim();
        int i = s.indexOf('[');
        String name = i < 0 ? s : s.substring(0, i);
        if (name.isEmpty()) throw bad(spec, "no block name");
        if (i < 0 ? s.indexOf(']') >= 0 : !s.endsWith("]")) throw bad(spec, "brackets don't pair up");
        if (i < 0) return new BlockState(s);
        Map<String, String> props = new LinkedHashMap<>();
        for (String kv : s.substring(i + 1, s.length() - 1).split(",")) {
            if (kv.isBlank()) continue;
            String[] p = kv.split("=", 2);
            if (p.length < 2 || p[0].isBlank()) throw bad(spec, "property without a value: " + kv.trim());
            props.put(p[0].trim(), p[1].trim());
        }
        // Blocks' shapes read these as numbers: a bad one should fail here, not halfway through a collision test
        String n = name.startsWith("minecraft:") ? name.substring(10) : name;
        if (n.equals("snow")) number(spec, props, "layers", 1, 8);
        if (n.equals("cake")) number(spec, props, "bites", 0, 6);
        if (n.equals("composter")) number(spec, props, "level", 0, 8);
        return new BlockState(name, props, null);
    }

    private static void number(String spec, Map<String, String> props, String key, int min, int max) {
        String v = props.get(key);
        if (v == null) return;
        int n;
        try {
            n = Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw bad(spec, key + " is not a number");
        }
        if (n < min || n > max) throw bad(spec, key + " outside " + min + " to " + max);
    }

    private static IllegalArgumentException bad(String spec, String why) {
        return new IllegalArgumentException("bad block \"" + spec + "\": " + why);
    }

    // what the physics asks of a block every tick, worked out once: a state never changes
    private byte fluid = -1, inside = -1;
    private int hash;
    private boolean hashed;

    /** "water", "lava" or null, by the block alone (a world's own definitions can override it, see World.fluid). */
    public String baseFluid() {
        byte f = fluid;
        if (f < 0) {
            f = Blocks.WATER_BLOCKS.contains(name) || "true".equals(props.get("waterlogged")) ? (byte) 1
                    : name.equals("lava") ? (byte) 2 : (byte) 0;
            fluid = f;
        }
        return f == 1 ? "water" : f == 2 ? "lava" : null;
    }

    /** Whether being inside the block does anything by itself: hurts, slows you down, or slides you down (honey). */
    public boolean actsInside() {
        byte f = inside;
        if (f < 0) {
            f = Blocks.HAZARD_INSIDE.contains(name) || name.equals("cobweb") || name.equals("sweet_berry_bush")
                    || name.equals("powder_snow") || name.equals("honey_block") ? (byte) 1 : (byte) 0;
            inside = f;
        }
        return f == 1;
    }

    private byte context = -1;

    /** Whether the block's shape can depend on the player (scaffolding, powder snow): see Blocks.CONTEXT_SHAPES. */
    public boolean contextShape() {
        byte c = context;
        if (c < 0) context = c = Blocks.CONTEXT_SHAPES.contains(name) ? (byte) 1 : (byte) 0;
        return c == 1;
    }

    private float friction = Float.NaN, speedFactor = Float.NaN, jumpFactor = Float.NaN;
    private byte climbable = -1;

    /** Friction by the block alone (a world's own definitions can override it, see World.friction). */
    public float baseFriction() {
        float f = friction;
        if (f != f) friction = f = Blocks.FRICTION.getOrDefault(name, Blocks.DEFAULT_FRICTION);
        return f;
    }

    /** Speed factor by the block alone, see World.speedFactor. */
    public float baseSpeedFactor() {
        float f = speedFactor;
        if (f != f) speedFactor = f = Blocks.SPEED_FACTOR.getOrDefault(name, 1.0F);
        return f;
    }

    /** Jump factor by the block alone, see World.jumpFactor. */
    public float baseJumpFactor() {
        float f = jumpFactor;
        if (f != f) jumpFactor = f = Blocks.JUMP_FACTOR.getOrDefault(name, 1.0F);
        return f;
    }

    /** Climbable by the block alone, see World.climbable. */
    public boolean baseClimbable() {
        byte c = climbable;
        if (c < 0) climbable = c = Blocks.CLIMBABLE.contains(name) ? (byte) 1 : (byte) 0;
        return c == 1;
    }

    public String prop(String key, String def) {
        return props.getOrDefault(key, def);
    }

    public BlockState with(String key, String value) {
        Map<String, String> p = new LinkedHashMap<>(props);
        p.put(key, value);
        return new BlockState(name, p, boxes);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof BlockState b && name.equals(b.name) && props.equals(b.props) && Objects.equals(boxes, b.boxes);
    }

    @Override
    public int hashCode() {
        if (!hashed) {
            hash = Objects.hash(name, props, boxes);
            hashed = true;
        }
        return hash;
    }

    @Override
    public String toString() {
        if (props.isEmpty()) return name;
        StringBuilder sb = new StringBuilder(name).append('[');
        props.forEach((k, v) -> sb.append(k).append('=').append(v).append(','));
        sb.setLength(sb.length() - 1);
        return sb.append(']').toString();
    }
}
