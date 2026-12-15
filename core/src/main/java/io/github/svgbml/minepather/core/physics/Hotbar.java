package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.Trigger;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/**
 * The nine hotbar slots, as far as moves care: food, drinkable potions, wind charges, tridents, water buckets, empty
 * buckets and ender pearls, each with what the physics needs of it. Every other item is {@link Kind#OTHER}, which the
 * physics does nothing with. Immutable: a use that spends an item gives a new hotbar (so {@link PlayerSim#copy()}
 * stays one shallow clone).
 */
public final class Hotbar {
    public enum Kind { OTHER, FOOD, POTION, WIND_CHARGE, TRIDENT, WATER_BUCKET, BUCKET, ENDER_PEARL }

    /**
     * One slot's stack.
     *
     * @param kind      what the physics makes of it
     * @param id        the item id without {@code minecraft:}, for messages
     * @param count     how many, at least 1
     * @param useTicks  ticks of use until it takes effect (food and potions; Item.getUseDuration), else 0
     * @param nutrition food points eating it gives (FOOD), else 0
     * @param effect    what drinking it gives (POTION, the level 1 for amplifier 0), else null
     * @param riptide   the Riptide level (TRIDENT; 0: a plain trident, which riptide can't use), else 0
     */
    public record Stack(Kind kind, String id, int count, int useTicks, int nutrition, Trigger.Effect effect, int riptide) {
        /** The same stack with n items. */
        public Stack withCount(int n) {
            return new Stack(kind, id, n, useTicks, nutrition, effect, riptide);
        }
    }

    public static final int SLOTS = 9;
    public static final Hotbar EMPTY = new Hotbar(new Stack[SLOTS]);

    /** Ticks a potion takes to drink (PotionItem.getUseDuration, 1.16.5 to 1.21.11). */
    public static final int DRINK_TICKS = 32;
    /** Ticks food takes to eat (Item.getUseDuration: 32, 16 for fast food such as dried kelp). */
    public static final int EAT_TICKS = 32, FAST_EAT_TICKS = 16;

    /**
     * Food the game lets you eat with no side effect, and its nutrition (1.20.1 net.minecraft.world.food.Foods, read
     * with javap: FoodProperties.Builder.nutrition per field). Dried kelp is the one fast food (Builder.fast()).
     * Left out: food with an effect (raw chicken, rotten flesh, spider eyes, pufferfish, poisonous potatoes, golden
     * apples, suspicious stew), chorus fruit (it teleports) and honey (a drink of 40 ticks). The client reads the real
     * numbers from the stack.
     */
    static final Map<String, Integer> FOOD = Map.ofEntries(
            Map.entry("apple", 4), Map.entry("baked_potato", 5), Map.entry("beef", 3), Map.entry("beetroot", 1),
            Map.entry("beetroot_soup", 6), Map.entry("bread", 5), Map.entry("carrot", 3), Map.entry("cod", 2),
            Map.entry("cooked_beef", 8), Map.entry("cooked_chicken", 6), Map.entry("cooked_cod", 5),
            Map.entry("cooked_mutton", 6), Map.entry("cooked_porkchop", 8), Map.entry("cooked_rabbit", 5),
            Map.entry("cooked_salmon", 6), Map.entry("cookie", 2), Map.entry("dried_kelp", 1),
            Map.entry("golden_carrot", 6), Map.entry("melon_slice", 2), Map.entry("mushroom_stew", 6),
            Map.entry("mutton", 2), Map.entry("porkchop", 3), Map.entry("potato", 1), Map.entry("pumpkin_pie", 8),
            Map.entry("rabbit", 3), Map.entry("rabbit_stew", 10), Map.entry("salmon", 2));

    /** The effects a potion may give here: those PlayerSim takes (see PlayerSim.take). */
    static final java.util.Set<String> EFFECTS = java.util.Set.of("speed", "slowness", "jump_boost", "blindness",
            "slow_falling", "levitation", "dolphins_grace", "fire_resistance");

    private final Stack[] slots;

    private Hotbar(Stack[] slots) {
        this.slots = slots;
    }

    /** A hotbar holding these stacks from slot 0 up (null: empty); at most nine. */
    public static Hotbar of(Stack... stacks) {
        if (stacks.length > SLOTS) throw new IllegalArgumentException("a hotbar has " + SLOTS + " slots");
        return new Hotbar(Arrays.copyOf(stacks, SLOTS));
    }

    /** The stack in slot (0 to 8), or null for an empty slot. */
    public Stack get(int slot) {
        return slots[slot];
    }

    /** A new hotbar with s in slot (null, or a count of 0: empty). */
    public Hotbar with(int slot, Stack s) {
        Stack[] c = slots.clone();
        c[slot] = s == null || s.count() <= 0 ? null : s;
        return new Hotbar(c);
    }

    /** A new hotbar with one item fewer in slot. */
    public Hotbar spend(int slot) {
        Stack s = slots[slot];
        return s == null ? this : with(slot, s.withCount(s.count() - 1));
    }

