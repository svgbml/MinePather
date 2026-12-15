package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.view.FallWarning;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * #hazards: what round the player hurts or drops them, each kind by the rule the planner or the physics has for it.
 * <ul>
 *     <li>{@link Kind#LAVA_UNDER}: a floor with lava one or two blocks under it (a thin floor);</li>
 *     <li>{@link Kind#DEADLY_DROP}: beside a floor, a drop whose fall ({@link FallWarning#damageBelow}: water, slime,
 *     hay, beds, Feather Falling) costs more than allowed; the block marked is the air over it;</li>
 *     <li>{@link Kind#MAGMA}: a magma floor, without Fire Resistance (the planner sneaks over magma, so it is only
 *     marked);</li>
 *     <li>{@link Kind#POWDER_SNOW}: the top of powder snow, without leather boots;</li>
 *     <li>{@link Kind#HIDDEN_HOLE}: a carpet or leaves over nothing to stand on, with a fall under it past the limit.</li>
 * </ul>
 * A drop's ground past the bottom of the box counts as deadly (the box goes far down). Allowed damage
 * {@link Integer#MAX_VALUE} (#ignorefall) leaves drops and holes out.
 */
public final class Hazards {
    public enum Kind { LAVA_UNDER, DEADLY_DROP, MAGMA, POWDER_SNOW, HIDDEN_HOLE }

    public record Hazard(Kind kind, int x, int y, int z) {
    }

    public static final int MAX_RADIUS = 32, MAX = 512;
    /** A drop of fewer blocks than this costs nothing: no fall is played for it. */
    static final int SAFE_DEPTH = 4;

    private Hazards() {
    }

    /**
     * The hazards in box {x0, y0, z0, x1, y1, z1}: every floor of every column (a block with a collision box and room
     * over it), and what lies beside and under it; the {@link #MAX} nearest the feet of {@code rules}, nearest first.
     * {@code allowedDamage} is the fall damage a drop may cost, in half-hearts.
     */
    public static List<Hazard> scan(World w, int[] box, PlayerSim rules, int allowedDamage) {
        Set<Hazard> found = new LinkedHashSet<>();
        Map<Long, Boolean> deadly = new HashMap<>();
        boolean falls = allowedDamage != Integer.MAX_VALUE;
        for (int x = box[0]; x <= box[3]; x++)
            for (int z = box[2]; z <= box[5]; z++) {
                // from the top down, two blocks above and below the one looked at are at hand
                BlockState above2 = w.get(x, box[4] + 2, z), above = w.get(x, box[4] + 1, z);
                for (int y = box[4]; y >= box[1]; y--) {
                    BlockState st = w.get(x, y, z);
                    if (st != null && st.is(BlockState.POWDER_SNOW)) {
                        if (!rules.leatherBoots && (above == null || !above.is(BlockState.POWDER_SNOW)) && open(w, x, y + 1, z, above))
                            found.add(new Hazard(Kind.POWDER_SNOW, x, y, z));
                    } else if (floor(w, x, y, z, st) && open(w, x, y + 1, z, above) && open(w, x, y + 2, z, above2)) {
                        if (st.is(BlockState.MAGMA) && !rules.fireResistance) found.add(new Hazard(Kind.MAGMA, x, y, z));
                        if (lava(w.get(x, y - 1, z)) || open(w, x, y - 1, z, w.get(x, y - 1, z)) && lava(w.get(x, y - 2, z)))
                            found.add(new Hazard(Kind.LAVA_UNDER, x, y, z));
                        if (falls) {
                            if (hiding(st) && open(w, x, y - 1, z, w.get(x, y - 1, z))
                                    && deadly(w, box, rules, allowedDamage, x, y - 1, z, deadly))
                                found.add(new Hazard(Kind.HIDDEN_HOLE, x, y, z));
                            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                            for (int[] d : sides) {
                                int nx = x + d[0], nz = z + d[1];
                                if (nx < box[0] || nx > box[3] || nz < box[2] || nz > box[5]) continue; // unknown past the box
                                if (!open(w, nx, y + 1, nz, w.get(nx, y + 1, nz)) || !open(w, nx, y + 2, nz, w.get(nx, y + 2, nz))
                                        || !open(w, nx, y, nz, w.get(nx, y, nz))) continue;
                                if (deadly(w, box, rules, allowedDamage, nx, y + 1, nz, deadly))
                                    found.add(new Hazard(Kind.DEADLY_DROP, nx, y + 1, nz));
                            }
                        }
                    }
                    above2 = above;
                    above = st;
                }
            }
        double px = rules.x, py = rules.y, pz = rules.z;
        List<Hazard> out = new ArrayList<>(found);
        out.sort(Comparator.comparingDouble(h -> {
            double dx = h.x() + 0.5 - px, dy = h.y() + 0.5 - py, dz = h.z() + 0.5 - pz;
            return dx * dx + dy * dy + dz * dz;
        }));
        return out.size() > MAX ? new ArrayList<>(out.subList(0, MAX)) : out;
    }

    /** A block to stand on: a collision box, and no fluid (lava and water are no floor here). */
    private static boolean floor(World w, int x, int y, int z, BlockState st) {
        return st != null && !st.is(BlockState.FLUID_WATER) && !st.is(BlockState.FLUID_LAVA)
                && !Blocks.collision(w, x, y, z, st, null).isEmpty();
    }

    /** Room to be in or fall through: no collision box, no fluid, no powder snow, nothing to climb. */
    private static boolean open(World w, int x, int y, int z, BlockState st) {
        if (st == null) return true;
        return !st.is(BlockState.FLUID_WATER) && !st.is(BlockState.FLUID_LAVA) && !st.is(BlockState.POWDER_SNOW)
                && !st.is(BlockState.CLIMBABLE) && !st.is(BlockState.COBWEB) && Blocks.collision(w, x, y, z, st, null).isEmpty();
    }

    private static boolean lava(BlockState st) {
        return st != null && st.is(BlockState.FLUID_LAVA);
    }

    /** A block that looks like ground but may have none under it: a carpet (moss too) or leaves. */
    private static boolean hiding(BlockState st) {
        return st.name.endsWith("_carpet") || st.name.endsWith("leaves");
    }

    /**
     * Whether being let go at the feet block (x, y, z) costs more than allowed: no fall is played when the ground is
     * fewer than {@link #SAFE_DEPTH} blocks down; ground past the box's bottom is deadly. Kept per block.
     */
    private static boolean deadly(World w, int[] box, PlayerSim rules, int allowed, int x, int y, int z, Map<Long, Boolean> seen) {
        long k = World.key(x, y, z);
        Boolean known = seen.get(k);
        if (known != null) return known;
        boolean out;
        int depth = 0;
        int yy = y - 1;
        while (yy >= box[1] && open(w, x, yy, z, w.get(x, yy, z))) {
            depth++;
            yy--;
        }
        if (yy < box[1]) out = true;
        else if (depth < SAFE_DEPTH - 1) out = false;
        else out = FallWarning.damageBelow(w, x + 0.5, y, z + 0.5, rules) > allowed;
        seen.put(k, out);
        return out;
    }
}
