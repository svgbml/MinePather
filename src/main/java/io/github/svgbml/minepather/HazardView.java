package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Hazards;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The hazard scanner (#hazards): a snapshot round the player (down to 64 below, as NearWorld), scanned by core Hazards
 * on the tools thread, with the fall damage the settings and your health allow. The boxes show for 30 s.
 */
final class HazardView {
    static final int DEFAULT_RADIUS = 16, MIN_RADIUS = 4, DOWN = NearWorld.DOWN;
    /** How long the boxes show, in ms. */
    static final long SHOWN_MS = 30_000;
    /** The boxes shown, and until when. Game thread. */
    private static List<Hazards.Hazard> shown = List.of();
    private static long until;
    private static java.lang.ref.WeakReference<Object> level = new java.lang.ref.WeakReference<>(null);
    private static boolean working;

    private HazardView() {
    }

    /** Starts a scan; returns an error to show, or null when it started (the chat says what it found). */
    static String start(Minecraft mc, int radius) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return "not in a world";
        if (working) return "still scanning";
        var lvl = mc.level;
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p);
        int[] box = {px - radius, Math.max(Compat.minY(lvl), py - DOWN), pz - radius, px + radius, Math.min(Compat.maxY(lvl), py + radius), pz + radius};
        Snapshot snap = new Snapshot(lvl, box[0], box[1], box[2], box[3], box[4], box[5]);
        PlayerSim rules = PlayerState.toSim(snap, p);
        PlanSettings s = MinePatherClient.DRIVER.settings;
        int health = (int) Math.ceil(p.getHealth());
        int allowed = s.ignoreFallDamage ? Integer.MAX_VALUE : Math.min(s.maxFallDamagePerJump, health - s.minHealth);
        working = true;
        MinePatherClient.TOOLS.execute(() -> {
            List<Hazards.Hazard> found = null;
            String line;
            try {
                found = Hazards.scan(snap.world, box, rules, allowed);
                line = summary(found, radius);
            } catch (RuntimeException e) {
                line = "the hazard scan failed: " + e;
            }
            List<Hazards.Hazard> got = found;
            String msg = line;
            mc.execute(() -> {
                working = false;
                if (mc.level != lvl) return; // another world by now
                if (got != null) {
                    shown = got;
                    until = System.currentTimeMillis() + SHOWN_MS;
                    level = new java.lang.ref.WeakReference<>(lvl);
                }
                Messages.chat(msg);
            });
        });
        return null;
    }

    /** {@code hazards within 16: 3 deadly drops, 1 lava under the floor}, or {@code no hazards within 16}. */
    static String summary(List<Hazards.Hazard> hs, int radius) {
        if (hs.isEmpty()) return "no hazards within " + radius;
        Map<Hazards.Kind, Integer> n = new EnumMap<>(Hazards.Kind.class);
        for (Hazards.Hazard h : hs) n.merge(h.kind(), 1, Integer::sum);
        StringBuilder b = new StringBuilder("hazards within " + radius + ": ");
        boolean first = true;
        for (Map.Entry<Hazards.Kind, Integer> e : n.entrySet()) {
            if (!first) b.append(", ");
            first = false;
            b.append(e.getValue()).append(' ').append(e.getValue() == 1 ? one(e.getKey()) : many(e.getKey()));
        }
        if (hs.size() >= Hazards.MAX) b.append(" (the ").append(Hazards.MAX).append(" nearest)");
        return b.toString();
    }

    private static String one(Hazards.Kind k) {
        return switch (k) {
            case LAVA_UNDER -> "lava under the floor";
            case DEADLY_DROP -> "deadly drop";
            case MAGMA -> "magma block";
            case POWDER_SNOW -> "powder snow";
            case HIDDEN_HOLE -> "hidden hole";
        };
    }

    private static String many(Hazards.Kind k) {
        return switch (k) {
            case LAVA_UNDER -> "lava under the floor";
            case DEADLY_DROP -> "deadly drops";
            case MAGMA -> "magma blocks";
            case POWDER_SNOW -> "powder snow";
            case HIDDEN_HOLE -> "hidden holes";
        };
    }

    /** The kind's word over its box. */
    static String word(Hazards.Kind k) {
        return switch (k) {
            case LAVA_UNDER -> "lava under";
            case DEADLY_DROP -> "deadly drop";
            case MAGMA -> "magma";
            case POWDER_SNOW -> "powder snow";
            case HIDDEN_HOLE -> "hidden hole";
        };
    }

    /** The kind's colour: by kind, not good or bad, so not from Palette. */
    static float[] colour(Hazards.Kind k) {
        return switch (k) {
            case LAVA_UNDER -> new float[]{1f, 0.45f, 0.1f};
            case DEADLY_DROP -> new float[]{1f, 0.15f, 0.15f};
            case MAGMA -> new float[]{0.8f, 0.3f, 0f};
            case POWDER_SNOW -> new float[]{0.75f, 0.9f, 1f};
            case HIDDEN_HOLE -> new float[]{0.75f, 0.35f, 1f};
        };
    }

    /** The boxes to draw now: none after 30 s, or in another world. */
    static List<Hazards.Hazard> shown(Minecraft mc) {
        if (shown.isEmpty()) return shown;
        if (System.currentTimeMillis() > until || mc.level == null || mc.level != level.get()) shown = List.of();
        return shown;
    }

    static void clear() {
        shown = List.of();
    }
}
