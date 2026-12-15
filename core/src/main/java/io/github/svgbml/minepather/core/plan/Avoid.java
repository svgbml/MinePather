package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.util.Set;

/**
 * What a route keeps out of besides the hazards (MinePather+'s {@code #toggle portals}, {@code powdersnow},
 * {@code cobwebs}, {@code water}, {@code traps}, {@code sculk} and {@code crops}; see the PlanSettings fields
 * {@code avoid*}). Each is a wall to the planner: a move whose body comes into such a block on any tick is never
 * taken, and the guide map leaves out the cells where the body would stand in one (see StandCells), so it doesn't
 * lead there either.
 */
public final class Avoid {
    private Avoid() {
    }

    /** Nether portals, end portals and end gateways: walking in takes you to another dimension (or the end's islands). */
    static final Set<String> PORTALS = Set.of("nether_portal", "end_portal", "end_gateway");
    /** Tripwire and the pressure plates a map uses as traps; the weighted ones are its checkpoints (see Plates), and stay. */
    static final Set<String> TRAPS = Set.of("tripwire", "stone_pressure_plate", "polished_blackstone_pressure_plate");
    /** Sculk sensors and shriekers: a step on or into one sets it off (in an ancient city, toward the Warden). */
    static final Set<String> SCULK = Set.of("sculk_sensor", "calibrated_sculk_sensor", "sculk_shrieker");
    /** A fall of more than this onto farmland can trample it (FarmBlock.fallOn). */
    static final double TRAMPLE_FALL = 0.5;

    /** {@link #hits} for a player standing (or floating) where they are: a move that starts there may stay. */
    static boolean hits(int mask, World w, PlayerSim p) {
        return hits(mask, w, true, 0, p);
    }

    /** Bits of {@link #mask}, one per toggle. */
    static final int PORTAL = 1, POWDER_SNOW = 2, COBWEB = 4, WATER = 8, TRAP = 16, SCULK_BIT = 32, CROPS = 64;

    /** The avoid toggles of {@code s} as bits, the key a guide map is made for (GuideParams.avoid); 0 with none on. */
    static int mask(PlanSettings s) {
        return (s.avoidPortals ? PORTAL : 0) | (s.avoidPowderSnow ? POWDER_SNOW : 0) | (s.avoidCobwebs ? COBWEB : 0)
                | (s.avoidWater ? WATER : 0) | (s.avoidTraps ? TRAP : 0) | (s.avoidSculk ? SCULK_BIT : 0)
                | (s.avoidCrops ? CROPS : 0);
    }

    /**
     * The bits of {@code mask} whose blocks are in the box {@code b} of {@code w} at all: the planner checks only
     * those, so a toggle whose blocks aren't near costs nothing (portals and powder snow are on by default).
     */
    static int present(World w, int[] b, int mask) {
        if (mask == 0) return 0;
        int[] found = {0};
        w.find(b, st -> {
            found[0] |= bits(st) & mask;
            return false;
        });
        return found[0];
    }

    /** The toggles {@code st} matters to, as {@link #mask} bits. */
    private static int bits(BlockState st) {
        String n = st.name;
        int f = 0;
        if (PORTALS.contains(n)) f |= PORTAL;
        if (st.is(BlockState.POWDER_SNOW)) f |= POWDER_SNOW;
        if (st.is(BlockState.COBWEB)) f |= COBWEB;
        if (Blocks.WATER_BLOCKS.contains(n) || "true".equals(st.prop("waterlogged", "false"))) f |= WATER;
        if (TRAPS.contains(n) || isWoodenPlate(n)) f |= TRAP;
        if (SCULK.contains(n)) f |= SCULK_BIT;
        if (n.equals("turtle_egg") || n.equals("farmland")) f |= CROPS;
        return f;
    }

    /** Whether the block {@code st} is one the body must keep out of under {@code mask}, with or without leather boots. */
    static boolean inside(int mask, BlockState st, boolean leatherBoots) {
        if (st == null || mask == 0) return false;
        String n = st.name;
        if ((mask & PORTAL) != 0 && PORTALS.contains(n)) return true;
        // with leather boots powder snow holds you up and doesn't freeze you (PowderSnowBlock.canEntityWalkOnPowderSnow)
        if ((mask & POWDER_SNOW) != 0 && !leatherBoots && st.is(BlockState.POWDER_SNOW)) return true;
        if ((mask & COBWEB) != 0 && st.is(BlockState.COBWEB)) return true;
        if ((mask & WATER) != 0 && "water".equals(n)) return true;
        if ((mask & TRAP) != 0 && (TRAPS.contains(n) || isWoodenPlate(n))) return true;
        return (mask & SCULK_BIT) != 0 && SCULK.contains(n);
    }

    /** Whether the block {@code on}, stood on, is one to keep off (sculk, turtle eggs; farmland only on a fall). */
    static boolean standing(int mask, BlockState on) {
        if (on == null || mask == 0) return false;
        if ((mask & SCULK_BIT) != 0 && SCULK.contains(on.name)) return true;
        return (mask & CROPS) != 0 && on.name.equals("turtle_egg");
    }

    private static boolean isWoodenPlate(String n) {
        return n.endsWith("_pressure_plate") && !n.equals(Plates.GOLD) && !n.equals(Plates.IRON)
                && !TRAPS.contains(n);
    }

    /**
     * Whether the tick that ends at {@code p} breaks one of the avoid toggles in {@code mask}: the body in a block to keep
     * out of, in water with {@code water} on, on a block to keep off, or a landing on farmland from higher than
     * {@link #TRAMPLE_FALL} with {@code crops} on. {@code wasOnGround} and {@code fall} are the player's onGround
     * before the tick and the fall up to its end (the fall distance before it plus the height lost in it).
     */
    static boolean hits(int mask, World w, boolean wasOnGround, double fall, PlayerSim p) {
        if (mask == 0) return false;
        if ((mask & WATER) != 0 && p.inWater) return true;
        Box bb = p.bb();
        int x0 = Mth.floor(bb.x0() + 1e-3), y0 = Mth.floor(bb.y0() + 1e-3), z0 = Mth.floor(bb.z0() + 1e-3);
        int x1 = Mth.floor(bb.x1() - 1e-3), y1 = Mth.floor(bb.y1() - 1e-3), z1 = Mth.floor(bb.z1() - 1e-3);
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++)
                    if (inside(mask, w.get(x, y, z), p.leatherBoots)) return true;
        if (!p.onGround) return false;
        // the blocks under the feet (0.2 down, as the game finds the block stepped on), every one the box stands over
        int yb = Mth.floor(p.y - 0.2);
        boolean landed = !wasOnGround;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                BlockState on = w.get(x, yb, z);
                if (standing(mask, on)) return true;
                if ((mask & CROPS) != 0 && landed && fall > TRAMPLE_FALL && on != null && on.name.equals("farmland")) return true;
            }
        return false;
    }
}
