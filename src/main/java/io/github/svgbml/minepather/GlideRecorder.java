package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.GlideTrace;
import io.github.svgbml.minepather.core.physics.MoveRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * #glide record: your own glide, tick by tick as the client ends each one (position, motion, look, gliding, on the
 * ground, a rocket near), written to minepather/glides/ for the physics tests (core GlideTraceTest replays them). It
 * stops by itself a second after you land from a glide, or after two minutes.
 */
final class GlideRecorder {
    /** Ticks on the ground after a glide before it stops. */
    static final int AFTER_LANDING = 20;
    /** The longest recording. */
    static final int MAX_TICKS = 2400;

    private static List<GlideTrace.Tick> ticks;
    private static Object level;
    private static boolean glided;
    private static int landedFor;

    private GlideRecorder() {
    }

    static boolean on() {
        return ticks != null;
    }

    /** Starts recording; returns what to say. */
    static String start(Minecraft mc) {
        if (mc.player == null || mc.level == null) return "not in a world";
        if (on()) return "already recording a glide (#glide record stop ends it)";
        ticks = new ArrayList<>();
        level = mc.level;
        glided = false;
        landedFor = 0;
        return "recording: glide now; it stops a second after you land, or with #glide record stop";
    }

    /** Every client tick, at its end. */
    static void tick(Minecraft mc) {
        if (ticks == null) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level != level) {
            Messages.chat(stop(mc));
            return;
        }
        boolean gliding = p.isFallFlying(), ground = Compat.onGround(p);
        ticks.add(new GlideTrace.Tick(p.getX(), p.getY(), p.getZ(), p.getDeltaMovement().x, p.getDeltaMovement().y,
                p.getDeltaMovement().z, Compat.yaw(p), Compat.pitch(p), gliding, ground, Compat.rocketNear(mc, p)));
        if (gliding) glided = true;
        landedFor = glided && ground && !gliding ? landedFor + 1 : 0;
        if (landedFor >= AFTER_LANDING || ticks.size() >= MAX_TICKS) Messages.chat(stop(mc));
    }

    /** Stops recording and writes the file if a glide is in it; returns what to say. */
    static String stop(Minecraft mc) {
        if (ticks == null) return "not recording a glide";
        List<GlideTrace.Tick> got = ticks;
        boolean any = glided;
        ticks = null;
        level = null;
        if (!any) return "glide recording stopped: no glide in it, nothing written";
        String name = MinePatherClient.stamp() + ".json";
        try {
            java.nio.file.Path dir = MinePatherClient.folder("glides");
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Files.writeString(dir.resolve(name), new GlideTrace(MoveRules.current.version, got).write());
        } catch (java.io.IOException | RuntimeException e) {
            return "couldn't write the glide: " + e;
        }
        return String.format(java.util.Locale.ROOT, "glide recorded: %,d ticks, in minepather/glides/%s", got.size(), name);
    }
}
