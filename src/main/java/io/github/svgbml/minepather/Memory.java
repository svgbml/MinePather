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
        save(false);
    }

    /**
     * The same; with {@code backUp}, the file as it was is backed up first even when a backup was made less than
     * {@link #BACKUP_EVERY_MS} ago (before #forget, so #forget undo brings back what it forgot).
     */
    static void save(boolean backUp) {
        if (memory == null || file == null || !memory.takeChanged()) return;
        try {
            backup(backUp);
            memory.write(file);
        } catch (java.io.IOException e) {
            Messages.chat("couldn't save the route memory: " + e.getMessage());
        }
    }

    /** Backups kept: &lt;dim&gt;.txt.1 (the newest) to .5. */
    static final int BACKUPS = 5;
    /** At most one backup a minute, so a run of saves doesn't push the good copies out. */
    static final long BACKUP_EVERY_MS = 60_000;
    private static long lastBackup;

    /** Copies the file as it is to .1, shifting the older copies up to .5; nothing to do before the first write. */
    private static void backup(boolean now) throws java.io.IOException {
        if (!java.nio.file.Files.exists(file)) return;
        long t = System.currentTimeMillis();
        if (!now && t - lastBackup < BACKUP_EVERY_MS) return;
        lastBackup = t;
        for (int k = BACKUPS - 1; k >= 1; k--) {
            Path from = backupFile(k);
            if (java.nio.file.Files.exists(from))
                java.nio.file.Files.move(from, backupFile(k + 1), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        java.nio.file.Files.copy(file, backupFile(1), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static Path backupFile(int k) {
        return file.resolveSibling(file.getFileName() + "." + k);
    }

    /**
     * #forget undo: the newest backup becomes the memory in use, and is saved (the file it replaces becomes the
     * newest backup, so a second undo goes back to it). Returns the sections restored, or -1 without a backup.
     */
    static int restore() throws java.io.IOException {
        if (current() == null || !java.nio.file.Files.exists(backupFile(1))) return -1;
        RouteMemory old = RouteMemory.read(backupFile(1));
        Path tmp = file.resolveSibling(file.getFileName() + ".undo");
        java.nio.file.Files.copy(backupFile(1), tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        if (java.nio.file.Files.exists(file))
            java.nio.file.Files.move(file, backupFile(1), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        java.nio.file.Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        memory = old;
        return old.sections().size();
    }

    /** The folder memory files are shared through: #memory export writes there, #memory import reads from there. */
    static Path sharedFolder() {
        return MinePatherClient.folder("shared");
    }

    /** The name #memory export uses without one: the world (or server) and the dimension, like MyWorld-overworld. */
    static String defaultName() {
        Minecraft mc = Minecraft.getInstance();
        return safe(worldName(mc)) + "-" + safe(Compat.dimension(mc.level).replace("minecraft:", ""));
    }

    /**
     * #memory export: writes the memory in use (without a route #path only showed) to minepather/shared/&lt;name&gt;.txt
     * in the memory file's own format. Returns the file, or null outside a world.
     */
    static Path exportTo(String name) throws java.io.IOException {
        RouteMemory m = current();
        if (m == null) return null;
        Path to = sharedFolder().resolve(name + ".txt");
        m.write(to);
        return to;
    }

    /**
     * #memory import: adds the sections of minepather/shared/&lt;name&gt;.txt to the memory in use (RouteMemory.merge:
     * those it already has are left out), then saves it, backed up first so #forget undo takes the import out again.
     * Returns {added, already had}, or null outside a world. A file that doesn't read throws, with its line number.
     */
    static int[] importFrom(String name) throws java.io.IOException {
        RouteMemory m = current();
        if (m == null) return null;
        Path from = sharedFolder().resolve(name + ".txt");
        if (!java.nio.file.Files.isRegularFile(from)) throw new java.nio.file.NoSuchFileException(from.toString());
        RouteMemory other = RouteMemory.read(from);
        int added = m.merge(other);
        save(true);
        return new int[]{added, other.sections().size() - added};
    }

    /** The names of the files in minepather/shared/, without .txt, sorted; none when the folder isn't there. */
    static java.util.List<String> sharedFiles() {
        try (var files = java.nio.file.Files.list(sharedFolder())) {
            return files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".txt") && n.length() > 4)
                    .map(n -> n.substring(0, n.length() - 4)).filter(n -> n.matches("[A-Za-z0-9_.+-]+")).sorted().toList();
        } catch (java.io.IOException e) {
            return java.util.List.of();
        }
    }


    /** The block's name without "minecraft:" (stone, oak_log, air), or null where its chunk isn't loaded. */
    static String blockName(net.minecraft.client.multiplayer.ClientLevel level, int x, int y, int z) {
        if (level == null || !Compat.loaded(level, x >> 4, z >> 4)) return null;
        String id = Compat.blockId(level.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).getBlock());
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    /** The singleplayer save's folder name, or the server's address. */
    static String worldName(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server != null)
            return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().getFileName().toString();
        var data = mc.getCurrentServer();
        return data != null ? data.ip : "unknown server";
    }

    /** A name that is safe as a file name on every system. */
    static String safe(String s) {
        String t = s.replaceAll("[^A-Za-z0-9._-]", "_");
        return t.isEmpty() || t.startsWith(".") ? "_" + t : t;
    }
}
