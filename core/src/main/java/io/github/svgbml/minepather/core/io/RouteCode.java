package io.github.svgbml.minepather.core.io;

import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;
import io.github.svgbml.minepather.core.plan.Goal;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;

/**
 * A route as a code to paste to a friend (#share, #import): its legs (the checkpoints, then the goal) and the
 * remembered sections it uses, in one line of text.
 *
 * <p>The code is {@code mp1:} and then base64url (no padding) of zlib-packed bytes (deflate with an Adler-32 check, so
 * a code with a wrong character doesn't read). The {@code 1} is the format's version: a later format gets
 * {@code mp2:}, which this version refuses. The bytes, written with a DataOutputStream:
 * <ul>
 * <li>the dimension ({@code writeUTF}; {@code minecraft:} left out);</li>
 * <li>a varint count of legs, each a kind byte: 0 a block (zigzag varints x y z), 1 a height (zigzag y), 2 the
 * surface, 3 an area (zigzag x1 z1 x2 z2), 4 any other goal as its text ({@code writeUTF}, read by Goal.parse);</li>
 * <li>a varint count of sections, each: its kind as a byte, an index into {@link #KINDS}; a varint number; a zigzag
 * varint of the day it was walked ({@code toEpochDay}); a varint count of positions; the first position as zigzag
 * x y z, then each next one as zigzag differences from the one before; and the varint index of {@code most} among the
 * positions, or the count and then {@code most} in full.</li>
 * </ul>
 * A section's blocks and route number are left out: walking the route fills the blocks in again.
 */
public final class RouteCode {
    private RouteCode() {
    }

    /** What a code holds: legs (all but the last are checkpoints, blocks), sections with route 0 and no blocks. */
    public record Decoded(List<Goal> legs, List<Section> sections, String dimension) {
    }

    public static final String PREFIX = "mp1:";
    /** The section kinds by their number in a code; new kinds go at the end. */
    static final Kind[] KINDS = {Kind.GROUND, Kind.UP_CLIMB, Kind.ACROSS_CLIMB, Kind.PLATFORM, Kind.TOP_PLATFORM};
    /** Caps on what a code may unpack to, so a made-up code can't fill the memory. */
    public static final int MAX_BYTES = 1 << 20, MAX_LEGS = 256, MAX_SECTIONS = 4096, MAX_POSITIONS = 65536;

    private static final int BLOCK = 0, HEIGHT = 1, SURFACE = 2, AREA = 3, TEXT = 4;

