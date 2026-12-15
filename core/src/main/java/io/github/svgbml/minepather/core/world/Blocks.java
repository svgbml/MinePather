package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.svgbml.minepather.core.physics.Box.px;

/**
 * Collision shapes and block behaviour, Java Edition 1.20.x values.
 * Blocks that come from the game carry their real boxes; this library is for hand-built worlds
 * (tests, lab maps) and for the blocks whose shape depends on the player (scaffolding, powder snow).
 */
public final class Blocks {
    private Blocks() {}

    public static final List<Box> FULL = List.of(Box.FULL);
    public static final List<Box> EMPTY = List.of();
    static final String[] ORDER = {"north", "east", "south", "west"};
    static final Map<String, int[]> DIRS = Map.of("north", new int[]{0, -1}, "south", new int[]{0, 1},
            "west", new int[]{-1, 0}, "east", new int[]{1, 0});
    static final Map<String, String> CW = Map.of("north", "east", "east", "south", "south", "west", "west", "north");
    static final Map<String, String> CCW = Map.of("east", "north", "south", "east", "west", "south", "north", "west");
    static final Map<String, String> OPP = Map.of("north", "south", "south", "north", "east", "west", "west", "east");

    static String axis(String dir) {
        return switch (dir) {
            case "north", "south" -> "z";
            case "east", "west" -> "x";
            default -> "y";
        };
    }

    /** Shapes that depend on the moving player, so a game-supplied box list can't be used. */
    public static final Set<String> CONTEXT_SHAPES = Set.of("scaffolding", "powder_snow");

    // --- behaviour tables ---
    public static final float DEFAULT_FRICTION = 0.6F;
    public static final Set<String> AIR = Set.of("air", "cave_air", "void_air");
    public static final Map<String, Float> FRICTION = Map.of("ice", 0.98F, "packed_ice", 0.98F,
            "frosted_ice", 0.98F, "blue_ice", 0.989F, "slime_block", 0.8F);
    public static final Map<String, Float> SPEED_FACTOR = Map.of("soul_sand", 0.4F, "honey_block", 0.4F);
    public static final Map<String, Float> JUMP_FACTOR = Map.of("honey_block", 0.5F);
    public static final Set<String> CLIMBABLE = Set.of("ladder", "vine", "scaffolding", "twisting_vines",
            "twisting_vines_plant", "weeping_vines", "weeping_vines_plant", "cave_vines", "cave_vines_plant");
    public static final Set<String> WATER_BLOCKS = Set.of("water", "bubble_column", "kelp", "kelp_plant",
            "seagrass", "tall_seagrass");
    /** Blocks that hurt you while your body overlaps their cell (a campfire only while lit). */
    public static final Set<String> HAZARD_INSIDE = Set.of("lava", "fire", "soul_fire", "cactus",
            "sweet_berry_bush", "wither_rose", "campfire", "soul_campfire");
    /** Blocks that hurt you while you stand on them (unless sneaking). */
    public static final Set<String> HAZARD_STEP = Set.of("magma_block");

    private static final Set<String> NO_COLLISION = Set.of(
            "lava", "light", "structure_void", "fire", "soul_fire", "short_grass", "grass", "tall_grass",
            "fern", "large_fern", "dead_bush", "sugar_cane", "dandelion", "poppy", "blue_orchid", "allium",
            "azure_bluet", "oxeye_daisy", "cornflower", "lily_of_the_valley", "wither_rose", "sunflower",
            "lilac", "rose_bush", "peony", "torchflower", "pitcher_plant", "pink_petals", "wheat", "carrots",
            "potatoes", "beetroots", "nether_wart", "melon_stem", "pumpkin_stem", "attached_melon_stem",
            "attached_pumpkin_stem", "cobweb", "sweet_berry_bush", "glow_lichen", "sculk_vein",
            "hanging_roots", "spore_blossom", "nether_sprouts", "lever", "tripwire", "tripwire_hook",
            // by name: mangrove_roots and muddy_mangrove_roots are full blocks
            "crimson_roots", "warped_roots", "redstone_wire", "nether_portal", "end_portal", "end_gateway", "small_dripleaf",
            "big_dripleaf_stem", "mangrove_propagule", "frogspawn", "torch", "soul_torch", "redstone_torch",
            "rail", "powered_rail", "detector_rail", "activator_rail", "vine", "twisting_vines",
            "twisting_vines_plant", "weeping_vines", "weeping_vines_plant", "cave_vines", "cave_vines_plant");
    private static final String[] NO_COLLISION_SUFFIX = {"_sapling", "_sign", "_banner", "_button",
            "_pressure_plate", "_torch", "_tulip", "_mushroom", "_fungus", "_coral", "_coral_fan"};
    private static final Set<String> NO_CONNECT = Set.of("barrier", "carved_pumpkin", "jack_o_lantern", "melon", "pumpkin");

