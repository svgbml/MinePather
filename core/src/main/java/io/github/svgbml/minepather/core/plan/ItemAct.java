package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.Pearl;
import io.github.svgbml.minepather.core.physics.PlayerSim;

import java.util.ArrayList;
import java.util.List;

/**
 * An item used at a plan's end ({@link Plan.Status#ITEM}): what it gives comes from the server (food, an effect, a
 * teleport), so a plan can't go on past it the way it goes on past a jump. The driver, the lab and the course do the
 * act, wait for its result and plan again, as they do with a lever.
 *
 * @param kind  what the act is
 * @param slot  the hotbar slot it uses, 0 to 8
 * @param yaw   where to look while doing it
 * @param pitch the aim's pitch, NaN to leave it (eating and drinking)
 * @param ticks how long it takes: the item's use ticks for eating and drinking, a pearl's flight
 * @param cell  the placed water's block {x, y, z} for {@link Kind#PICK_UP}, else null
 */
public record ItemAct(Kind kind, int slot, float yaw, float pitch, int ticks, int[] cell) {
    public enum Kind { EAT, DRINK, PEARL, PICK_UP }

    /**
     * The keys of the act, a tick each: for eating and drinking, {@link #ticks} ticks of the use key on the slot,
     * standing still; for picking up water, a tick of aim at it, then the use.
     */
    public List<Inputs> inputs() {
        switch (kind) {
            case EAT, DRINK -> {
                List<Inputs> in = new ArrayList<>(ticks);
                for (int k = 0; k < ticks; k++) in.add(Inputs.use(slot, yaw, pitch));
                return in;
            }
            case PICK_UP -> {
                return List.of(Inputs.aim(slot, yaw, pitch), Inputs.use(slot, yaw, pitch));
            }
            case PEARL -> {
                // the throw, then no keys while it flies
                List<Inputs> in = new ArrayList<>(Math.max(1, ticks));
                in.add(Inputs.use(slot, yaw, pitch));
                for (int k = 1; k < ticks; k++) in.add(Inputs.none(yaw));
                return in;
            }
            default -> throw new UnsupportedOperationException(kind + " acts are not played yet");
        }
    }

    /**
     * The player after act {@code a} from {@code p} (a copy; p is left alone). {@code spread} is the throw's spread
     * for a pearl, else null.
     */
    public static PlayerSim apply(PlayerSim p, ItemAct a, double[] spread) {
        PlayerSim q = p.copy();
        play(q, a, spread);
        return q;
    }

    /**
     * Act {@code a} on {@code q} itself: its keys, and for a pearl the teleport where the flight from q as it was
     * before the throw ends (Pearl.flight with {@code spread}), with its damage; a pearl that lands nowhere is lost.
     */
    public static void play(PlayerSim q, ItemAct a, double[] spread) {
        double[] f = landing(q, a, spread);
        int failed = q.failedUses;
        for (Inputs in : a.inputs()) q.tick(in);
        if (f != null && q.failedUses == failed) q.teleport(f[0], f[1], f[2], Pearl.DAMAGE);
    }

    /** For a pearl, where its flight from {@code before} (the player before the throw) teleports them, {x, y, z, ticks}; else null. */
    public static double[] landing(PlayerSim before, ItemAct a, double[] spread) {
        return a.kind == Kind.PEARL ? Pearl.flight(before.world, before.rules, before, a.yaw, a.pitch, spread, Pearl.MAX_TICKS, null) : null;
    }

    /**
     * Picking up the water p placed (PlayerSim.placedWater) with the empty bucket: aimed from the eye at the middle of
     * its block. Null when p placed none or holds no empty bucket.
     */
    static ItemAct pickUp(PlayerSim p) {
        int[] c = p.placedWater;
        int slot = p.hotbar.slotOf(io.github.svgbml.minepather.core.physics.Hotbar.Kind.BUCKET);
        if (c == null || slot < 0) return null;
        double dx = c[0] + 0.5 - p.x, dz = c[2] + 0.5 - p.z, dy = p.y + p.pose.eye - (c[1] + 0.5);
        double hd = Math.hypot(dx, dz);
        float yaw = hd < 0.05 ? p.yaw : GuideMap.yawTo(dx, dz);
        float pitch = (float) Math.toDegrees(Math.atan2(dy, hd));
        return new ItemAct(Kind.PICK_UP, slot, yaw, pitch, 2, c);
    }

    @Override
    public String toString() {
        return kind.name().toLowerCase(java.util.Locale.ROOT) + " (slot " + slot + ", " + ticks + " ticks)";
    }
}