    public static String encode(List<Goal> legs, List<Section> sections, String dimension) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes, new Deflater(Deflater.BEST_COMPRESSION)))) {
            out.writeUTF(dimension.startsWith("minecraft:") ? dimension.substring("minecraft:".length()) : dimension);
            varint(out, legs.size());
            for (Goal g : legs) {
                if (g instanceof Goal.Block b) {
                    out.writeByte(BLOCK);
                    zigzag(out, b.x());
                    zigzag(out, b.y());
                    zigzag(out, b.z());
                } else if (g instanceof Goal.Height h) {
                    out.writeByte(HEIGHT);
                    zigzag(out, h.y());
                } else if (g instanceof Goal.Surface) {
                    out.writeByte(SURFACE);
                } else if (g instanceof Goal.Area a) {
                    out.writeByte(AREA);
                    zigzag(out, a.x1());
                    zigzag(out, a.z1());
                    zigzag(out, a.x2());
                    zigzag(out, a.z2());
                } else {
                    out.writeByte(TEXT);
                    out.writeUTF(g.toString());
                }
            }
            varint(out, sections.size());
            for (Section s : sections) {
                out.writeByte(kindIndex(s.kind()));
                varint(out, s.number());
                zigzag(out, s.walked().toEpochDay());
                List<Pos> at = s.at();
                varint(out, at.size());
                Pos last = null;
                for (Pos p : at) {
                    zigzag(out, last == null ? p.x() : (long) p.x() - last.x());
                    zigzag(out, last == null ? p.y() : (long) p.y() - last.y());
                    zigzag(out, last == null ? p.z() : (long) p.z() - last.z());
                    last = p;
                }
                int most = at.indexOf(s.most());
                if (most >= 0) varint(out, most);
                else {
                    varint(out, at.size());
                    zigzag(out, s.most().x());
                    zigzag(out, s.most().y());
                    zigzag(out, s.most().z());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e); // a byte array doesn't fail
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    /** Reads a code (spaces and line breaks anywhere are ignored); IllegalArgumentException with a short reason if it can't. */
    public static Decoded decode(String code) {
        String c = code.replaceAll("\\s+", "");
        int colon = c.indexOf(':');
        if (colon < 3 || !c.startsWith("mp") || !c.substring(2, colon).matches("\\d{1,9}"))
            throw new IllegalArgumentException("not a MinePather route code (they start with " + PREFIX + ")");
        int version = Integer.parseInt(c.substring(2, colon));
        if (version > 1) throw new IllegalArgumentException("made by a newer MinePather (format " + version + "): update to read it");
        if (version < 1) throw new IllegalArgumentException("not a MinePather route code (they start with " + PREFIX + ")");
        byte[] packed;
        try {
            packed = Base64.getUrlDecoder().decode(c.substring(colon + 1));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("not a route code: it has characters a code doesn't");
        }
        if (packed.length == 0) throw new IllegalArgumentException("the code is empty after " + PREFIX);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(unpack(packed)));
        try {
            String dimension = in.readUTF();
            if (!dimension.contains(":")) dimension = "minecraft:" + dimension;
            int nLegs = count(in, MAX_LEGS, "legs");
            if (nLegs == 0) throw new IllegalArgumentException("the code has no goal");
            List<Goal> legs = new ArrayList<>();
            for (int i = 0; i < nLegs; i++) {
                int kind = in.readUnsignedByte();
                Goal g = switch (kind) {
                    case BLOCK -> new Goal.Block(unzigzag(in), unzigzag(in), unzigzag(in));
                    case HEIGHT -> new Goal.Height(unzigzag(in));
                    case SURFACE -> new Goal.Surface();
                    case AREA -> new Goal.Area(unzigzag(in), unzigzag(in), unzigzag(in), unzigzag(in));
                    case TEXT -> Goal.parse(in.readUTF());
                    default -> throw new IllegalArgumentException("a goal of a kind this version doesn't know (" + kind + ")");
                };
                if (i < nLegs - 1 && !(g instanceof Goal.Block))
                    throw new IllegalArgumentException("checkpoint " + (i + 1) + " isn't a block: " + g);
                legs.add(g);
            }
            int nSections = count(in, MAX_SECTIONS, "sections");
            List<Section> sections = new ArrayList<>();
            int positions = 0;
            for (int i = 0; i < nSections; i++) {
                int k = in.readUnsignedByte();
                if (k >= KINDS.length) throw new IllegalArgumentException("a section of a kind this version doesn't know (" + k + ")");
                int number = readVarint(in);
                LocalDate walked = LocalDate.ofEpochDay(unzigzagLong(in));
                int n = count(in, MAX_POSITIONS - positions, "positions");
                if (n == 0) throw new IllegalArgumentException("a section without positions");
                positions += n;
                List<Pos> at = new ArrayList<>(n);
                long x = 0, y = 0, z = 0;
                for (int j = 0; j < n; j++) {
                    x += unzigzagLong(in);
                    y += unzigzagLong(in);
                    z += unzigzagLong(in);
                    if (x != (int) x || y != (int) y || z != (int) z)
                        throw new IllegalArgumentException("the code doesn't read: a coordinate is too big");
                    at.add(new Pos((int) x, (int) y, (int) z));
                }
                int m = readVarint(in);
                Pos most;
                if (m >= 0 && m < n) most = at.get(m);
                else if (m == n) most = new Pos(unzigzag(in), unzigzag(in), unzigzag(in));
                else throw new IllegalArgumentException("a section's most-stood-on position is out of range");
                sections.add(new Section(KINDS[k], number, 0, at, most, walked));
            }
            if (in.read() != -1) throw new IllegalArgumentException("the code has more in it than a route");
            return new Decoded(List.copyOf(legs), List.copyOf(sections), dimension);
        } catch (EOFException e) {
            throw new IllegalArgumentException("the code is cut short");
        } catch (IOException e) {
            throw new IllegalArgumentException("the code doesn't read: " + e.getMessage());
        } catch (java.time.DateTimeException e) {
            throw new IllegalArgumentException("a section has a date that can't be");
        }
    }

    /** The zlib-packed bytes, unpacked; at most {@link #MAX_BYTES}. */
    private static byte[] unpack(byte[] packed) {
        Inflater inf = new Inflater();
        try {
            inf.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary()))
                    throw new IllegalArgumentException("the code is cut short");
                out.write(buf, 0, n);
                if (out.size() > MAX_BYTES) throw new IllegalArgumentException("the code unpacks too big (over " + MAX_BYTES / 1024 + " KB)");
            }
            if (inf.getRemaining() > 0) throw new IllegalArgumentException("the code has more in it than a route");
            return out.toByteArray();
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("not a route code: it doesn't unpack");
        } finally {
            inf.end();
        }
    }

    private static int kindIndex(Kind k) {
        for (int i = 0; i < KINDS.length; i++) if (KINDS[i] == k) return i;
        throw new IllegalArgumentException("no code for section kind " + k);
    }

    /** A varint count, at most max. */
    private static int count(DataInputStream in, int max, String what) throws IOException {
        int n = readVarint(in);
        if (n < 0 || n > max) throw new IllegalArgumentException("the code has too many " + what);
        return n;
    }

    private static void varint(DataOutputStream out, long v) throws IOException {
        while ((v & ~0x7FL) != 0) {
            out.writeByte((int) (v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.writeByte((int) v);
    }

    /** An int written as a varint (a negative one takes 5 bytes and comes back as written). */
    private static void varint(DataOutputStream out, int v) throws IOException {
        varint(out, v & 0xFFFFFFFFL);
    }

    private static void zigzag(DataOutputStream out, long v) throws IOException {
        varint(out, (v << 1) ^ (v >> 63));
    }

    private static void zigzag(DataOutputStream out, int v) throws IOException {
        zigzag(out, (long) v);
    }

    private static long readVarLong(DataInputStream in) throws IOException {
        long v = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            int b = in.readUnsignedByte();
            v |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return v;
        }
        throw new IllegalArgumentException("the code doesn't read: a number is too long");
    }

    private static int readVarint(DataInputStream in) throws IOException {
        long v = readVarLong(in);
        if (v >>> 32 != 0) throw new IllegalArgumentException("the code doesn't read: a number is too big");
        return (int) v;
    }

    private static long unzigzagLong(DataInputStream in) throws IOException {
        long v = readVarLong(in);
        return (v >>> 1) ^ -(v & 1);
    }

    private static int unzigzag(DataInputStream in) throws IOException {
        long v = unzigzagLong(in);
        if (v != (int) v) throw new IllegalArgumentException("the code doesn't read: a coordinate is too big");
        return (int) v;
    }
}