    public static boolean noCollision(String n) {
        if (AIR.contains(n) || WATER_BLOCKS.contains(n) || NO_COLLISION.contains(n)) return true;
        for (String s : NO_COLLISION_SUFFIX) if (n.endsWith(s)) return true;
        return false;
    }

    public static boolean isStairs(String n) { return n.endsWith("_stairs"); }
    public static boolean isGate(String n) { return n.endsWith("_fence_gate"); }
    public static boolean isFence(String n) { return n.endsWith("_fence"); }
    public static boolean isWall(String n) { return n.endsWith("_wall"); }
    public static boolean isPane(String n) { return n.endsWith("_pane") || n.equals("iron_bars"); }
    public static boolean isBed(String n) { return n.endsWith("_bed"); }

    // --- shape helpers ---
    static Box rotCw(Box b) {
        return new Box(1 - b.z1(), b.y0(), b.x0(), 1 - b.z0(), b.y1(), b.x1());
    }

    /** Rotate boxes drawn for facing=north to the given facing. */
    static List<Box> face(List<Box> boxes, String facing) {
        int n = indexOf(facing);
        List<Box> out = boxes;
        for (int i = 0; i < n; i++) {
            List<Box> next = new ArrayList<>();
            for (Box b : out) next.add(rotCw(b));
            out = next;
        }
        return out;
    }

