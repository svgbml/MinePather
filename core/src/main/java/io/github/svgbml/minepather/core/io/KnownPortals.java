package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.svgbml.minepather.core.plan.PortalLegs;
import io.github.svgbml.minepather.core.plan.PortalLegs.Link;
import io.github.svgbml.minepather.core.plan.PortalLegs.Portal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Nether portals remembered per world, and which led to which: kept in the config under {@code "portals"}:
 * {@code {"<world>": {"seen": [[dim, x, y, z], …], "links": [[dimA, x, y, z, dimB, x, y, z], …]}}}. A portal within 2
 * blocks of one known in the same dimension is that one; at most {@link #MAX} a world, the oldest goes first (with its
 * links).
 * <p>
 * A file without the key reads as none; a world that isn't an object, or a portal or link of the wrong shape, is
 * skipped and the rest still loads.
 */
public final class KnownPortals {
    public static final int MAX = 256;

    private static final class Known {
        final List<Portal> seen = new ArrayList<>();
        /** One per pair, as first linked. */
        final List<Link> links = new ArrayList<>();
    }

    private final Map<String, Known> worlds = new LinkedHashMap<>();

    private KnownPortals() {
    }

    public static KnownPortals read(JsonObject config) {
        KnownPortals k = new KnownPortals();
        JsonElement all = config.get("portals");
        if (all == null || !all.isJsonObject()) return k;
        for (Map.Entry<String, JsonElement> w : all.getAsJsonObject().entrySet()) {
            if (!w.getValue().isJsonObject()) continue;
            JsonObject o = w.getValue().getAsJsonObject();
            for (JsonElement e : array(o, "seen")) {
                Portal p = portal(e, 0, 4);
                if (p != null) k.saw(w.getKey(), p);
            }
            for (JsonElement e : array(o, "links")) {
                Portal a = portal(e, 0, 8), b = portal(e, 4, 8);
                if (a != null && b != null) k.link(w.getKey(), a, b);
            }
        }
        return k;
    }

    private static JsonArray array(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
    }

    /** The portal at {@code from} of an array of exactly {@code size}: a dimension and three numbers; null if not. */
    private static Portal portal(JsonElement e, int from, int size) {
        if (!e.isJsonArray() || e.getAsJsonArray().size() != size) return null;
        JsonArray a = e.getAsJsonArray();
        JsonElement d = a.get(from);
        if (!d.isJsonPrimitive() || !d.getAsJsonPrimitive().isString()) return null;
        int[] xyz = new int[3];
        for (int i = 0; i < 3; i++) {
            JsonElement n = a.get(from + 1 + i);
            if (!n.isJsonPrimitive() || !n.getAsJsonPrimitive().isNumber()) return null;
            xyz[i] = n.getAsInt();
        }
        return new Portal(d.getAsString(), xyz[0], xyz[1], xyz[2]);
    }

    public void write(JsonObject config) {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Known> w : worlds.entrySet()) {
            JsonObject o = new JsonObject();
            JsonArray seen = new JsonArray();
            for (Portal p : w.getValue().seen) {
                JsonArray a = new JsonArray();
                add(a, p);
                seen.add(a);
            }
            JsonArray links = new JsonArray();
            for (Link l : w.getValue().links) {
                JsonArray a = new JsonArray();
                add(a, l.from());
                add(a, l.to());
                links.add(a);
            }
            o.add("seen", seen);
            o.add("links", links);
            all.add(w.getKey(), o);
        }
        config.add("portals", all);
    }

    private static void add(JsonArray a, Portal p) {
        a.add(p.dimension());
        a.add(p.x());
        a.add(p.y());
        a.add(p.z());
    }

    /** Remembers p, unless a portal within 2 blocks in its dimension is known; returns the one kept. */
    public Portal saw(String world, Portal p) {
        Known k = worlds.computeIfAbsent(world, w -> new Known());
        for (Portal q : k.seen) if (PortalLegs.near(p, q)) return q;
        k.seen.add(p);
        while (k.seen.size() > MAX) {
            Portal old = k.seen.remove(0);
            k.links.removeIf(l -> l.from().equals(old) || l.to().equals(old));
        }
        return p;
    }

    /** Remembers that going through a let out at b (both are seen too); a pair is linked once, either way round. */
    public void link(String world, Portal a, Portal b) {
        Portal x = saw(world, a), y = saw(world, b);
        Known k = worlds.get(world);
        if (!k.seen.contains(x) || !k.seen.contains(y)) return; // the cap took one of them
        for (Link l : k.links)
            if (l.from().equals(x) && l.to().equals(y) || l.from().equals(y) && l.to().equals(x)) return;
        k.links.add(new Link(x, y));
    }

    /** The world's portals, oldest first. */
    public List<Portal> seen(String world) {
        Known k = worlds.get(world);
        return k == null ? List.of() : new ArrayList<>(k.seen);
    }

    /** The world's links, each both ways round. */
    public List<Link> links(String world) {
        Known k = worlds.get(world);
        List<Link> out = new ArrayList<>();
        if (k != null) for (Link l : k.links) {
            out.add(l);
            out.add(new Link(l.to(), l.from()));
        }
        return out;
    }
}
