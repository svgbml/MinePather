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
        this.hash = Objects.hash(this.name, this.props, this.boxes);
        this.flags = flags(this.name, this.props);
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

    /** Worked out in the constructor: a state is shared between planning threads. */
    private final int hash;

    /** {@link #flags} bits: an air name. */
    public static final int AIR = 1;
    /** {@link #flags} bits: by name, a fence, a wall, a fence gate, a bed (Blocks.isFence, isWall, isGate, isBed). */
    public static final int FENCE = 1 << 1, WALL = 1 << 2, GATE = 1 << 3, BED = 1 << 4;
    /** {@link #flags} bits: slime, hay, honey and magma blocks, a ladder, scaffolding. */
    public static final int SLIME = 1 << 5, HAY = 1 << 6, HONEY = 1 << 7, MAGMA = 1 << 8, LADDER = 1 << 9, SCAFFOLDING = 1 << 10;
    /** {@link #flags} bits: any trapdoor, cobweb, sweet berry bush, powder snow, any campfire. */
    public static final int TRAPDOOR = 1 << 11, COBWEB = 1 << 12, BERRY_BUSH = 1 << 13, POWDER_SNOW = 1 << 14, CAMPFIRE = 1 << 15;
    /** {@link #flags} bits: water or a bubble column by name (not a waterlogged block). */
    public static final int WATER_OR_BUBBLES = 1 << 16;
    /** {@link #flags} bits: in Blocks.HAZARD_STEP, in Blocks.HAZARD_INSIDE. */
    public static final int HAZARD_STEP = 1 << 17, HAZARD_INSIDE = 1 << 18;
    /** {@link #flags} bits: {@link #baseFluid} is water, is lava. */
    public static final int FLUID_WATER = 1 << 19, FLUID_LAVA = 1 << 20;
    /** {@link #flags} bits: {@link #actsInside}, {@link #contextShape}, {@link #baseClimbable}. */
    public static final int ACTS_INSIDE = 1 << 21, CONTEXT_SHAPE = 1 << 22, CLIMBABLE = 1 << 23;
    /**
     * {@link #flags} bits: what hurts by fire (lava, fire, soul fire, campfires, magma: their damage is in the game's
     * is_fire tag, which Fire Resistance blocks); soul sand and soul soil (BlockTags.SOUL_SPEED_BLOCKS).
     */
    public static final int FIRE = 1 << 24, SOUL = 1 << 25;
    /** {@link #flags} bits: a stalagmite, pointed dripstone with its tip up (vertical_direction=up, thickness=tip). */
    public static final int STALAGMITE = 1 << 26;
    /**
     * {@link #flags} bits: a bubble column, and one that drags you down (drag=true, over magma; the game's default
     * state, so a column without the property drags too).
     */
    public static final int BUBBLE = 1 << 27, BUBBLE_DOWN = 1 << 28;

    /** What the physics asks of the block by its name and properties, as bits (AIR, FENCE...); see {@link #is}. */
    public final int flags;

    /** Whether any of the flag bits is set. */
    public boolean is(int flag) {
        return (flags & flag) != 0;
    }

    private static int flags(String n, Map<String, String> props) {
        int f = 0;
        if (Blocks.AIR.contains(n)) f |= AIR;
        if (Blocks.isFence(n)) f |= FENCE;
        if (Blocks.isWall(n)) f |= WALL;
        if (Blocks.isGate(n)) f |= GATE;
        if (Blocks.isBed(n)) f |= BED;
        if (n.equals("slime_block")) f |= SLIME;
        if (n.equals("hay_block")) f |= HAY;
        if (n.equals("honey_block")) f |= HONEY;
        if (n.equals("magma_block")) f |= MAGMA;
        if (n.equals("ladder")) f |= LADDER;
        if (n.equals("scaffolding")) f |= SCAFFOLDING;
        if (n.endsWith("_trapdoor")) f |= TRAPDOOR;
        if (n.equals("cobweb")) f |= COBWEB;
        if (n.equals("sweet_berry_bush")) f |= BERRY_BUSH;
        if (n.equals("powder_snow")) f |= POWDER_SNOW;
        if (n.endsWith("campfire")) f |= CAMPFIRE;
        if (n.equals("water") || n.equals("bubble_column")) f |= WATER_OR_BUBBLES;
        if (Blocks.HAZARD_STEP.contains(n)) f |= HAZARD_STEP;
        if (Blocks.HAZARD_INSIDE.contains(n)) f |= HAZARD_INSIDE;
        if (Blocks.WATER_BLOCKS.contains(n) || "true".equals(props.get("waterlogged"))) f |= FLUID_WATER;
        else if (n.equals("lava")) f |= FLUID_LAVA;
        if (n.equals("bubble_column")) {
            f |= BUBBLE;
            if (!"false".equals(props.get("drag"))) f |= BUBBLE_DOWN;
        }
        if ((f & (HAZARD_INSIDE | COBWEB | BERRY_BUSH | POWDER_SNOW | HONEY | BUBBLE)) != 0) f |= ACTS_INSIDE;
        if (Blocks.CONTEXT_SHAPES.contains(n)) f |= CONTEXT_SHAPE;
        if (Blocks.CLIMBABLE.contains(n)) f |= CLIMBABLE;
        if (n.equals("lava") || n.equals("fire") || n.equals("soul_fire") || n.endsWith("campfire") || n.equals("magma_block"))
            f |= FIRE;
        if (n.equals("soul_sand") || n.equals("soul_soil")) f |= SOUL;
        if (n.equals("pointed_dripstone") && "up".equals(props.get("vertical_direction")) && "tip".equals(props.get("thickness")))
            f |= STALAGMITE;
        return f;
    }

    /** "water", "lava" or null, by the block alone (a world's own definitions can override it, see World.fluid). */
    public String baseFluid() {
        return (flags & FLUID_WATER) != 0 ? "water" : (flags & FLUID_LAVA) != 0 ? "lava" : null;
    }

    /**
     * Whether being inside the block does anything by itself: hurts, slows you down, slides you down (honey), or lifts
     * or drags you (a bubble column).
     */
    public boolean actsInside() {
        return (flags & ACTS_INSIDE) != 0;
    }

    /** Whether the block's shape can depend on the player (scaffolding, powder snow): see Blocks.CONTEXT_SHAPES. */
    public boolean contextShape() {
        return (flags & CONTEXT_SHAPE) != 0;
    }

    private float friction = Float.NaN, speedFactor = Float.NaN, jumpFactor = Float.NaN;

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
        return (flags & CLIMBABLE) != 0;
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