    private static int indexOf(String facing) {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i].equals(facing)) return i;
        return 0;
    }

    static List<Box> flip(List<Box> boxes) {
        List<Box> out = new ArrayList<>();
        for (Box b : boxes) out.add(new Box(b.x0(), 1 - b.y1(), b.z0(), b.x1(), 1 - b.y0(), b.z1()));
        return out;
    }

    /** Turn boxes drawn along the y axis to lie along x or z. */
    static List<Box> along(String axis, List<Box> boxes) {
        List<Box> out = new ArrayList<>();
        for (Box b : boxes) {
            out.add(switch (axis) {
                case "x" -> new Box(b.y0(), b.x0(), b.z0(), b.y1(), b.x1(), b.z1());
                case "z" -> new Box(b.x0(), b.z0(), b.y0(), b.x1(), b.z1(), b.y1());
                default -> b;
            });
        }
        return out;
    }

    static List<Box> bowl(double floor, double y0) {
        return List.of(px(0, y0, 0, 16, floor, 16), px(0, floor, 0, 16, 16, 2), px(0, floor, 14, 16, 16, 16),
                px(0, floor, 2, 2, 16, 14), px(14, floor, 2, 16, 16, 14));
    }

    private static final Map<String, List<Box>> STATIC = new HashMap<>();

    private static void put(List<Box> boxes, String... names) {
        for (String n : names) STATIC.put(n, boxes);
    }

    static {
        put(List.of(px(0, 0, 0, 16, 14, 16)), "soul_sand", "mud");
        put(List.of(px(0, 0, 0, 16, 15, 16)), "farmland", "dirt_path");
        put(List.of(px(1, 0, 1, 15, 15, 15)), "honey_block", "cactus");
        put(List.of(px(1, 0, 1, 15, 14, 15)), "chest", "trapped_chest", "ender_chest");
        put(List.of(px(0, 0, 0, 16, 12, 16)), "enchanting_table");
        put(List.of(px(0, 0, 0, 16, 6, 16)), "daylight_detector");
        put(List.of(px(5, 0, 5, 11, 6, 11)), "flower_pot");
        put(List.of(px(1, 0, 1, 15, 1.5, 15)), "lily_pad");
        put(List.of(px(0, 0, 0, 16, 2, 16)), "repeater", "comparator");
        put(List.of(px(0, 0, 0, 16, 9, 16)), "stonecutter");
        put(List.of(px(0, 0, 0, 16, 7, 16)), "campfire", "soul_campfire");
        put(List.of(px(0, 0, 0, 16, 2, 16), px(4, 2, 4, 12, 14, 12)), "lectern");
        put(List.of(px(1, 0, 1, 15, 2, 15), px(7, 0, 7, 9, 14, 9)), "brewing_stand");
        put(List.of(px(5, 5, 5, 11, 11, 11)), "conduit");
        put(List.of(px(1, 0, 1, 15, 16, 15)), "dragon_egg", "decorated_pot");
        put(List.of(px(4, 0, 4, 12, 8, 12)), "heavy_core");
        put(List.of(px(0, 0, 0, 16, 8, 16)), "sculk_sensor", "calibrated_sculk_sensor", "sculk_shrieker");
        put(List.of(px(0, 8, 0, 16, 16, 16), px(6, 0, 6, 10, 8, 10)), "azalea", "flowering_azalea");
        put(List.of(px(1, 0, 1, 15, 8, 15), px(7, 8, 7, 9, 14, 9)), "candle_cake");
        put(List.of(px(3, 0, 3, 13, 8, 13)), "piglin_head");
        List<Box> cauldron = new ArrayList<>(List.of(px(0, 3, 0, 16, 4, 16), px(0, 4, 0, 16, 16, 2),
                px(0, 4, 14, 16, 16, 16), px(0, 4, 2, 2, 16, 14), px(14, 4, 2, 16, 16, 14)));
        for (int x : new int[]{0, 12}) for (int z : new int[]{0, 12}) cauldron.add(px(x, 0, z, x + 4, 3, z + 4));
        put(List.copyOf(cauldron), "cauldron", "water_cauldron", "lava_cauldron", "powder_snow_cauldron");
    }

    static final List<Box> SCAFFOLD_STABLE = List.of(px(0, 14, 0, 16, 16, 16), px(0, 0, 0, 2, 16, 2),
            px(14, 0, 0, 16, 16, 2), px(0, 0, 14, 2, 16, 16), px(14, 0, 14, 16, 16, 16));
    /** Powder snow catching a fall (PowderSnowBlock.FALLING_COLLISION_SHAPE: 0.9F high, as a double). */
    static final List<Box> POWDER_FALLING = List.of(new Box(0, 0, 0, 1, 0.9F, 1));

    // --- neighbour connections ---
    interface Connects {
        boolean test(World w, int x, int y, int z, BlockState st, String dir);
    }

    private static BlockState neighbor(World w, int x, int y, int z, String d) {
        int[] o = DIRS.get(d);
        return w.get(x + o[0], y, z + o[1]);
    }

    private static boolean sturdy(World w, int x, int y, int z, String d, BlockState nb) {
        String n = nb.name;
        if (NO_CONNECT.contains(n) || n.endsWith("_leaves") || n.endsWith("shulker_box")) return false;
        if (isStairs(n) || isFence(n) || isPane(n) || isWall(n)) return false;
        int[] o = DIRS.get(d);
        return collision(w, x + o[0], y, z + o[1], nb, null).equals(FULL);
    }

    private static boolean gateLinesUp(BlockState nb, String d) {
        return axis(nb.prop("facing", "north")).equals(axis(CW.get(d)));
    }

    /**
     * Whether the fence, pane or wall st at (x, y, z) reaches toward its neighbour in direction d ("north", "east",
     * "south", "west"), as the game connects it; false for other blocks.
     */
    public static boolean connects(World w, int x, int y, int z, BlockState st, String d) {
        if (isFence(st.name)) return fenceConnects(w, x, y, z, st, d);
        if (isPane(st.name)) return paneConnects(w, x, y, z, st, d);
        if (isWall(st.name)) return wallConnects(w, x, y, z, st, d);
        return false;
    }

    static boolean fenceConnects(World w, int x, int y, int z, BlockState st, String d) {
        BlockState nb = neighbor(w, x, y, z, d);
        if (nb == null) return false;
        if (isFence(nb.name)) return nb.name.equals("nether_brick_fence") == st.name.equals("nether_brick_fence");
        if (isGate(nb.name)) return gateLinesUp(nb, d);
        return sturdy(w, x, y, z, d, nb);
    }

    static boolean paneConnects(World w, int x, int y, int z, BlockState st, String d) {
        BlockState nb = neighbor(w, x, y, z, d);
        if (nb == null) return false;
        return isPane(nb.name) || isWall(nb.name) || sturdy(w, x, y, z, d, nb);
    }

    static boolean wallConnects(World w, int x, int y, int z, BlockState st, String d) {
        BlockState nb = neighbor(w, x, y, z, d);
        if (nb == null) return false;
        if (isWall(nb.name) || isPane(nb.name)) return true;
        if (isGate(nb.name)) return gateLinesUp(nb, d);
        return sturdy(w, x, y, z, d, nb);
    }

    private static Map<String, Boolean> arms(World w, int x, int y, int z, BlockState st, Connects c) {
        Map<String, Boolean> out = new HashMap<>();
        for (String d : ORDER) {
            String v = st.props.get(d);
            out.put(d, v != null ? !(v.equals("false") || v.equals("none")) : c.test(w, x, y, z, st, d));
        }
        return out;
    }

    private static List<Box> armBoxes(Map<String, Boolean> on, double lo, double hi, double h) {
        List<Box> out = new ArrayList<>();
        if (on.get("north")) out.add(px(lo, 0, 0, hi, h, hi));
        if (on.get("east")) out.add(px(lo, 0, lo, 16, h, hi));
        if (on.get("south")) out.add(px(lo, 0, lo, hi, h, 16));
        if (on.get("west")) out.add(px(0, 0, lo, hi, h, hi));
        return out;
    }

    static String stairShape(World w, int x, int y, int z, BlockState st) {
        String f = st.prop("facing", "north");
        String half = st.prop("half", "bottom");
        String d1 = stairsAt(w, x, y, z, f, half);
        if (d1 != null && !axis(d1).equals(axis(f)) && canTake(w, x, y, z, f, half, OPP.get(d1)))
            return d1.equals(CCW.get(f)) ? "outer_left" : "outer_right";
        String d2 = stairsAt(w, x, y, z, OPP.get(f), half);
        if (d2 != null && !axis(d2).equals(axis(f)) && canTake(w, x, y, z, f, half, d2))
            return d2.equals(CCW.get(f)) ? "inner_left" : "inner_right";
        return "straight";
    }

    private static String stairsAt(World w, int x, int y, int z, String d, String half) {
        BlockState nb = neighbor(w, x, y, z, d);
        if (nb != null && isStairs(nb.name) && nb.prop("half", "bottom").equals(half)) return nb.prop("facing", "north");
        return null;
    }

    private static boolean canTake(World w, int x, int y, int z, String f, String half, String d) {
        BlockState nb = neighbor(w, x, y, z, d);
        return nb == null || !isStairs(nb.name) || !nb.prop("facing", "north").equals(f) || !nb.prop("half", "bottom").equals(half);
    }

    /** Collision boxes of {@code st} at (x, y, z), in local coordinates. ctx may be null. */
    public static List<Box> collision(World w, int x, int y, int z, BlockState st, Ctx ctx) {
        String n = st.name;
        Map<String, String> p = st.props;
        World.Custom custom = w == null ? null : w.custom(n);
        if (custom != null && custom.shape() != null) return custom.shape().boxes(w, x, y, z, st, ctx);
        if (st.boxes != null && !CONTEXT_SHAPES.contains(n)) return st.boxes;
        if (noCollision(n)) return EMPTY;
        List<Box> fixed = STATIC.get(n);
        if (fixed != null) return fixed;
        String facing = st.prop("facing", "north");

        if (isStairs(n)) {
            String shape = p.containsKey("shape") ? p.get("shape") : stairShape(w, x, y, z, st);
            Box north = px(0, 8, 0, 16, 16, 8), nw = px(0, 8, 0, 8, 16, 8), ne = px(8, 8, 0, 16, 16, 8);
            List<Box> top = switch (shape) {
                case "outer_left" -> List.of(nw);
                case "outer_right" -> List.of(ne);
                case "inner_left" -> List.of(north, px(0, 8, 8, 8, 16, 16));
                case "inner_right" -> List.of(north, px(8, 8, 8, 16, 16, 16));
                default -> List.of(north);
            };
            List<Box> boxes = new ArrayList<>();
            boxes.add(px(0, 0, 0, 16, 8, 16));
            boxes.addAll(face(top, facing));
            return st.prop("half", "bottom").equals("top") ? flip(boxes) : boxes;
        }
        if (n.endsWith("_slab")) {
            return switch (st.prop("type", "bottom")) {
                case "double" -> FULL;
                case "top" -> List.of(px(0, 8, 0, 16, 16, 16));
                default -> List.of(px(0, 0, 0, 16, 8, 16));
            };
        }
        if (isGate(n)) {
            if ("true".equals(p.get("open"))) return EMPTY;
            return axis(facing).equals("z") ? List.of(px(0, 0, 6, 16, 24, 10)) : List.of(px(6, 0, 0, 10, 24, 16));
        }
        if (isFence(n)) {
            List<Box> out = new ArrayList<>(List.of(px(6, 0, 6, 10, 24, 10)));
            out.addAll(armBoxes(arms(w, x, y, z, st, Blocks::fenceConnects), 6, 10, 24));
            return out;
        }
        if (isPane(n)) {
            List<Box> out = new ArrayList<>(List.of(px(7, 0, 7, 9, 16, 9)));
            out.addAll(armBoxes(arms(w, x, y, z, st, Blocks::paneConnects), 7, 9, 16));
            return out;
        }
        if (isWall(n)) {
            Map<String, Boolean> c = arms(w, x, y, z, st, Blocks::wallConnects);
            boolean straight = (c.get("north") && c.get("south") && !c.get("east") && !c.get("west"))
                    || (c.get("east") && c.get("west") && !c.get("north") && !c.get("south"));
            boolean up = p.containsKey("up") ? p.get("up").equals("true") : !straight;
            List<Box> out = new ArrayList<>();
            if (up) out.add(px(4, 0, 4, 12, 24, 12));
            out.addAll(armBoxes(c, 5, 11, 24));
            return out;
        }
        if (n.endsWith("_trapdoor")) {
            if ("true".equals(p.get("open"))) return face(List.of(px(0, 0, 13, 16, 16, 16)), facing);
            return st.prop("half", "bottom").equals("top") ? List.of(px(0, 13, 0, 16, 16, 16)) : List.of(px(0, 0, 0, 16, 3, 16));
        }
        if (n.endsWith("_door")) {
            String d = facing;
            if ("true".equals(p.get("open"))) d = st.prop("hinge", "left").equals("right") ? CCW.get(facing) : CW.get(facing);
            return face(List.of(px(0, 0, 13, 16, 16, 16)), d);
        }
        if (n.endsWith("_carpet")) return List.of(px(0, 0, 0, 16, 1, 16));
        if (isBed(n)) return List.of(px(0, 0, 0, 16, 9, 16));
        if (n.equals("snow")) {
            int layers = Integer.parseInt(st.prop("layers", "1"));
            return layers <= 1 ? EMPTY : List.of(px(0, 0, 0, 16, (layers - 1) * 2, 16));
        }
        if (n.equals("ladder")) return face(List.of(px(0, 0, 13, 16, 16, 16)), facing);
        if (n.equals("cake")) return List.of(px(1 + 2 * Integer.parseInt(st.prop("bites", "0")), 0, 1, 15, 8, 15));
        if (n.equals("candle") || n.endsWith("_candle")) {
            return switch (st.prop("candles", "1")) {
                case "2" -> List.of(px(5, 0, 6, 11, 6, 9));
                case "3" -> List.of(px(5, 0, 6, 10, 6, 11));
                case "4" -> List.of(px(5, 0, 5, 11, 6, 10));
                default -> List.of(px(7, 0, 7, 9, 6, 9));
            };
        }
        if (n.equals("sea_pickle")) {
            return switch (st.prop("pickles", "1")) {
                case "2" -> List.of(px(3, 0, 3, 13, 6, 13));
                case "3" -> List.of(px(2, 0, 2, 14, 6, 14));
                case "4" -> List.of(px(2, 0, 2, 14, 7, 14));
                default -> List.of(px(6, 0, 6, 10, 6, 10));
            };
        }
        if (n.equals("turtle_egg"))
            return st.prop("eggs", "1").equals("1") ? List.of(px(3, 0, 3, 12, 7, 12)) : List.of(px(1, 0, 1, 15, 7, 15));
        if (n.equals("lantern") || n.equals("soul_lantern")) {
            return "true".equals(p.get("hanging"))
                    ? List.of(px(5, 1, 5, 11, 8, 11), px(6, 8, 6, 10, 10, 10))
                    : List.of(px(5, 0, 5, 11, 7, 11), px(6, 7, 6, 10, 9, 10));
        }
        if (n.equals("chain")) return along(st.prop("axis", "y"), List.of(px(6.5, 0, 6.5, 9.5, 16, 9.5)));
        if (n.equals("end_rod") || n.equals("lightning_rod"))
            return along(axis(st.prop("facing", "up")), List.of(px(6, 0, 6, 10, 16, 10)));
        if (n.startsWith("potted_")) return List.of(px(5, 0, 5, 11, 6, 11));
        if (n.equals("end_portal_frame")) {
            return "true".equals(p.get("eye"))
                    ? List.of(px(0, 0, 0, 16, 13, 16), px(4, 13, 4, 12, 16, 12))
                    : List.of(px(0, 0, 0, 16, 13, 16));
        }
        if (n.endsWith("_wall_head") || n.endsWith("_wall_skull")) return face(List.of(px(4, 4, 8, 12, 12, 16)), facing);
        if (n.endsWith("_head") || n.endsWith("_skull")) return List.of(px(4, 0, 4, 12, 8, 12));
        if (n.equals("composter")) {
            int inner = Math.max(2, 1 + Integer.parseInt(st.prop("level", "0")) * 2);
            return inner >= 16 ? FULL : bowl(inner, 0);
        }
        if (n.equals("hopper")) {
            Box spout = switch (st.prop("facing", "down")) {
                case "north" -> px(6, 4, 0, 10, 8, 4);
                case "south" -> px(6, 4, 12, 10, 8, 16);
                case "west" -> px(0, 4, 6, 4, 8, 10);
                case "east" -> px(12, 4, 6, 16, 8, 10);
                default -> px(6, 0, 6, 10, 4, 10);
            };
            List<Box> out = new ArrayList<>(bowl(11, 10));
            out.add(px(4, 4, 4, 12, 10, 12));
            out.add(spout);
            return out;
        }
        if (n.equals("anvil") || n.equals("chipped_anvil") || n.equals("damaged_anvil")) {
            return axis(facing).equals("x")
                    ? List.of(px(2, 0, 2, 14, 4, 14), px(3, 4, 4, 13, 5, 12), px(4, 5, 6, 12, 10, 10), px(0, 10, 3, 16, 16, 13))
                    : List.of(px(2, 0, 2, 14, 4, 14), px(4, 4, 3, 12, 5, 13), px(6, 5, 4, 10, 10, 12), px(3, 10, 0, 13, 16, 16));
        }
        if (n.equals("scaffolding")) {
            if (ctx != null && ctx.bottom() > y + 1 - 1.0E-5F && !ctx.descending()) return SCAFFOLD_STABLE;
            // ScaffoldingBlock: the bottom plate is there for anyone above the block's base (isAbove BELOW_BLOCK)
            if (ctx != null && !st.prop("distance", "0").equals("0") && "true".equals(p.get("bottom"))
                    && ctx.bottom() > y - 1.0E-5F) return List.of(px(0, 0, 0, 16, 2, 16));
            return EMPTY;
        }
        if (n.equals("big_dripleaf")) {
            return switch (st.prop("tilt", "none")) {
                case "partial" -> List.of(px(0, 11, 0, 16, 13, 16));
                case "full" -> EMPTY;
                default -> List.of(px(0, 11, 0, 16, 15, 16));
            };
        }
        if (n.equals("powder_snow")) {
            // PowderSnowBlock.getCollisionShape: a falling body is caught; leather boots stand on it from above
            // (isAbove a full block, not descending)
            if (ctx == null) return EMPTY;
            if (ctx.fallDistance() > 2.5F) return POWDER_FALLING;
            return ctx.leatherBoots() && ctx.bottom() > y + 1 - 1.0E-5F && !ctx.descending() ? FULL : EMPTY;
        }
        return FULL;
    }
}
