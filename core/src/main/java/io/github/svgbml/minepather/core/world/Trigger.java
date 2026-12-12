package io.github.svgbml.minepather.core.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A button or pressure plate wired to command blocks that teleport you or change your effects. For a button
 * ({@link #button} says where), the trigger box (inclusive feet-block coordinates) is where you can press it from:
 * on the ground in there, the use key sets it off. For a plate, the box is the plate, and stepping on it is enough.
 *
 * @param to      where it teleports you {x, y, z}, or null
 * @param effects what it does to your effects, in order
 */
public record Trigger(int x1, int y1, int z1, int x2, int y2, int z2, int[] button, double[] to, List<Effect> effects) {
    /**
     * An effect given or taken. The physics knows speed, slowness, jump boost and blindness (no sprinting); others
     * are left out.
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

    /** Gives you at least this much speed or jump boost, beyond the levels you have. */
    public boolean boosts(int speed, int jumpBoost) {
        for (Effect e : effects)
            if (e.name() != null && (e.name().equals("speed") && e.level() > speed
                    || e.name().equals("jump_boost") && e.level() > jumpBoost)) return true;
        return false;
    }

    // a plain selector (@p, @s, @a, @r without a filter), maybe under an execute that only says who runs it; a
    // condition (if/unless) or a filter can't be judged here, so those commands are left out
    private static final String WHO = "^/?(?:execute (?<pre>.*?) run )?";
    private static final String NUM = "(-?\\d+(?:\\.\\d+)?)";
    private static final Pattern TP = Pattern.compile(WHO + "(?:tp|teleport) @[aprs] " + NUM + " " + NUM + " " + NUM + "(?: .*)?$");
    private static final Pattern GIVE = Pattern.compile(WHO + "effect give @[aprs] (?:minecraft:)?(\\w+)(?: (\\d+|infinite))?(?: (\\d+))?(?: .*)?$");
    private static final Pattern CLEAR = Pattern.compile(WHO + "effect clear @[aprs](?: (?:minecraft:)?(\\w+))?$");
    // before 1.13 (maps made then and opened in 1.20 keep it): effect <who> <id or name> [seconds] [amplifier], 0 s takes it away
    private static final Pattern OLD = Pattern.compile(WHO + "effect @[aprs] (?:minecraft:)?(\\w+)(?: (\\d+))?(?: (\\d+))?(?: .*)?$");
    private static final String[] OLD_IDS = {null, "speed", "slowness", null, null, null, null, null, "jump_boost",
            null, null, null, null, null, null, "blindness"};

    private static boolean plain(Matcher m) {
        String pre = m.group("pre");
        return pre == null || !(" " + pre + " ").matches(".* (if|unless) .*");
    }

    /** Where a command teleports you {x, y, z}, or null if it isn't a teleport we can follow. */
    static double[] destination(String command) {
        Matcher m = TP.matcher(command.trim());
        if (!m.matches() || !plain(m)) return null;
        // like /tp, a whole number for x or z means the middle of that block
        return new double[]{centre(m.group(2)), Double.parseDouble(m.group(3)), centre(m.group(4))};
    }

    /** What a command does to your effects, or null if it doesn't (or we can't tell). */
    static Effect effect(String command) {
        String c = command.trim();
        Matcher m = GIVE.matcher(c);
        if (m.matches() && plain(m)) {
            int ticks = m.group(3) == null ? 600 : m.group(3).equals("infinite") ? -1 : Integer.parseInt(m.group(3)) * 20;
            return new Effect(m.group(2), level(m.group(4)), ticks);
        }
        m = CLEAR.matcher(c);
        if (m.matches() && plain(m)) return new Effect(m.group(2), 0, 0);
        m = OLD.matcher(c);
        if (m.matches() && plain(m) && !m.group(2).equals("give") && !m.group(2).equals("clear")) {
            String name = m.group(2);
            if (name.matches("\\d+")) {
                int id = Integer.parseInt(name);
                name = id < OLD_IDS.length ? OLD_IDS[id] : null;
                if (name == null) return null;
            }
            int seconds = m.group(3) == null ? 30 : Integer.parseInt(m.group(3));
            if (seconds == 0) return new Effect(name, 0, 0);
            return new Effect(name, level(m.group(4)), seconds >= 1_000_000 ? -1 : seconds * 20);
        }
        return null;
    }

    /** An amplifier's level: like the game, an amplifier over 127 wraps round to a negative one. */
    private static int level(String amp) {
        return amp == null ? 1 : (byte) Integer.parseInt(amp) + 1;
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
        List<Trigger> out = new ArrayList<>();
        for (int[] c : commandBlocks) {
            BlockState st = w.get(c[0], c[1], c[2]);
            if (st == null || !st.name.equals("command_block")) continue;
            double[] to = null;
            List<Effect> effects = new ArrayList<>();
            int[] at = c;
            for (int k = 0; k < 64; k++) { // the block, then the chain it faces
                String cmd = commands.get(World.key(at[0], at[1], at[2]));
                if (cmd != null) {
                    if (to == null) to = destination(cmd);
                    Effect e = effect(cmd);
                    if (e != null) effects.add(e);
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
            for (int[] s : SIDES) {
                int[] n = {c[0] + s[0], c[1] + s[1], c[2] + s[2]};
                Trigger t = trigger(w, n, to, fx);
                if (t != null) out.add(t);
                // a button or plate fixed to this neighbour powers it, and through it the command block
                for (int[] s2 : SIDES) {
                    int[] m = {n[0] + s2[0], n[1] + s2[1], n[2] + s2[2]};
                    if (m[0] == c[0] && m[1] == c[1] && m[2] == c[2]) continue;
                    int[] on = attachedTo(w.get(m[0], m[1], m[2]), m);
                    if (on != null && on[0] == n[0] && on[1] == n[1] && on[2] == n[2]) {
                        Trigger t2 = trigger(w, m, to, fx);
                        if (t2 != null) out.add(t2);
                    }
                }
            }
        }
        return out;
    }

    private static Trigger trigger(World w, int[] b, double[] to, List<Effect> fx) {
        BlockState st = w.get(b[0], b[1], b[2]);
        if (st == null) return null;
        if (st.name.endsWith("_pressure_plate"))
            return new Trigger(b[0], b[1], b[2], b[0], b[1], b[2], null, to, fx);
        if (!st.name.endsWith("_button")) return null;
        String face = st.prop("face", "wall");
        int f = BUTTON_FRONT, s = BUTTON_SIDE;
        if (face.equals("floor"))
            return new Trigger(b[0] - s, b[1] - 1, b[2] - s, b[0] + s, b[1] + 1, b[2] + s, b, to, fx);
        if (face.equals("ceiling"))
            return new Trigger(b[0] - s, b[1] - 3, b[2] - s, b[0] + s, b[1] - 1, b[2] + s, b, to, fx);
        int[] d = facing(st);
        if (d == null) return null;
        // in front of the button: from its own block out to BUTTON_FRONT, BUTTON_SIDE to either side
        int ax = b[0] + d[0] * f + (d[0] == 0 ? s : 0), az = b[2] + d[2] * f + (d[2] == 0 ? s : 0);
        int bx = b[0] - (d[0] == 0 ? s : 0), bz = b[2] - (d[2] == 0 ? s : 0);
        return new Trigger(Math.min(ax, bx), b[1] - 2, Math.min(az, bz), Math.max(ax, bx), b[1], Math.max(az, bz), b, to, fx);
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
