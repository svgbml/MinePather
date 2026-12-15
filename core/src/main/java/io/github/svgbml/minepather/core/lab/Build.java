package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongFunction;

/**
 * Blocks to build, relative to a start block: a jump course station ({@link JumpCourse#station}), a generated course
 * ({@link Generator}) or a lesson ({@link Lessons}). It turns in quarter turns and moves, and gives the
 * {@code setblock} lines that build it and the {@code fill} lines that clear its space first.
 *
 * @param start where the player starts, {x, y, z, yaw}, relative to the start's block
 * @param goal  the feet block to reach, relative
 */
public record Build(List<Block> blocks, double[] start, int[] goal) {
    /** A block of the build, relative to the start's block. */
    public record Block(int x, int y, int z, BlockState state) {
    }

    /** The most blocks one {@code fill} may change. */
    static final int FILL_MAX = 32_768;

    /**
     * Block names that exist under the same name from 1.16.5 to 1.21.11: what generated courses and lessons may use.
     * Not {@code chain} (iron_chain from 1.21.9), {@code grass} (short_grass from 1.20.3), candles, pointed dripstone,
     * powder snow, azalea or anything mangrove (from 1.17 or 1.19).
     */
    public static final Set<String> ALL_VERSIONS = Set.of(
            "air", "stone", "cobblestone", "dirt", "grass_block", "sand", "gravel", "bricks", "bookshelf", "glass",
            "glowstone", "ice", "packed_ice", "blue_ice", "soul_sand", "honey_block", "slime_block", "hay_block",
            "water", "bubble_column", "stone_slab", "smooth_stone_slab", "stone_stairs", "spruce_stairs",
            "spruce_planks", "spruce_slab", "oak_planks", "oak_slab", "oak_stairs", "oak_trapdoor", "iron_trapdoor",
            "oak_fence", "oak_fence_gate", "dark_oak_fence", "cobblestone_wall", "glass_pane", "iron_bars", "end_rod",
            "white_carpet", "snow", "skeleton_skull", "lantern", "flower_pot", "red_bed", "ladder", "vine",
            "scaffolding", "repeater", "lily_pad", "anvil", "cauldron", "chest", "enchanting_table", "end_portal_frame",
            "cake", "hopper", "oak_leaves", "barrel", "cobweb", "black_stained_glass_pane");

    private static final String[] SIDES = {"north", "east", "south", "west"};

    /** The build turned {@code quarters} quarter turns clockwise seen from above, about the start's block. */
    public Build turned(int quarters) {
        int q = Math.floorMod(quarters, 4);
        Build b = this;
        for (int i = 0; i < q; i++) b = b.quarter();
        return b;
    }

    /** One quarter turn: (x, z) to (-z, x), so east goes south; the start about the middle of the block. */
    private Build quarter() {
        List<Block> out = new ArrayList<>(blocks.size());
        for (Block k : blocks) out.add(new Block(-k.z, k.y, k.x, turn(k.state)));
        double[] s = start.clone();
        s[0] = 1 - start[2];
        s[2] = start[0];
        if (s.length > 3) s[3] = (float) (((start[3] + 90) % 360 + 540) % 360 - 180);
        return new Build(out, s, new int[]{-goal[2], goal[1], goal[0]});
    }

    /** The state turned a quarter clockwise: facing, axis, rotation and the side keys go round with it. */
    static BlockState turn(BlockState st) {
        if (st.props.isEmpty()) return st;
        Map<String, String> p = new LinkedHashMap<>();
        boolean changed = false;
        for (Map.Entry<String, String> e : st.props.entrySet()) {
            String k = e.getKey(), v = e.getValue();
            int side = side(k);
            if (side >= 0) {
                k = SIDES[(side + 1) % 4];
                changed = true;
            } else if (k.equals("facing") && side(v) >= 0) {
                v = SIDES[(side(v) + 1) % 4];
                changed = true;
            } else if (k.equals("axis") && !v.equals("y")) {
                v = v.equals("x") ? "z" : "x";
                changed = true;
            } else if (k.equals("rotation")) {
                v = String.valueOf((Integer.parseInt(v) + 4) % 16);
                changed = true;
            }
            p.put(k, v);
        }
        if (!changed) return st;
        // the side keys keep the order the state had them in
        Map<String, String> ordered = new LinkedHashMap<>();
        for (String k : st.props.keySet()) {
            int side = side(k);
            String nk = side >= 0 ? SIDES[(side + 1) % 4] : k;
            ordered.put(nk, p.get(nk));
        }
        return new BlockState(st.name, ordered, null);
    }

