package io.github.svgbml.minepather.core.view;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Run statistics (#stats), per world: routes finished (trials, and gotos in MinePather+), jumps, falls, time on foot
 * and the hardest jump made. Fed the player once a game tick. A jump is a landing after 3 or more ticks in the air
 * that began going up; a fall is a landing after a drop of more than 3 blocks with health lower on that tick or the
 * next. Kept in the stats file under {@code "runs"}: {@code {world: {"routes", "jumps", "falls", "footTicks",
 * "hardest"}}}. Only Gson 2.8.0 calls.
 */
public final class RunStats {
    public static final String KEY = "runs";
    /** Ticks in the air a jump needs; blocks of drop a fall needs. */
    static final int AIR_TICKS = 3;
    static final double FALL = 3;

    public record Totals(int routes, int jumps, int falls, long footTicks, double hardest) {
    }

    private static final class Counts {
        int routes, jumps, falls;
        long footTicks;
        double hardest;

        Totals totals() {
            return new Totals(routes, jumps, falls, footTicks, hardest);
        }
    }

    private final Map<String, Counts> worlds = new LinkedHashMap<>();

    // the air time under way
    private boolean seen;
    private double lastY, top;
    private float lastHealth;
    private int air;
    private boolean rose;
    /** A long drop just landed: the health before it, checked this tick and the next. */
    private float fallHealth;
    private int fallTicks;
    private String fallWorld;

    private Counts counts(String world) {
        return worlds.computeIfAbsent(world, w -> new Counts());
    }

    /** One game tick of the player: feet height, on the ground, in water or lava, on a ladder, flying, blocks moved. */
    public void tick(String world, double y, boolean onGround, boolean inFluid, boolean climbing, boolean flying, double moved,
                     float health) {
        Counts c = counts(world);
        if (moved > 0 && !flying && !inFluid) c.footTicks++;
        if (fallTicks > 0) {
            if (health < fallHealth && world.equals(fallWorld)) {
                counts(fallWorld).falls++;
                fallTicks = 0;
            } else fallTicks--;
        }
        if (!seen || flying || inFluid || climbing) {
            air = 0; // a fresh start: no jump or fall across this
        } else if (!onGround) {
            if (air == 0) {
                rose = y > lastY;
                top = lastY;
            }
            air++;
            top = Math.max(top, y);
        } else if (air > 0) {
            if (air >= AIR_TICKS && rose) c.jumps++;
            if (top - y > FALL) {
                if (health < lastHealth) c.falls++;
                else {
                    fallHealth = lastHealth;
                    fallTicks = 1;
                    fallWorld = world;
                }
            }
            air = 0;
        }
        seen = true;
        lastY = y;
        lastHealth = health;
    }

    public void route(String world) {
        counts(world).routes++;
    }

    public void hardest(String world, double h) {
        Counts c = counts(world);
        c.hardest = Math.max(c.hardest, h);
    }

    public Totals of(String world) {
        Counts c = worlds.get(world);
        return c == null ? new Totals(0, 0, 0, 0, 0) : c.totals();
    }

    /** Every world's summed; the hardest of them all. */
    public Totals all() {
        Counts s = new Counts();
        for (Counts c : worlds.values()) {
            s.routes += c.routes;
            s.jumps += c.jumps;
            s.falls += c.falls;
            s.footTicks += c.footTicks;
            s.hardest = Math.max(s.hardest, c.hardest);
        }
        return s.totals();
    }

    /** Under {@code "runs"}; a value that isn't a number reads as 0. */
    public static RunStats read(JsonObject stats) {
        RunStats r = new RunStats();
        JsonElement all = stats.get(KEY);
        if (all == null || !all.isJsonObject()) return r;
        for (Map.Entry<String, JsonElement> w : all.getAsJsonObject().entrySet()) {
            if (!w.getValue().isJsonObject()) continue;
            JsonObject o = w.getValue().getAsJsonObject();
            Counts c = r.counts(w.getKey());
            c.routes = (int) Math.max(0, number(o.get("routes")));
            c.jumps = (int) Math.max(0, number(o.get("jumps")));
            c.falls = (int) Math.max(0, number(o.get("falls")));
            c.footTicks = (long) Math.max(0, number(o.get("footTicks")));
            c.hardest = Math.max(0, number(o.get("hardest")));
        }
        return r;
    }

    private static double number(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : 0;
    }

    public void write(JsonObject stats) {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Counts> w : worlds.entrySet()) {
            Counts c = w.getValue();
            JsonObject o = new JsonObject();
            o.addProperty("routes", c.routes);
            o.addProperty("jumps", c.jumps);
            o.addProperty("falls", c.falls);
            o.addProperty("footTicks", c.footTicks);
            o.addProperty("hardest", c.hardest);
            all.add(w.getKey(), o);
        }
        stats.add(KEY, all);
    }
}