    /**
     * A stack of food as the game's item gives it (the client reads the nutrition and use ticks off the stack, so a
     * server's or a mod's numbers count): {@link Kind#FOOD} for food eaten with no side effect (the ids of
     * {@link #FOOD}), else {@link Kind#OTHER}, which is never eaten. No nutrition or no use ticks: OTHER.
     */
    public static Stack food(String id, int count, int useTicks, int nutrition) {
        if (!FOOD.containsKey(id) || nutrition <= 0 || useTicks <= 0) return new Stack(Kind.OTHER, id, count, 0, 0, null, 0);
        return new Stack(Kind.FOOD, id, count, useTicks, nutrition, null, 0);
    }

    /**
     * A drinkable potion ({@code minecraft:potion}) whose one effect is e, as the game's item gives it: {@link Kind#POTION}
     * when e is jump boost or speed (what a route may drink for), else {@link Kind#OTHER} (null e: no effect, or more
     * than one).
     */
    public static Stack potion(int count, int useTicks, Trigger.Effect e) {
        if (e == null || useTicks <= 0 || !(e.name().equals("jump_boost") || e.name().equals("speed")))
            return new Stack(Kind.OTHER, "potion", count, 0, 0, null, 0);
        return new Stack(Kind.POTION, "potion", count, useTicks, 0, e, 0);
    }

    /** The first slot with a stack of kind k, or -1. */
    public int slotOf(Kind k) {
        for (int i = 0; i < SLOTS; i++) if (slots[i] != null && slots[i].kind() == k && slots[i].count() > 0) return i;
        return -1;
    }

    public boolean isEmpty() {
        for (Stack s : slots) if (s != null) return false;
        return true;
    }

    /**
     * One stack from a spec: an item id, an optional {@code *count}, and options after {@code :}. For example
     * {@code bread*4}; {@code potion:jump_boost:1:1800} (the effect, its amplifier and ticks); {@code trident:riptide:3};
     * {@code wind_charge*8}, {@code water_bucket}, {@code ender_pearl*16}. An id it doesn't know is {@link Kind#OTHER}.
     * A malformed spec throws IllegalArgumentException.
     */
    public static Stack parse(String spec) {
        String[] parts = spec.trim().toLowerCase(Locale.ROOT).split(":");
        String head = parts[0];
        int count = 1;
        int star = head.indexOf('*');
        if (star >= 0) {
            count = number(spec, head.substring(star + 1), 1, 64);
            head = head.substring(0, star);
        }
        if (head.isEmpty() || !head.matches("[a-z0-9_]+")) throw new IllegalArgumentException("item spec: no item in " + spec);
        String id = head;
        switch (id) {
            case "potion" -> {
                if (parts.length != 4) throw new IllegalArgumentException("item spec: a potion is potion:<effect>:<amplifier>:<ticks>, not " + spec);
                if (!EFFECTS.contains(parts[1])) throw new IllegalArgumentException("item spec: unknown effect " + parts[1]);
                int amp = number(spec, parts[2], 0, 254);
                int ticks = number(spec, parts[3], 1, 1_000_000);
                return new Stack(Kind.POTION, id, count, DRINK_TICKS, 0, new Trigger.Effect(parts[1], amp + 1, ticks), 0);
            }
            case "trident" -> {
                int level = 0;
                if (parts.length == 3 && parts[1].equals("riptide")) level = number(spec, parts[2], 0, 10);
                else if (parts.length != 1) throw new IllegalArgumentException("item spec: a trident is trident or trident:riptide:<level>, not " + spec);
                return new Stack(Kind.TRIDENT, id, count, 0, 0, null, level);
            }
            default -> {
                if (parts.length != 1) throw new IllegalArgumentException("item spec: " + id + " takes no options: " + spec);
                Integer food = FOOD.get(id);
                if (food != null)
                    return new Stack(Kind.FOOD, id, count, id.equals("dried_kelp") ? FAST_EAT_TICKS : EAT_TICKS, food, null, 0);
                Kind k = switch (id) {
                    case "wind_charge" -> Kind.WIND_CHARGE;
                    case "water_bucket" -> Kind.WATER_BUCKET;
                    case "bucket" -> Kind.BUCKET;
                    case "ender_pearl" -> Kind.ENDER_PEARL;
                    default -> Kind.OTHER;
                };
                return new Stack(k, id, count, 0, 0, null, 0);
            }
        }
    }

    private static int number(String spec, String v, int lo, int hi) {
        int n;
        try {
            n = Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("item spec: " + v + " in " + spec + " is not a number");
        }
        if (n < lo || n > hi) throw new IllegalArgumentException("item spec: " + v + " in " + spec + " must be " + lo + " to " + hi);
        return n;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Hotbar h && Arrays.equals(slots, h.slots);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(slots);
    }

    @Override
    public String toString() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < SLOTS; i++) {
            if (i > 0) b.append('|');
            Stack s = slots[i];
            b.append(s == null ? "_" : s.id() + (s.count() > 1 ? "*" + s.count() : ""));
        }
        return b.toString();
    }
}
