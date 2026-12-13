package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.memory.RouteMemory;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Path;

/**
 * The route memory of the world being played (core RouteMemory): one file per world or server and dimension, in
 * .minecraft/minepather/routes/<singleplayer save or server address>/<dimension>.txt. Read when the player enters
 * that world, written when a remembered route is added or #forget runs. Game thread only.
 */
final class Memory {
    private static RouteMemory memory;
    private static Path file;
    /** The client world the memory belongs to; weak, so a world left behind isn't kept. */
    private static java.lang.ref.WeakReference<Object> level = new java.lang.ref.WeakReference<>(null);

    private Memory() {
    }

    /** The memory of the world and dimension the player is in, or null outside a world. */
    static RouteMemory current() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        if (mc.level != level.get()) {
            level = new java.lang.ref.WeakReference<>(mc.level);
            file = FabricLoader.getInstance().getGameDir().resolve("minepather").resolve("routes")
                    .resolve(safe(worldName(mc))).resolve(safe(Compat.dimension(mc.level).replace("minecraft:", "")) + ".txt");
            try {
                memory = RouteMemory.read(file);
            } catch (java.io.IOException | RuntimeException e) {
                // a broken file: start empty rather than stop the game; the next save replaces it
                memory = new RouteMemory();
                Messages.chat("couldn't read the route memory " + file + ": " + e.getMessage());
            }
        }
        return memory;
    }

    /** Writes the memory file if anything changed since it was last written. */
    static void save() {
        if (memory == null || file == null || !memory.takeChanged()) return;
        try {
            memory.write(file);
        } catch (java.io.IOException e) {
            Messages.chat("couldn't save the route memory: " + e.getMessage());
        }
    }

    /** The singleplayer save's folder name, or the server's address. */
    private static String worldName(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server != null)
            return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().getFileName().toString();
        var data = mc.getCurrentServer();
        return data != null ? data.ip : "unknown server";
    }

    /** A name that is safe as a file name on every system. */
    private static String safe(String s) {
        String t = s.replaceAll("[^A-Za-z0-9._-]", "_");
        return t.isEmpty() || t.startsWith(".") ? "_" + t : t;
    }
}
