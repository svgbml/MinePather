package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.io.TrialRecords;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A recorded run for the best-run ghost: feet and yaw once a tick, at most {@link #MAX_TICKS} (20 minutes). Played back
 * at a tick with a fraction, between the two ticks round it; across a step longer than {@link #TELEPORT} (a server
 * setting you back) it shows the later tick instead of sliding across.
 * <p>
 * The file: gzip of {@code MPG}, a version byte (1), the tick count (an int), then x, y, z and yaw as four floats a tick.
 */
public final class GhostRun {
    public static final int MAX_TICKS = 24_000;
    static final double TELEPORT = 8;
    static final int VERSION = 1;

    private float[] data = new float[4 * 256];
    private int size;
    private boolean refused;

    public GhostRun() {
    }

    /** One tick of the run; false past the cap (the run is still timed, its ghost isn't kept). */
    public boolean add(double x, double y, double z, float yaw) {
        if (size >= MAX_TICKS) {
            refused = true;
            return false;
        }
        if (4 * size + 4 > data.length) data = Arrays.copyOf(data, Math.min(4 * MAX_TICKS, data.length * 2));
        int i = 4 * size++;
        data[i] = (float) x;
        data[i + 1] = (float) y;
        data[i + 2] = (float) z;
        data[i + 3] = yaw;
        return true;
    }

    public int size() {
        return size;
    }

    /** Every tick of the run was kept: no tick came past the cap. */
    public boolean complete() {
        return !refused;
    }

    /** x, y, z and yaw at {@code tick} (with a fraction); the first before 0, the last past the end, null when empty. */
    public double[] at(double tick) {
        if (size == 0) return null;
        if (!(tick > 0)) return point(0);
        if (tick >= size - 1) return point(size - 1);
        int a = (int) Math.floor(tick);
        double f = tick - a;
        if (f == 0) return point(a);
        double[] p = point(a), q = point(a + 1);
        double dx = q[0] - p[0], dy = q[1] - p[1], dz = q[2] - p[2];
        if (dx * dx + dy * dy + dz * dz > TELEPORT * TELEPORT) return q;
        double turn = ((q[3] - p[3]) % 360 + 540) % 360 - 180;
        return new double[]{p[0] + dx * f, p[1] + dy * f, p[2] + dz * f, p[3] + turn * f};
    }

    private double[] point(int t) {
        int i = 4 * t;
        return new double[]{data[i], data[i + 1], data[i + 2], data[i + 3]};
    }

    public void write(OutputStream out) throws IOException {
        GZIPOutputStream gz = new GZIPOutputStream(out);
        DataOutputStream d = new DataOutputStream(new BufferedOutputStream(gz));
        d.writeBytes("MPG");
        d.writeByte(VERSION);
        d.writeInt(size);
        for (int i = 0; i < 4 * size; i++) d.writeFloat(data[i]);
        d.flush();
        gz.finish();
    }

    /** @throws IOException for a file that isn't a ghost, is cut short, or comes from a newer MinePather */
    public static GhostRun read(InputStream in) throws IOException {
        DataInputStream d = new DataInputStream(new GZIPInputStream(in));
        try {
            byte[] magic = new byte[3];
            d.readFully(magic);
            if (magic[0] != 'M' || magic[1] != 'P' || magic[2] != 'G') throw new IOException("not a ghost file");
            int version = d.readUnsignedByte();
            if (version > VERSION) throw new IOException("a ghost made by a newer MinePather");
            int n = d.readInt();
            if (n < 0 || n > MAX_TICKS) throw new IOException("not a ghost file (" + n + " ticks)");
            GhostRun g = new GhostRun();
            g.data = new float[Math.max(4, 4 * n)];
            for (int i = 0; i < 4 * n; i++) g.data[i] = d.readFloat();
            g.size = n;
            return g;
        } catch (EOFException e) {
            throw new IOException("a ghost file cut short");
        }
    }

    /**
     * Offers the finished run to the records; when it is a new best, its ghost goes to {@code file} (through a temporary
     * file and a move), or, when the ghost didn't keep every tick, the old ghost is deleted, as it is no longer the best
     * run's. True when it is a new best.
     */
    public static boolean keepIfBest(TrialRecords r, Path file, String world, String course, int ticks, int[] splits,
                                     LocalDate day, GhostRun g) throws IOException {
        if (!r.offer(world, course, ticks, splits, day)) return false;
        if (g == null || !g.complete() || g.size() == 0) {
            Files.deleteIfExists(file);
            return true;
        }
        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, file.getFileName().toString(), ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(tmp)) {
                g.write(out);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
        return true;
    }
}
