package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A button or pressure plate wired to command blocks that teleport you or change your effects. For a button
 * ({@link #button} says where), the trigger box (inclusive feet-block coordinates) is where you can press it from:
 * on the ground in there, the use key sets it off. For a plate, the box is the plate, and touching it is enough (see
 * {@link #touches}), in the air too. For an {@link #area} (a repeating command block that runs by itself, picking
 * players by where they are), the box holds the feet blocks it may pick you in, and being picked is enough.
 *
 * @param to      where it teleports you {x, y, z}, or null
 * @param effects what it does to your effects, in order
 * @param where   where the commands pick you (a selector's distance or dx/dy/dz); all must hold, none: anywhere
 * @param area    a repeating command block's area, set off by being in it (see above)
 */
public record Trigger(int x1, int y1, int z1, int x2, int y2, int z2, int[] button, double[] to, List<Effect> effects,
                      List<Zone> where, boolean area) {
    public Trigger(int x1, int y1, int z1, int x2, int y2, int z2, int[] button, double[] to, List<Effect> effects) {
        this(x1, y1, z1, x2, y2, z2, button, to, effects, List.of(), false);
    }

    /**
     * Where a selector picks a player, as the game works it out (EntitySelector): the feet within {@code min} to
     * {@code max} of (x, y, z) (distance=; NaN for no limit), and the body touching {@code box} {x0, y0, z0, x1, y1,
     * z1} (dx, dy, dz from (x, y, z); null for none).
     */
    public record Zone(double x, double y, double z, double min, double max, double[] box) {
        public boolean holds(double px, double py, double pz, Box body) {
            if (!Double.isNaN(max)) {
                double dx = px - x, dy = py - y, dz = pz - z, d = dx * dx + dy * dy + dz * dz;
                if (d > max * max || d < min * min) return false;
            }
            return box == null || body.x0() < box[3] && body.x1() > box[0] && body.y0() < box[4] && body.y1() > box[1]
                    && body.z0() < box[5] && body.z1() > box[2];
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Zone q && Double.compare(x, q.x) == 0 && Double.compare(y, q.y) == 0 && Double.compare(z, q.z) == 0
                    && Double.compare(min, q.min) == 0 && Double.compare(max, q.max) == 0 && java.util.Arrays.equals(box, q.box);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(x, y, z, min, max, java.util.Arrays.hashCode(box));
        }
    }

    /** Whether the commands pick a player with feet at (px, py, pz) and this body. */
    public boolean picks(double px, double py, double pz, Box body) {
        for (Zone z : where) if (!z.holds(px, py, pz, body)) return false;
        return true;
    }

    /**
     * An effect given or taken. The physics knows speed, slowness, jump boost, blindness (no sprinting), slow falling,
     * levitation, Dolphin's Grace and Fire Resistance; others are left out.
     *
     * @param name  as in /effect, without "minecraft:"; null for every effect (a plain "effect clear")
     * @param level amplifier + 1; 0 takes it away
     * @param ticks how long; -1 for good
     */
    public record Effect(String name, int level, int ticks) {}

    /** How far in front of a button (blocks) you can stand and still press it, and how far to either side. */
    static final int BUTTON_FRONT = 3, BUTTON_SIDE = 2;

    public boolean contains(int x, int y, int z) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
    }

    /** Whether a body touches this plate: BasePressurePlateBlock.TOUCH_AABB, 1/16 in from the sides and 1/4 high. */
    public boolean touches(Box b) {
        return b.x0() < x1 + 0.9375 && b.x1() > x1 + 0.0625 && b.y0() < y1 + 0.25 && b.y1() > y1
                && b.z0() < z1 + 0.9375 && b.z1() > z1 + 0.0625;
    }

    /** Gives you an effect beyond those you have: more speed, jump boost or levitation, or slow falling. */
    public boolean boosts(int speed, int jumpBoost, boolean slowFalling, int levitation) {
        for (Effect e : effects) {
            String n = e.name();
            if (n != null && (n.equals("speed") && e.level() > speed || n.equals("jump_boost") && e.level() > jumpBoost
                    || n.equals("slow_falling") && e.level() > 0 && !slowFalling
                    || n.equals("levitation") && e.level() > levitation)) return true;
        }
        return false;
    }

    // a selector (@p, @s, @a, @r), maybe under an execute that says who runs it or picks a player (if entity). A
    // filter is followed only for where it picks you (distance, x/y/z, dx/dy/dz; see Zone): a command with any other
    // filter, an "unless", or a filter after the place is moved (at, positioned) can't be judged here and is left out
    private static final String WHO = "^/?(?:execute (?<pre>.*?) run )?";
    private static final String SEL = "(?<who>@[aprs](?:\\[[^\\]]*\\])?)";
    private static final String NUM = "-?\\d+(?:\\.\\d+)?";
    private static final Pattern TP = Pattern.compile(WHO + "(?:tp|teleport) " + SEL + " (?<x>" + NUM + ") (?<y>" + NUM + ") (?<z>" + NUM + ")(?: .*)?$");
    private static final Pattern GIVE = Pattern.compile(WHO + "effect give " + SEL + " (?:minecraft:)?(?<name>\\w+)(?: (?<time>\\d+|infinite))?(?: (?<amp>\\d+))?(?: .*)?$");
    private static final Pattern CLEAR = Pattern.compile(WHO + "effect clear " + SEL + "(?: (?:minecraft:)?(?<name>\\w+))?$");
    // before 1.13 (maps made then and opened in 1.20 keep it): effect <who> <id or name> [seconds] [amplifier], 0 s takes it away
    private static final Pattern OLD = Pattern.compile(WHO + "effect " + SEL + " (?:minecraft:)?(?<name>\\w+)(?: (?<time>\\d+))?(?: (?<amp>\\d+))?(?: .*)?$");
    private static final Pattern FILTER = Pattern.compile("@[aprs](\\[[^\\]]*\\])");
    private static final String[] OLD_IDS = {null, "speed", "slowness", null, null, null, null, null, "jump_boost",
            null, null, null, "fire_resistance", null, null, "blindness", null, null, null, null, null, null, null, null, null, "levitation"};

    /**
     * Where a matched command picks you (empty: anywhere), the command block at {@code at}; null if it can't be told.
     * Every filtered selector in it counts: the execute's and the target's.
     */
    private static List<Zone> zones(Matcher m, int[] at) {
        String pre = m.group("pre");
        String text = (pre == null ? "" : pre + " ") + m.group("who");
        if (pre != null) {
            String p = " " + pre + " ";
            if (p.contains(" unless ")) return null;
            if (p.contains(" if ") && !p.matches(".* if entity @[aprs](\\[[^\\]]*\\])? .*")) return null; // if block, score...
            if (text.contains("[") && (p.contains(" at ") || p.contains(" positioned "))) return null;
        }
        List<Zone> out = new ArrayList<>();
        Matcher f = FILTER.matcher(text);
        while (f.find()) {
            Zone z = zone(f.group(1), at);
            if (z == null) return null;
            if (!Double.isNaN(z.max()) || z.box() != null) out.add(z);
        }
        return out;
    }

    /** A selector's filter "[k=v,...]" as a Zone from the command block at {@code at}, or null if it says more than where. */
    private static Zone zone(String filter, int[] at) {
        double x = at[0] + 0.5, y = at[1] + 0.5, z = at[2] + 0.5, min = 0, max = Double.NaN;
        Double dx = null, dy = null, dz = null;
        String body = filter.substring(1, filter.length() - 1).trim();
        if (body.isEmpty()) return new Zone(x, y, z, min, max, null);
        try {
            for (String kv : body.split(",")) {
                int eq = kv.indexOf('=');
                if (eq < 0) return null;
                String k = kv.substring(0, eq).trim(), v = kv.substring(eq + 1).trim();
                switch (k) {
                    case "x" -> x = Double.parseDouble(v);
                    case "y" -> y = Double.parseDouble(v);
                    case "z" -> z = Double.parseDouble(v);
                    case "dx" -> dx = Double.parseDouble(v);
                    case "dy" -> dy = Double.parseDouble(v);
                    case "dz" -> dz = Double.parseDouble(v);
                    case "distance" -> {
                        int r = v.indexOf("..");
                        if (r < 0) min = max = Double.parseDouble(v);
                        else {
                            min = r == 0 ? 0 : Double.parseDouble(v.substring(0, r));
                            max = r + 2 == v.length() ? Double.POSITIVE_INFINITY : Double.parseDouble(v.substring(r + 2));
                        }
                    }
                    case "limit", "sort" -> { } // one player: picked or not
                    case "type" -> {
                        if (!v.equals("player") && !v.equals("minecraft:player")) return null;
                    }
                    default -> {
                        return null; // a tag, score, name, game mode...: not known here
                    }
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
        double[] box = null;
        if (dx != null || dy != null || dz != null) {
            // EntitySelectorParser.createAabb: from the place to place + d, one block more on the far side
            double ax = dx == null ? 0 : dx, ay = dy == null ? 0 : dy, az = dz == null ? 0 : dz;
            box = new double[]{x + Math.min(0, ax), y + Math.min(0, ay), z + Math.min(0, az),
                    x + Math.max(0, ax) + 1, y + Math.max(0, ay) + 1, z + Math.max(0, az) + 1};
        }
        return new Zone(x, y, z, min, max, box);
    }

    /** A command we can follow: what it does, and where it picks you. */
    record Parsed(double[] to, Effect effect, List<Zone> where) {}

    /** What a command from the command block at {@code at} does, or null if it's nothing we can follow. */
    static Parsed parse(String command, int[] at) {
        try {
            String c = command.trim();
            Matcher m = TP.matcher(c);
            if (m.matches()) {
                List<Zone> z = zones(m, at);
                // like /tp, a whole number for x or z means the middle of that block
                return z == null ? null : new Parsed(new double[]{centre(m.group("x")), Double.parseDouble(m.group("y")), centre(m.group("z"))}, null, z);
            }
            for (Pattern p : new Pattern[]{GIVE, CLEAR, OLD}) {
                m = p.matcher(c);
                if (!m.matches()) continue;
                Effect e = effect(p, m);
                if (e == null) return null;
                List<Zone> z = zones(m, at);
                return z == null ? null : new Parsed(null, e, z);
            }
        } catch (NumberFormatException e) {
            return null; // a number too big for an int: the game refuses the command
        }
        return null;
    }

    /** Where a command teleports you {x, y, z}, or null if it isn't a teleport we can follow (anywhere you are). */
    static double[] destination(String command) {
        Parsed p = parse(command, new int[3]);
        return p == null || !p.where().isEmpty() ? null : p.to();
    }

    /** What a command does to your effects, or null if it doesn't (or we can't tell; or only in some places). */
    static Effect effect(String command) {
        Parsed p = parse(command, new int[3]);
        return p == null || !p.where().isEmpty() ? null : p.effect();
    }

    private static Effect effect(Pattern p, Matcher m) {
        String name = m.group("name");
        if (p == GIVE) {
            String t = m.group("time");
            int ticks = t == null ? 600 : t.equals("infinite") ? -1 : Integer.parseInt(t) * 20;
            return new Effect(name, level(name, m.group("amp")), ticks);
        }
        if (p == CLEAR) return new Effect(name, 0, 0);
        if (name.equals("clear")) return m.group("time") == null ? new Effect(null, 0, 0) : null;
        if (name.equals("give")) return null;
        if (name.matches("\\d+")) {
            int id = Integer.parseInt(name);
            name = id < OLD_IDS.length ? OLD_IDS[id] : null;
            if (name == null) return null;
        }
        int seconds = m.group("time") == null ? 30 : Integer.parseInt(m.group("time"));
        if (seconds == 0) return new Effect(name, 0, 0);
        return new Effect(name, level(name, m.group("amp")), seconds >= 1_000_000 ? -1 : seconds * 20);
    }

    /**
     * An amplifier's level. The client gets amplifiers as a byte, so jump boost and levitation (worked out by the
     * client) wrap round to a negative level over 127; speed and slowness act through the speed attribute the server
     * works out from the whole amplifier.
     */
    private static int level(String name, String amp) {
        if (amp == null) return 1;
        int a = Integer.parseInt(amp);
        if (a > 255) throw new NumberFormatException("amplifier " + a); // the game takes 0 to 255
        return (name.equals("jump_boost") || name.equals("levitation") ? (byte) a : a) + 1;
    }

    private static double centre(String v) {
        return v.contains(".") ? Double.parseDouble(v) : Integer.parseInt(v) + 0.5;
    }

    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /**
     * The triggers buttons and pressure plates make. A command block (with the chain it faces) that teleports or
     * changes effects is set off by a button or plate next to it, or by one fixed to a block next to it.
     *
     * @param commands command text by {@link World#key} of its command block
     */
    public static List<Trigger> find(World w, Map<Long, String> commands, Iterable<int[]> commandBlocks) {
        return find(w, commands, commandBlocks, java.util.Set.of());
    }

    /**
     * As above; {@code running} (by {@link World#key}) are the command blocks that run by themselves (always active,
     * or powered): a repeating one there whose commands pick players by where they are makes an {@link #area}.
     */
    public static List<Trigger> find(World w, Map<Long, String> commands, Iterable<int[]> commandBlocks, java.util.Set<Long> running) {
        List<Trigger> out = new ArrayList<>();
        for (int[] c : commandBlocks) {
            BlockState st = w.get(c[0], c[1], c[2]);
            boolean repeating = st != null && st.name.equals("repeating_command_block") && running.contains(World.key(c[0], c[1], c[2]));
            if (st == null || !st.name.equals("command_block") && !repeating) continue;
            double[] to = null;
            List<Effect> effects = new ArrayList<>();
            List<Zone> where = null;
            int[] at = c;
            for (int k = 0; k < 64; k++) { // the block, then the chain it faces
                String cmd = commands.get(World.key(at[0], at[1], at[2]));
                Parsed p = cmd == null ? null : parse(cmd, at);
                // the commands that pick you in one place: those picking you elsewhere are left out
                if (p != null && (where == null || where.equals(p.where())) && (p.to() == null || to == null)) {
                    where = p.where();
                    if (p.to() != null) to = p.to();
                    if (p.effect() != null) effects.add(p.effect());
                }
                int[] f = facing(w.get(at[0], at[1], at[2]));
                if (f == null) break;
                int[] nx = {at[0] + f[0], at[1] + f[1], at[2] + f[2]};
                BlockState ns = w.get(nx[0], nx[1], nx[2]);
                if (ns == null || !ns.name.equals("chain_command_block")) break;
                at = nx;
            }
            if (to == null && effects.isEmpty()) continue;
            List<Effect> fx = List.copyOf(effects);
            if (repeating) {
                Trigger a = area(to, fx, where);
                if (a != null) out.add(a);
                continue;
            }
            for (int[] s : SIDES) {
                int[] n = {c[0] + s[0], c[1] + s[1], c[2] + s[2]};
                Trigger t = trigger(w, n, to, fx, where);
                if (t != null) out.add(t);
                // a button or plate fixed to this neighbour powers it, and through it the command block
                for (int[] s2 : SIDES) {
                    int[] m = {n[0] + s2[0], n[1] + s2[1], n[2] + s2[2]};
                    if (m[0] == c[0] && m[1] == c[1] && m[2] == c[2]) continue;
                    int[] on = attachedTo(w.get(m[0], m[1], m[2]), m);
                    if (on != null && on[0] == n[0] && on[1] == n[1] && on[2] == n[2]) {
                        Trigger t2 = trigger(w, m, to, fx, where);
                        if (t2 != null) out.add(t2);
                    }
                }
            }
        }
        return out;
    }

    /** Biggest area (blocks along a side) followed: a selector over the whole map is no place to plan for. */
    static final int MAX_AREA = 64;

    /** A repeating command block's area: the feet blocks where its zones may pick you; null if anywhere or too big. */
    private static Trigger area(double[] to, List<Effect> fx, List<Zone> where) {
        if (where.isEmpty()) return null; // picks you anywhere, all the time: part of the map, not a trigger
        double[] b = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
        for (Zone z : where) {
            if (!Double.isNaN(z.max()) && z.max() < 1e6) {
                double[] r = {z.x() - z.max(), z.y() - z.max(), z.z() - z.max(), z.x() + z.max(), z.y() + z.max(), z.z() + z.max()};
                clip(b, r);
            }
            // feet under the box by up to the body's height, and the body's half width either side
            if (z.box() != null) {
                double[] x = z.box();
                clip(b, new double[]{x[0] - 0.3, x[1] - 1.8, x[2] - 0.3, x[3] + 0.3, x[4], x[5] + 0.3});
            }
        }
        int x1 = (int) Math.floor(b[0]), y1 = (int) Math.floor(b[1]), z1 = (int) Math.floor(b[2]);
        int x2 = (int) Math.floor(b[3]), y2 = (int) Math.floor(b[4]), z2 = (int) Math.floor(b[5]);
        if (Double.isInfinite(b[0]) || Double.isInfinite(b[1]) || Double.isInfinite(b[2]) || Double.isInfinite(b[3])
                || Double.isInfinite(b[4]) || Double.isInfinite(b[5]) || x2 < x1 || y2 < y1 || z2 < z1
                || x2 - x1 > MAX_AREA || y2 - y1 > MAX_AREA || z2 - z1 > MAX_AREA) return null;
        return new Trigger(x1, y1, z1, x2, y2, z2, null, to, fx, where, true);
    }

    private static void clip(double[] b, double[] r) {
        for (int k = 0; k < 3; k++) b[k] = Math.max(b[k], r[k]);
        for (int k = 3; k < 6; k++) b[k] = Math.min(b[k], r[k]);
    }

    private static Trigger trigger(World w, int[] b, double[] to, List<Effect> fx, List<Zone> where) {
        BlockState st = w.get(b[0], b[1], b[2]);
        if (st == null) return null;
        if (st.name.endsWith("_pressure_plate"))
            return new Trigger(b[0], b[1], b[2], b[0], b[1], b[2], null, to, fx, where, false);
        if (!st.name.endsWith("_button")) return null;
        String face = st.prop("face", "wall");
        int f = BUTTON_FRONT, s = BUTTON_SIDE;
        if (face.equals("floor"))
            return new Trigger(b[0] - s, b[1] - 1, b[2] - s, b[0] + s, b[1] + 1, b[2] + s, b, to, fx, where, false);
        if (face.equals("ceiling"))
            return new Trigger(b[0] - s, b[1] - 3, b[2] - s, b[0] + s, b[1] - 1, b[2] + s, b, to, fx, where, false);
        int[] d = facing(st);
        if (d == null) return null;
        // in front of the button: from its own block out to BUTTON_FRONT, BUTTON_SIDE to either side
        int ax = b[0] + d[0] * f + (d[0] == 0 ? s : 0), az = b[2] + d[2] * f + (d[2] == 0 ? s : 0);
        int bx = b[0] - (d[0] == 0 ? s : 0), bz = b[2] - (d[2] == 0 ? s : 0);
        return new Trigger(Math.min(ax, bx), b[1] - 2, Math.min(az, bz), Math.max(ax, bx), b[1], Math.max(az, bz), b, to, fx, where, false);
    }

    /** The block a button or pressure plate at {@code p} is fixed to, or null. */
    private static int[] attachedTo(BlockState st, int[] p) {
        if (st == null) return null;
        if (st.name.endsWith("_pressure_plate")) return new int[]{p[0], p[1] - 1, p[2]};
        if (!st.name.endsWith("_button")) return null;
        String face = st.prop("face", "wall");
        if (face.equals("floor")) return new int[]{p[0], p[1] - 1, p[2]};
        if (face.equals("ceiling")) return new int[]{p[0], p[1] + 1, p[2]};
        int[] d = facing(st);
        return d == null ? null : new int[]{p[0] - d[0], p[1], p[2] - d[2]};
    }

    private static int[] facing(BlockState st) {
        if (st == null) return null;
        return switch (st.prop("facing", "")) {
            case "north" -> new int[]{0, 0, -1};
            case "south" -> new int[]{0, 0, 1};
            case "east" -> new int[]{1, 0, 0};
            case "west" -> new int[]{-1, 0, 0};
            case "up" -> new int[]{0, 1, 0};
            case "down" -> new int[]{0, -1, 0};
            default -> null;
        };
    }
}
