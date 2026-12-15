package io.github.svgbml.minepather.core.view;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How the route and the things around it are drawn: every {@code #looks} setting, read and written by name as the
 * command and the config file both do. {@code width} is the band's width in blocks; {@code length} how far ahead the
 * route is drawn (0 for all); {@code ghostSkin} draws the coach's ghost in the player's skin (else a box); {@code tint}
 * is a key of {@link #TINTS}; {@code walls} draws the walls #alternative put up; {@code trail} the breadcrumbs, a faint
 * line where you walked (they are recorded either way, for #back); {@code beam} the beams over the goal and over finds;
 * {@code lights} the boxes Show barriers puts round light blocks; {@code glow} the outline and beam
 * Show players gives other players; {@code labels} the text over the goal and the checkpoints; {@code trajectory} the
 * flight of what you hold to throw or shoot, and where it lands; {@code voids} the boxes Show barriers puts round
 * structure voids.
 */
public record Looks(double width, boolean dashed, boolean arrows, boolean flow, Palette.Scheme scheme, int length,
                    boolean throughWalls, boolean ghostSkin, String tint, boolean walls, boolean trail,
                    boolean beam, boolean lights, boolean glow, boolean labels, boolean trajectory, boolean voids) {
    public static final Looks DEFAULT = new Looks(0.16, false, false, false, Palette.Scheme.DEFAULT, 0, false, true, "white",
            false, false, true, true, true, true, true, true);

    public static final List<String> NAMES = List.of("width", "dashed", "arrows", "flow", "scheme", "length",
            "throughwalls", "ghost", "tint", "walls", "trail", "beam", "lights", "glow", "labels", "trajectory", "voids");

    /** The ghost's tints, in the order a button steps through them. */
    public static final Map<String, Integer> TINTS;

    static {
        Map<String, Integer> t = new LinkedHashMap<>();
        t.put("white", 0xFFFFFFFF);
        t.put("aqua", 0xFF55FFFF);
        t.put("green", 0xFF55FF55);
        t.put("gold", 0xFFFFAA00);
        t.put("pink", 0xFFFF77FF);
        TINTS = java.util.Collections.unmodifiableMap(t);
    }

    public static final double MIN_WIDTH = 0.08, MAX_WIDTH = 0.32;
    public static final int MIN_LENGTH = 8, MAX_LENGTH = 256;

    /** What {@code name} takes, as {@code name: values}: the message a bad value fails with. */
    public static String help(String name) {
        switch (name) {
            case "width": return "width: 0.08 to 0.32";
            case "scheme": return "scheme: default or colour-blind";
            case "length": return "length: 8 to 256, or all";
            case "ghost": return "ghost: skin or box";
            case "tint": return "tint: " + String.join(", ", TINTS.keySet());
            default:
                if (NAMES.contains(name)) return name + ": true or false";
                throw new IllegalArgumentException("no look called " + name + "; one of " + String.join(", ", NAMES));
        }
    }

    public int tintArgb() {
        return TINTS.getOrDefault(tint, 0xFFFFFFFF);
    }

    private static boolean bool(String name, String v) {
        if (v.equalsIgnoreCase("true")) return true;
        if (v.equalsIgnoreCase("false")) return false;
        throw new IllegalArgumentException(help(name));
    }

    /** The fields in NAMES order, as {@link #make} takes them. */
    private Object[] fields() {
        return new Object[]{width, dashed, arrows, flow, scheme, length, throughWalls, ghostSkin, tint, walls, trail,
                beam, lights, glow, labels, trajectory, voids};
    }

    private static Looks make(Object[] f) {
        return new Looks((double) f[0], (boolean) f[1], (boolean) f[2], (boolean) f[3], (Palette.Scheme) f[4], (int) f[5],
                (boolean) f[6], (boolean) f[7], (String) f[8], (boolean) f[9], (boolean) f[10], (boolean) f[11],
                (boolean) f[12], (boolean) f[13], (boolean) f[14], (boolean) f[15], (boolean) f[16]);
    }

    /** These looks with {@code name} set to {@code value}; an unknown name or a bad value throws, with the help. */
    public Looks with(String name, String value) {
        String h = help(name); // throws for an unknown name
        String v = value.trim();
        Object[] f = fields();
        int i = NAMES.indexOf(name);
        try {
            switch (name) {
                case "width": {
                    double w = Double.parseDouble(v);
                    if (!(w >= MIN_WIDTH - 1e-9 && w <= MAX_WIDTH + 1e-9)) throw new IllegalArgumentException(h);
                    f[i] = Math.round(w * 100) / 100.0;
                    break;
                }
                case "scheme": {
                    Palette.Scheme s = Palette.scheme(v);
                    if (s == null) throw new IllegalArgumentException(h);
                    f[i] = s;
                    break;
                }
                case "length": {
                    int n = v.equalsIgnoreCase("all") ? 0 : Integer.parseInt(v);
                    if (n != 0 && (n < MIN_LENGTH || n > MAX_LENGTH)) throw new IllegalArgumentException(h);
                    f[i] = n;
                    break;
                }
                case "ghost": {
                    String g = v.toLowerCase(Locale.ROOT);
                    if (!g.equals("skin") && !g.equals("box")) throw new IllegalArgumentException(h);
                    f[i] = g.equals("skin");
                    break;
                }
                case "tint": {
                    String t = v.toLowerCase(Locale.ROOT);
                    if (!TINTS.containsKey(t)) throw new IllegalArgumentException(h);
                    f[i] = t;
                    break;
                }
                default:
                    f[i] = bool(name, v);
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(h);
        }
        return make(f);
    }

    /** The value of {@code name} as {@link #with} reads it. */
    public String get(String name) {
        help(name); // throws for an unknown name
        switch (name) {
            case "width": return String.format(Locale.ROOT, "%.2f", width);
            case "scheme": return Palette.name(scheme);
            case "length": return length == 0 ? "all" : Integer.toString(length);
            case "ghost": return ghostSkin ? "skin" : "box";
            case "tint": return tint;
            default: return String.valueOf(fields()[NAMES.indexOf(name)]);
        }
    }
}
