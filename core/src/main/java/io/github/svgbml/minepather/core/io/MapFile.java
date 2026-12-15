package io.github.svgbml.minepather.core.io;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A block area saved as JSON: what {@code /pk export} writes and the lab loads.
 * Blocks are run-length encoded palette indices in x, then z, then y order (index 0 is air).
 * A palette entry may carry the game's own collision boxes, so modded or odd blocks collide exactly as in-game.
 */
public final class MapFile {
    public String format = "minepather-map";
    public int version = 1;
    public String mc = "1.20.1";
    public int[] origin;
    public int[] size;
    public List<Entry> palette = new ArrayList<>();
    public int[] data;
    /** Optional: where the player stood when exporting {x, y, z, yaw}. */
    public double[] player;
    /** Optional: a goal block {x, y, z}. */
    public int[] goal;
    /** Optional: what the command blocks say, for the teleports and effects buttons and plates set off (see Trigger). */
    public List<Command> commands;

    public static final class Command {
        public int x, y, z;
        public String command;
        /** Runs by itself: "always active", or powered (a repeating one there picks players where they are; see Trigger). */
        public boolean running;

        public Command() {}

        public Command(int x, int y, int z, String command) {
            this(x, y, z, command, false);
        }

        public Command(int x, int y, int z, String command, boolean running) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.command = command;
            this.running = running;
        }
    }

    /** Adds the triggers these command blocks make to the world. */
    public static void addTriggers(World w, List<Command> commands) {
        if (commands == null || commands.isEmpty()) return;
        java.util.Map<Long, String> text = new java.util.HashMap<>();
        List<int[]> at = new ArrayList<>();
        java.util.Set<Long> running = new java.util.HashSet<>();
        for (Command c : commands) {
            text.put(World.key(c.x, c.y, c.z), c.command);
            at.add(new int[]{c.x, c.y, c.z});
            if (c.running) running.add(World.key(c.x, c.y, c.z));
        }
        w.triggers.addAll(io.github.svgbml.minepather.core.world.Trigger.find(w, text, at, running));
    }

    public static final class Entry {
        public String state;
        public double[][] boxes;

        public Entry() {}

        Entry(String state, double[][] boxes) {
            this.state = state;
            this.boxes = boxes;
        }
    }

    private static final Gson GSON = new GsonBuilder().create();

    /** Where {@link #of(Source, int, int, int, int, int, int)} reads blocks from; null means air. */
    public interface Source {
        BlockState get(int x, int y, int z);
    }

    /** Snapshot of the area between two corners (inclusive). */
    public static MapFile of(World w, int x1, int y1, int z1, int x2, int y2, int z2) {
        return of(w::get, x1, y1, z1, x2, y2, z2);
    }

    /** Same, reading from any source, so a large area never has to be held as a {@link World}. */
    public static MapFile of(Source w, int x1, int y1, int z1, int x2, int y2, int z2) {
        Builder b = new Builder(x1, y1, z1, x2, y2, z2);
        b.step(w, Long.MAX_VALUE);
        return b.finish();
    }

    /**
     * The given chunks ({chunkX, chunkZ} each) from {@code minY} to {@code maxY}: the box spans them all, and blocks
     * outside them are air without reading the source there.
     */
    public static MapFile ofChunks(Source w, List<int[]> chunks, int minY, int maxY) {
        if (chunks.isEmpty()) throw new IllegalArgumentException("no chunks");
        java.util.Set<Long> in = new java.util.HashSet<>();
        int x1 = Integer.MAX_VALUE, z1 = Integer.MAX_VALUE, x2 = Integer.MIN_VALUE, z2 = Integer.MIN_VALUE;
        for (int[] c : chunks) {
            in.add(chunkKey(c[0], c[1]));
            x1 = Math.min(x1, c[0]);
            z1 = Math.min(z1, c[1]);
            x2 = Math.max(x2, c[0]);
            z2 = Math.max(z2, c[1]);
        }
        Source only = (x, y, z) -> in.contains(chunkKey(x >> 4, z >> 4)) ? w.get(x, y, z) : null;
        return of(only, x1 << 4, minY, z1 << 4, (x2 << 4) + 15, maxY, (z2 << 4) + 15);
    }

    /** One long for a chunk's x and z. */
    public static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | (chunkZ & 0xffffffffL);
    }

    /**
     * Builds a map a part at a time: {@link #step} reads blocks until a deadline and picks up where it stopped, so a
     * big export can be spread over many game ticks instead of freezing the game.
     */
    public static final class Builder {
        private final MapFile m = new MapFile();
        private final Map<BlockState, Integer> ids = new HashMap<>();
        private final int ax, ay, az;
        private int[] runs = new int[1024];
        private int n, last = -1, count;
        /** Next row to read: y * size[2] + z. */
        private int row;

        public Builder(int x1, int y1, int z1, int x2, int y2, int z2) {
            ax = Math.min(x1, x2);
            ay = Math.min(y1, y2);
            az = Math.min(z1, z2);
            m.origin = new int[]{ax, ay, az};
            m.size = new int[]{Math.abs(x2 - x1) + 1, Math.abs(y2 - y1) + 1, Math.abs(z2 - z1) + 1};
            m.palette.add(new Entry("air", null));
        }

        /** Share of the rows read, 0 to 1. */
        public double progress() {
            return (double) row / ((long) m.size[1] * m.size[2]);
        }

        public boolean done() {
            return row >= m.size[1] * m.size[2];
        }

        /** Reads whole rows of x until {@code deadlineNanos} (System.nanoTime) or the end; true when all is read. */
        public boolean step(Source w, long deadlineNanos) {
            int rows = m.size[1] * m.size[2];
            while (row < rows) {
                int y = row / m.size[2], z = row % m.size[2];
                for (int x = 0; x < m.size[0]; x++) {
                    BlockState st = w.get(ax + x, ay + y, az + z);
                    int id = 0;
                    if (st != null) {
                        id = ids.computeIfAbsent(st, s -> {
                            m.palette.add(new Entry(s.toString(), toArrays(s.boxes)));
                            return m.palette.size() - 1;
                        });
                    }
                    if (id == last) {
                        count++;
                    } else {
                        if (count > 0) add(last, count);
                        last = id;
                        count = 1;
                    }
                }
                row++;
                if ((row & 15) == 0 && System.nanoTime() >= deadlineNanos) break;
            }
            return done();
        }

        private void add(int id, int len) {
            if (n + 2 > runs.length) runs = Arrays.copyOf(runs, runs.length * 2);
            runs[n++] = id;
            runs[n++] = len;
        }

        public MapFile finish() {
            if (count > 0) add(last, count);
            count = 0;
            m.data = Arrays.copyOf(runs, n);
            return m;
        }
    }

    public World toWorld() {
        World w = new World();
        BlockState[] states = new BlockState[palette.size()];
        for (int i = 0; i < states.length; i++) {
            Entry e = palette.get(i);
            BlockState st = BlockState.parse(e.state);
            if (st.name.equals("air") || st.name.equals("cave_air") || st.name.equals("void_air")) continue;
            states[i] = e.boxes == null ? st : new BlockState(st.name, st.props, fromArrays(e.boxes));
        }
        int pos = 0;
        for (int r = 0; r + 1 < data.length; r += 2) {
            BlockState st = states[data[r]];
            if (st == null) { // air: most of a big map
                pos += data[r + 1];
                continue;
            }
            for (int k = 0; k < data[r + 1]; k++, pos++) {
                int x = pos % size[0], z = (pos / size[0]) % size[2], y = pos / (size[0] * size[2]);
                w.set(origin[0] + x, origin[1] + y, origin[2] + z, st);
            }
        }
        addTriggers(w, commands);
        return w;
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ} of the saved area. */
    public int[] bounds() {
        return new int[]{origin[0], origin[1], origin[2],
                origin[0] + size[0] - 1, origin[1] + size[1] - 1, origin[2] + size[2] - 1};
    }

    public void write(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(this, out);
        }
    }

    public static MapFile read(Path file) throws IOException {
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            MapFile m = GSON.fromJson(in, MapFile.class);
            if (m == null || !"minepather-map".equals(m.format)) throw new IOException("not a MinePather map: " + file);
            String bad = m.validate();
            if (bad != null) throw new IOException("broken map " + file + ": " + bad);
            return m;
        } catch (JsonParseException e) {
            throw new IOException("broken map " + file + ": " + e.getMessage(), e);
        }
    }

    /**
     * What is wrong with a map read from a file, or null: checked once here, so a cut-off or hand-edited file fails
     * with a message instead of somewhere in {@link #toWorld}.
     */
    public String validate() {
        if (mc == null) return "no mc version";
        if (origin == null || origin.length != 3) return "origin needs x, y, z";
        if (size == null || size.length != 3) return "size needs x, y, z";
        long volume = 1;
        for (int k = 0; k < 3; k++) {
            if (size[k] <= 0) return "size must be positive";
            if ((long) origin[k] + size[k] - 1 > Integer.MAX_VALUE) return "area runs past the int range";
            volume *= size[k];
        }
        if (volume > Integer.MAX_VALUE) return "area too big";
        if (palette == null || palette.isEmpty()) return "no palette";
        for (Entry e : palette) {
            if (e == null || e.state == null) return "palette entry without a state";
            try {
                BlockState.parse(e.state);
            } catch (IllegalArgumentException x) {
                return x.getMessage();
            }
            if (e.boxes != null)
                for (double[] b : e.boxes) if (b == null || b.length != 6) return "box of " + e.state + " needs 6 numbers";
        }
        if (data == null || data.length % 2 != 0) return "data must be pairs of palette index and run length";
        long blocks = 0;
        for (int r = 0; r < data.length; r += 2) {
            if (data[r] < 0 || data[r] >= palette.size()) return "palette index " + data[r] + " out of range";
            if (data[r + 1] <= 0) return "run length " + data[r + 1] + " is not positive";
            blocks += data[r + 1];
        }
        if (blocks != volume) return "data holds " + blocks + " blocks, the size " + volume;
        if (player != null && player.length < 3) return "player needs x, y, z";
        if (goal != null && goal.length != 3) return "goal needs x, y, z";
        if (commands != null)
            for (Command c : commands) if (c == null || c.command == null) return "command block without a command";
        return null;
    }

    private static double[][] toArrays(List<Box> boxes) {
        if (boxes == null) return null;
        double[][] out = new double[boxes.size()][];
        for (int i = 0; i < out.length; i++) {
            Box b = boxes.get(i);
            out[i] = new double[]{b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1()};
        }
        return out;
    }

    private static List<Box> fromArrays(double[][] a) {
        List<Box> out = new ArrayList<>(a.length);
        for (double[] b : a) out.add(new Box(b[0], b[1], b[2], b[3], b[4], b[5]));
        return out;
    }
}
