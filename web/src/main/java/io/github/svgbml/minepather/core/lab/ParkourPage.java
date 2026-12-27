package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.JumpTable;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSExport;

import java.util.List;
import java.util.Map;

/** What the parkour page's JavaScript calls: every answer is JSON text, {@code {"error": "..."}} when it failed. */
public final class ParkourPage {
    private ParkourPage() {
    }

    public static void main(String[] args) {
    }

    @JSExport
    public static String jump(int gap, int side, int level, String from, String to, int run, int ceiling, boolean wall,
                              int speed, int jumpBoost, boolean slowFalling, boolean sprint, String mc, int budgetMs) {
        try {
            JumpCalc.Answer a = JumpCalc.answer(new JumpCalc.Spec(gap, side, level, from, to, run, ceiling, wall, speed,
                    jumpBoost, slowFalling, sprint, mc), budgetMs);
            StringBuilder b = new StringBuilder("{");
            way(b, a.result());
            b.append(",\"straight\":").append(a.straight())
                    .append(",\"rise\":").append(Double.isNaN(a.rise()) ? "null" : num(a.rise())).append(',');
            blocks(b, a.setup().world());
            int[] g = {a.setup().goal().x(), a.setup().goal().y(), a.setup().goal().z()};
            return b.append(",\"goals\":[").append(ints(g)).append("]}").toString();
        } catch (RuntimeException e) {
            return error(e);
        }
    }

    /** The longest straight sprint jumps (#jumptable), as {@code {"rows": [["flat", 4], ...]}}. */
    @JSExport
    public static String table(String from, int speed, int jumpBoost, boolean slowFalling, boolean sprint, String mc) {
        try {
            PlayerSim like = new PlayerSim(new World(), 0, 0, 0, 0f);
            like.rules = MoveRules.of(mc);
            like.speedEffect = speed;
            like.jumpBoost = jumpBoost;
            like.slowFalling = slowFalling;
            if (!sprint) like.food = 6;
            StringBuilder b = new StringBuilder("{\"rows\":[");
            for (JumpTable.Row r : JumpTable.table(like, from))
                b.append(b.charAt(b.length() - 1) == '[' ? "" : ",").append('[').append(text(r.name())).append(',').append(r.longest()).append(']');
            return b.append("]}").toString();
        } catch (RuntimeException e) {
            return error(e);
        }
    }

    @JSExport
    public static String course(int seed, int jumps, int difficulty, String mc) {
        try {
            PracticeCourse.Made m = PracticeCourse.make(seed, jumps, difficulty, mc, ParkourPage::placed);
            Generator.Course c = m.course();
            StringBuilder b = new StringBuilder("{\"jumps\":[");
            for (int k = 0; k < c.jumps().size(); k++) {
                JumpCourse.Station s = JumpCourse.info(c.jumps().get(k));
                b.append(k > 0 ? "," : "").append("{\"id\":").append(text(c.jumps().get(k))).append(",\"name\":").append(text(s.name))
                        .append(",\"expected\":").append(text(s.expected)).append(',');
                way(b, m.ways().get(k));
                b.append('}');
            }
            b.append("],\"goals\":[");
            for (int k = 0; k < c.goals().size(); k++) b.append(k > 0 ? "," : "").append(ints(c.goals().get(k)));
            b.append("],\"box\":").append(ints(c.build().box())).append(',');
            blocks(b, c.build().world());
            b.append(",\"cleared\":").append(text(String.join("\n", PracticeCourse.function(c, true))))
                    .append(",\"function\":").append(text(String.join("\n", PracticeCourse.function(c, false))));
            return b.append('}').toString();
        } catch (RuntimeException e) {
            return error(e);
        }
    }

    @JSBody(params = "n", script = "if (self.placed) self.placed(n);")
    private static native void placed(int n);

    private static void way(StringBuilder b, JumpCheck.Result r) {
        b.append("\"made\":").append(r.made()).append(",\"hardness\":").append(num(r.hardness())).append(",\"kind\":").append(text(r.kind()))
                .append(",\"keys\":").append(text(r.keys())).append(",\"ticks\":").append(r.ticks()).append(",\"path\":[");
        for (int i = 0; i < r.path().size(); i++) {
            double[] p = r.path().get(i);
            b.append(i > 0 ? "," : "").append('[').append(num(p[0])).append(',').append(num(p[1])).append(',').append(num(p[2])).append(']');
        }
        b.append(']');
    }

    /** {@code "blocks": [["stone", x, y, z, [x0, y0, z0, x1, y1, z1, ...]], ...]}: the boxes a player collides with. */
    private static void blocks(StringBuilder b, World w) {
        b.append("\"blocks\":[");
        boolean first = true;
        for (Map.Entry<Long, BlockState> e : w.blocks().entrySet()) {
            int x = World.keyX(e.getKey()), y = World.keyY(e.getKey()), z = World.keyZ(e.getKey());
            b.append(first ? "" : ",").append('[').append(text(e.getValue().name)).append(',').append(x).append(',').append(y)
                    .append(',').append(z).append(",[");
            first = false;
            List<Box> shape = w.shape(x, y, z, e.getValue(), null);
            for (int i = 0; i < shape.size(); i++) {
                Box k = shape.get(i);
                b.append(i > 0 ? "," : "").append(num(k.x0())).append(',').append(num(k.y0())).append(',').append(num(k.z0())).append(',')
                        .append(num(k.x1())).append(',').append(num(k.y1())).append(',').append(num(k.z1()));
            }
            b.append("]]");
        }
        b.append(']');
    }

    private static String error(RuntimeException e) {
        return "{\"error\":" + text(e.getMessage() == null ? e.toString() : e.getMessage()) + "}";
    }

    private static String ints(int[] a) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) b.append(i > 0 ? "," : "").append(a[i]);
        return b.append(']').toString();
    }

    /** To 1/100,000 of a block. */
    private static String num(double v) {
        double r = Math.round(v * 1e5) / 1e5;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
    }

    private static String text(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n");
            else if (c < 0x20) b.append(' ');
            else b.append(c);
        }
        return b.append('"').toString();
    }
}
