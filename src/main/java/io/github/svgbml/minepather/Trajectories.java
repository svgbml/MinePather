package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.Projectile;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The trajectory preview (#looks trajectory): while the player holds something to throw (a snowball, egg, ender pearl,
 * potion, bottle o' enchanting, wind charge), draws a bow or a trident, or holds a loaded crossbow, where it would fly
 * ({@link Projectile}), worked out here and drawn by PathRender. A bow shows the shot at the power drawn so far and,
 * faint, at full power; a multishot crossbow its three shots; a riptide trident none (it throws you, not itself).
 * <p>
 * The blocks come from the loaded world into a small core World, 8×8×8 at a time as the flight reaches them, kept for
 * {@link #KEEP} ticks; a flight is worked out again only when the player moves, turns, or the item or draw changes.
 */
final class Trajectories {
    private Trajectories() {
    }

    /**
     * One line to draw: its flight, faint (a bow's full-power shot while drawing), and whether it is an ender pearl,
     * whose landing shows where you end up.
     */
    record Shot(Projectile.Flight flight, boolean faint, boolean pearl) {
    }

    /** How many ticks the copied blocks are kept before they are read again. */
    static final int KEEP = 10;
    /** The longest flight followed, in ticks: a full bow shot comes down from 100 blocks up within it. */
    static final int MAX_TICKS = 200;
    private static final int CUBE = 8;

    private static World world;
    private static Object worldOf;
    private static long worldAt;
    private static final Set<Long> cubes = new HashSet<>();
    private static MapFile.Source source;

    private static List<Shot> last = List.of();
    private static Object[] lastKey;

    /** The shots to draw this frame; empty when the player holds nothing that flies. */
    static List<Shot> shots(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || p.isSpectator()) return List.of();
        ItemStack stack;
        Projectile.Kind kind;
        int drawn = 0;
        int[] load = null;
        if (p.isUsingItem()) {
            // a bow or a trident being drawn
            stack = p.getUseItem();
            kind = Projectile.Kind.ofItem(Compat.itemId(stack));
            if (kind != Projectile.Kind.ARROW && kind != Projectile.Kind.TRIDENT) return List.of();
            if (kind == Projectile.Kind.TRIDENT && Compat.enchantmentOn(p, stack, "riptide") > 0) return List.of();
            drawn = p.getTicksUsingItem();
        } else {
            // the hand a right click uses: the main hand, else the off hand when the main hand has nothing that flies
            stack = p.getMainHandItem();
            kind = Projectile.Kind.ofItem(Compat.itemId(stack));
            if (kind == null) {
                stack = p.getOffhandItem();
                kind = Projectile.Kind.ofItem(Compat.itemId(stack));
            }
            // a bow and a trident fly only while drawn
            if (kind == null || kind == Projectile.Kind.ARROW || kind == Projectile.Kind.TRIDENT) return List.of();
            if (kind == Projectile.Kind.CROSSBOW_ARROW) {
                load = Compat.crossbowLoad(stack);
                if (load == null) return List.of();
                if (load[1] == 1) kind = Projectile.Kind.FIREWORK;
            }
        }
        float pt = Compat.partialTick(mc);
        double x = p.xo + (p.getX() - p.xo) * pt, y = p.yo + (p.getY() - p.yo) * pt, z = p.zo + (p.getZ() - p.zo) * pt;
        float yaw = Compat.yaw(p), pitch = Compat.pitch(p);
        long tick = level.getGameTime();
        Object[] key = {level, tick, x, y, z, yaw, pitch, kind, drawn, load == null ? 0 : load[0], load == null ? 0 : load[2],
                Compat.itemId(stack)};
        if (lastKey != null && java.util.Arrays.equals(key, lastKey)) return last;
        lastKey = key;

        MoveRules r = MoveRules.current;
        World w = world(level, tick);
        // the motion the throw adds: from 1.21 what the client sent (the last tick's move); before, the server's own
        // copy of the player, whose y falls as the client's does
        Projectile.Shooter s = Projectile.Shooter.ofClient(r, x, y, z, p.getEyeHeight(), p.getX() - p.xo, p.getY() - p.yo,
                p.getZ() - p.zo, p.getDeltaMovement().y, Compat.onGround(p));
        List<Shot> out = new ArrayList<>();
        boolean pearl = kind == Projectile.Kind.ENDER_PEARL;
        if (kind == Projectile.Kind.ARROW) {
            float power = Projectile.bowPower(drawn);
            if (power >= Projectile.MIN_BOW_POWER) out.add(new Shot(fly(p, level, w, r, kind, s, yaw, pitch, power * 3.0F, 0, MAX_TICKS), false, false));
            if (power < 1) out.add(new Shot(fly(p, level, w, r, kind, s, yaw, pitch, 3.0F, 0, MAX_TICKS), true, false));
        } else if (load != null) {
            // FireworkRocketEntity: lifetime 10 × (1 + flight) + nextInt(6) + nextInt(7); followed to the latest burst
            int ticks = kind == Projectile.Kind.FIREWORK ? 10 * (1 + load[2]) + 11 : MAX_TICKS;
            float[] angles = load[0] > 1 ? new float[]{0, -10, 10} : new float[]{0};
            for (float a : angles) out.add(new Shot(fly(p, level, w, r, kind, s, yaw, pitch, Float.NaN, a, ticks), false, false));
        } else {
            out.add(new Shot(fly(p, level, w, r, kind, s, yaw, pitch, Float.NaN, 0, MAX_TICKS), false, pearl));
        }
        last = out;
        return out;
    }

    /**
     * A flight, with the entities it could hit: flown once through the blocks only, then again with the entities in
     * reach of that line (ProjectileUtil.canHitEntity: not spectators, alive and pickable; not you or what you ride).
     */
    private static Projectile.Flight fly(LocalPlayer p, ClientLevel level, World w, MoveRules r, Projectile.Kind k,
                                         Projectile.Shooter s, float yaw, float pitch, float speed, float angle, int ticks) {
        Projectile.Loader loader = Trajectories::load;
        Projectile.Flight f = Projectile.fly(w, r, k, s, yaw, pitch, speed, angle, null, ticks, loader);
        double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double[] q : f.points())
            for (int i = 0; i < 3; i++) {
                b[i] = Math.min(b[i], q[i]);
                b[i + 3] = Math.max(b[i + 3], q[i]);
            }
        if (f.points().isEmpty()) return f;
        Entity ride = p.getVehicle();
        List<Entity> near = level.getEntities(p, new AABB(b[0] - 1, b[1] - 1, b[2] - 1, b[3] + 1, b[4] + 1, b[5] + 1),
                e -> e != ride && !e.isSpectator() && e.isAlive() && e.isPickable());
        if (near.isEmpty()) return f;
        double[] boxes = new double[near.size() * 6];
        for (int i = 0; i < near.size(); i++) {
            AABB a = near.get(i).getBoundingBox();
            boxes[i * 6] = a.minX;
            boxes[i * 6 + 1] = a.minY;
            boxes[i * 6 + 2] = a.minZ;
            boxes[i * 6 + 3] = a.maxX;
            boxes[i * 6 + 4] = a.maxY;
            boxes[i * 6 + 5] = a.maxZ;
        }
        return Projectile.fly(w, r, k, s, yaw, pitch, speed, angle, boxes, ticks, loader);
    }

    /** The core World the flights read, emptied every {@link #KEEP} ticks and in another level. */
    private static World world(ClientLevel level, long tick) {
        if (world == null || worldOf != level || tick - worldAt >= KEEP || tick < worldAt) {
            world = new World();
            world.minY = Compat.minY(level);
            worldOf = level;
            worldAt = tick;
            cubes.clear();
            source = Snapshot.source(level);
        }
        return world;
    }

    /** Projectile.Loader: copies the 8×8×8 cubes the box touches that aren't copied yet. */
    private static void load(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int cx = Math.floorDiv(x0, CUBE); cx <= Math.floorDiv(x1, CUBE); cx++)
            for (int cy = Math.floorDiv(y0, CUBE); cy <= Math.floorDiv(y1, CUBE); cy++)
                for (int cz = Math.floorDiv(z0, CUBE); cz <= Math.floorDiv(z1, CUBE); cz++) {
                    if (!cubes.add(World.key(cx, cy, cz))) continue;
                    for (int x = cx * CUBE; x < cx * CUBE + CUBE; x++)
                        for (int y = cy * CUBE; y < cy * CUBE + CUBE; y++)
                            for (int z = cz * CUBE; z < cz * CUBE + CUBE; z++) {
                                BlockState st = source.get(x, y, z);
                                if (st != null) world.set(x, y, z, st);
                            }
                }
    }
}
