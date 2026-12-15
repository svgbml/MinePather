package io.github.svgbml.minepather.core.io;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A glide recorded in game ({@code #glide record}), so the physics can be checked against it ({@link #replay}).
 * <p>
 * The file: {@code {"version": 1, "mc": "1.20.1", "columns": [...], "ticks": [[x, y, z, vx, vy, vz, yaw, pitch,
 * flags], ...]}}, one row per client tick, read at the end of the tick: the position, the motion (getDeltaMovement),
 * the look, and flags 1 gliding, 2 on the ground, 4 a firework rocket beside you. {@code columns} only names the
 * columns for people; it isn't read. A newer version is refused, not misread. Only Gson 2.8.0 calls.
 */
public final class GlideTrace {
    public static final int VERSION = 1;
    private static final Gson GSON = new Gson();
    /** How far a replayed position may be from the recorded one. */
    public static final double TOLERANCE = 1e-4;

    /** One client tick, as read at its end. */
    public record Tick(double x, double y, double z, double vx, double vy, double vz, float yaw, float pitch,
                       boolean fallFlying, boolean onGround, boolean rocket) {
    }

    /** The Minecraft version it was recorded in. */
    public final String mc;
    public final List<Tick> ticks;

    public GlideTrace(String mc, List<Tick> ticks) {
        this.mc = mc;
        this.ticks = Collections.unmodifiableList(new ArrayList<>(ticks));
    }

    /** @throws IOException for text that isn't a glide file, or one from a newer version (named in the message) */
    public static GlideTrace read(String json) throws IOException {
        try {
            JsonElement e = GSON.fromJson(json, JsonElement.class);
            if (e == null || !e.isJsonObject()) throw new IOException("not a glide file (not a JSON object)");
            JsonObject o = e.getAsJsonObject();
            int version = o.has("version") ? o.get("version").getAsInt() : 0;
            if (version > VERSION)
                throw new IOException("a glide file of version " + version + ", from a newer MinePather: this one reads version " + VERSION);
            if (version < 1) throw new IOException("not a glide file (no version)");
            if (!o.has("ticks") || !o.get("ticks").isJsonArray()) throw new IOException("not a glide file (no ticks)");
            String mc = o.has("mc") ? o.get("mc").getAsString() : "1.20.1";
            List<Tick> ticks = new ArrayList<>();
            for (JsonElement r : o.getAsJsonArray("ticks")) {
                JsonArray a = r.getAsJsonArray();
                if (a.size() < 9) throw new IOException("broken glide file: a tick needs 9 numbers");
                int flags = a.get(8).getAsInt();
                ticks.add(new Tick(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(),
                        a.get(3).getAsDouble(), a.get(4).getAsDouble(), a.get(5).getAsDouble(),
                        a.get(6).getAsFloat(), a.get(7).getAsFloat(), (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0));
            }
            return new GlideTrace(mc, ticks);
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException | ClassCastException
                 | NumberFormatException | IndexOutOfBoundsException x) {
            throw new IOException("broken glide file: " + x.getMessage(), x);
        }
    }

    /** The file's text: one row per tick. */
    public String write() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"version\": ").append(VERSION).append(", \"mc\": ").append(GSON.toJson(mc))
                .append(",\n \"columns\": [\"x\", \"y\", \"z\", \"vx\", \"vy\", \"vz\", \"yaw\", \"pitch\", \"flags: 1 gliding, 2 on the ground, 4 rocket\"],\n \"ticks\": [");
        for (int i = 0; i < ticks.size(); i++) {
            Tick t = ticks.get(i);
            JsonArray a = new JsonArray();
            a.add(new JsonPrimitive(t.x));
            a.add(new JsonPrimitive(t.y));
            a.add(new JsonPrimitive(t.z));
            a.add(new JsonPrimitive(t.vx));
            a.add(new JsonPrimitive(t.vy));
            a.add(new JsonPrimitive(t.vz));
            a.add(new JsonPrimitive(t.yaw));
            a.add(new JsonPrimitive(t.pitch));
            a.add(new JsonPrimitive((t.fallFlying ? 1 : 0) | (t.onGround ? 2 : 0) | (t.rocket ? 4 : 0)));
            sb.append(i == 0 ? "\n  " : ",\n  ").append(GSON.toJson(a));
        }
        return sb.append("\n ]}\n").toString();
    }

    /**
     * How a replay went: ticks compared (counted from the first gliding tick, which is tick 0), the tick of a server
     * correction that ended it ({@code -1}: none), and the first tick whose position was off by more than
     * {@link #TOLERANCE} ({@code -1}: none), with that error.
     */
    public record Replay(int compared, int setbackAt, int mismatchAt, double error) {
        public String message() {
            if (mismatchAt >= 0) return "differs at tick " + mismatchAt + " by " + error + " (" + (mismatchAt - 1) + " ticks matched)";
            if (setbackAt >= 0) return compared + " ticks match; server correction at tick " + setbackAt;
            return compared == 0 ? "no glide in it" : compared + " ticks match, to the landing";
        }
    }

    /**
     * Replays the glide through {@link PlayerSim} under its version's {@link MoveRules}, in an empty world: from the
     * first gliding tick's position and motion, each tick with its recorded look; a run of rocket ticks starts a boost
     * on its first tick, its length the lifetime. Positions are compared until the landing; a step the recorded motion
     * can't explain (a server correction: {@link #correction}) ends the comparison there.
     */
    public Replay replay() {
        int k = 0;
        while (k < ticks.size() && !ticks.get(k).fallFlying) k++;
        if (k >= ticks.size()) return new Replay(0, -1, -1, 0);
        Tick s = ticks.get(k);
        MoveRules was = MoveRules.current;
        PlayerSim p;
        MoveRules.current = MoveRules.of(mc);
        try {
            p = new PlayerSim(new World(), s.x, s.y, s.z, s.yaw);
        } finally {
            MoveRules.current = was;
        }
        p.elytra = true;
        p.fallFlying = true;
        p.pose = PlayerSim.Pose.FALL_FLYING;
        p.pitch = s.pitch;
        p.vx = s.vx;
        p.vy = s.vy;
        p.vz = s.vz;
        int compared = 0;
        for (int i = k + 1; i < ticks.size(); i++) {
            Tick prev = ticks.get(i - 1), cur = ticks.get(i);
            int n = i - k;
            if (correction(prev, cur)) return new Replay(compared, n, -1, 0);
            if (cur.rocket && !prev.rocket) {
                int len = 0;
                while (i + len < ticks.size() && ticks.get(i + len).rocket) len++;
                p.rocket(len);
            }
            p.tick(Inputs.none(cur.yaw).withPitch(cur.pitch));
            double err = Math.max(Math.abs(p.x - cur.x), Math.max(Math.abs(p.y - cur.y), Math.abs(p.z - cur.z)));
            if (err > TOLERANCE) return new Replay(compared, -1, n, err);
            compared++;
            if (cur.onGround || !cur.fallFlying) break;
        }
        return new Replay(compared, -1, -1, 0);
    }

    /**
     * Whether the step from {@code prev} to {@code cur} can't come from the motion: on some axis it lies more than half a
     * block outside the span of 0 (a wall or the ground stops it short), the motion before and the motion after (undone
     * of the drag). Rockets and the glide's own turn stay well inside that; a server correction doesn't.
     */
    static boolean correction(Tick prev, Tick cur) {
        return outside(cur.x - prev.x, prev.vx, cur.vx / 0.99F) || outside(cur.y - prev.y, prev.vy, cur.vy / 0.98F)
                || outside(cur.z - prev.z, prev.vz, cur.vz / 0.99F);
    }

    private static boolean outside(double step, double a, double b) {
        double lo = Math.min(0, Math.min(a, b)), hi = Math.max(0, Math.max(a, b));
        return step < lo - 0.5 || step > hi + 0.5;
    }
}