    private static int side(String s) {
        for (int i = 0; i < 4; i++) if (SIDES[i].equals(s)) return i;
        return -1;
    }

    public Build moved(int dx, int dy, int dz) {
        List<Block> out = new ArrayList<>(blocks.size());
        for (Block k : blocks) out.add(new Block(k.x + dx, k.y + dy, k.z + dz, k.state));
        double[] s = start.clone();
        s[0] += dx;
        s[1] += dy;
        s[2] += dz;
        return new Build(out, s, new int[]{goal[0] + dx, goal[1] + dy, goal[2] + dz});
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ} of the blocks; the start's block alone when there are none. */
    public int[] box() {
        int[] b = {0, 0, 0, 0, 0, 0};
        boolean first = true;
        for (Block k : blocks) {
            if (first) {
                b = new int[]{k.x, k.y, k.z, k.x, k.y, k.z};
                first = false;
                continue;
            }
            b[0] = Math.min(b[0], k.x);
            b[1] = Math.min(b[1], k.y);
            b[2] = Math.min(b[2], k.z);
            b[3] = Math.max(b[3], k.x);
            b[4] = Math.max(b[4], k.y);
            b[5] = Math.max(b[5], k.z);
        }
        return b;
    }

    /** The blocks in a new world, fence, pane and wall connections resolved as {@link JumpCourse} resolves them. */
    public World world() {
        World w = new World();
        for (Block k : blocks) w.set(k.x, k.y, k.z, k.state);
        JumpCourse.resolveConnections(w);
        return w;
    }

    /** {@code setblock x y z minecraft:<state>} for every block, full blocks first so attached ones have support. */
    public List<String> commands() {
        return setblocks(world(), k -> "");
    }

    /**
     * The setblock lines for every block of w, full blocks first, each with {@code nbt} of its key appended (as
     * {@link JumpCourse}'s command blocks need).
     */
    static List<String> setblocks(World w, LongFunction<String> nbt) {
        List<String> full = new ArrayList<>(), rest = new ArrayList<>();
        for (Map.Entry<Long, BlockState> e : w.blocks().entrySet()) {
            long k = e.getKey();
            String cmd = String.format(Locale.ROOT, "setblock %d %d %d %s", World.keyX(k), World.keyY(k), World.keyZ(k),
                    mc(e.getValue())) + nbt.apply(k);
            (Blocks.collision(w, World.keyX(k), World.keyY(k), World.keyZ(k), e.getValue(), null).equals(Blocks.FULL)
                    ? full : rest).add(cmd);
        }
        List<String> out = new ArrayList<>(full);
        out.addAll(rest);
        return out;
    }

    static String mc(BlockState st) {
        if (st.props.isEmpty()) return "minecraft:" + st.name;
        StringBuilder sb = new StringBuilder("minecraft:" + st.name + "[");
        st.props.forEach((k, v) -> sb.append(k).append('=').append(v).append(','));
        sb.setLength(sb.length() - 1);
        return sb.append(']').toString();
    }

    /**
     * {@code fill … minecraft:air} over the box and {@code up} blocks over it, at most {@link #FILL_MAX} blocks a
     * command.
     */
    public List<String> clearing(int up) {
        int[] b = box();
        int y0 = b[1], y1 = b[4] + up, h = y1 - y0 + 1;
        List<String> out = new ArrayList<>();
        for (int ys = y0; ys <= y1; ys += Math.min(h, FILL_MAX)) {
            int ye = Math.min(y1, ys + FILL_MAX - 1), hh = ye - ys + 1;
            int sz = Math.max(1, Math.min(b[5] - b[2] + 1, FILL_MAX / hh));
            int sx = Math.max(1, Math.min(b[3] - b[0] + 1, FILL_MAX / (hh * sz)));
            for (int xs = b[0]; xs <= b[3]; xs += sx)
                for (int zs = b[2]; zs <= b[5]; zs += sz)
                    out.add(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", xs, ys, zs,
                            Math.min(b[3], xs + sx - 1), ye, Math.min(b[5], zs + sz - 1)));
        }
        return out;
    }
}
