package io.github.svgbml.minepather.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Replays the Python reference sim's traces (python-sim/make_parity.py) and demands the same numbers. A mismatch is a
 * bug in whichever of the two disagrees with the game's source.
 * <p>
 * Not covered, because the Python sim doesn't have it ({@link #NOT_COVERED}): hunger, enchantments (Depth Strider,
 * Soul Speed, Swift Sneak, Feather Falling, Protection), fire and Fire Resistance, armour, leather boots on powder
 * snow, entity boxes (boats, shulkers), starting in the crawling pose, every version but 1.20.1 (MoveRules),
 * items but the trident (the hotbar: eating and drinking act through the server), rain, wind charges (1.21 and
 * later; the traces are 1.20.1), and elytra flight with fireworks (GlideTraceTest replays glides recorded in game).
 * Those have their own tests against the game's numbers.
 * <p>
 * An input may name a hotbar slot and a pitch: an object after the yaw, {@code {"slot": 0, "pitch": 90}}, both
 * optional; a scenario may give slot 0's item, {@code "hotbar": "trident:riptide:3"}. The riptide traces use both.
 */
class ParityTest {
    /** What the traces don't check, as the javadoc above says. */
    static final List<String> NOT_COVERED = List.of("hunger", "enchantments", "fire", "armour", "leather boots",
            "entity boxes", "crawling starts", "versions other than 1.20.1",
            "items but the trident (eating and drinking act through the server)", "rain",
            "placed water (a block that appears during the run)", "ender pearl flight (a projectile, not the player)",
            "wind charges (1.21 and later; the traces are 1.20.1)",
            "elytra and fireworks (GlideTraceTest replays glides recorded in game)");

    @TestFactory
    List<DynamicTest> matchesPythonSim() throws Exception {
        JsonObject all;
        try (var r = new InputStreamReader(getClass().getResourceAsStream("/parity.json"), StandardCharsets.UTF_8)) {
            all = JsonParser.parseReader(r).getAsJsonObject();
        }
        List<DynamicTest> tests = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            tests.add(DynamicTest.dynamicTest(e.getKey(), () -> check(e.getKey(), e.getValue().getAsJsonObject())));
        }
        return tests;
    }

    private static void check(String name, JsonObject sc) {
        World w = new World();
        for (JsonElement f : sc.getAsJsonArray("fills")) {
            JsonArray a = f.getAsJsonArray();
            w.fill(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(),
                    a.get(3).getAsInt(), a.get(4).getAsInt(), a.get(5).getAsInt(), a.get(6).getAsString());
        }
        for (JsonElement s : sc.getAsJsonArray("sets")) {
            JsonArray a = s.getAsJsonArray();
            w.set(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsString());
        }
        JsonArray st = sc.getAsJsonArray("start");
        PlayerSim p = new PlayerSim(w, st.get(0).getAsDouble(), st.get(1).getAsDouble(), st.get(2).getAsDouble(),
                st.get(3).getAsFloat());
        JsonObject fx = sc.has("effects") ? sc.getAsJsonObject("effects") : new JsonObject();
        if (fx.has("speed")) p.speedEffect = fx.get("speed").getAsInt();
        if (fx.has("slowness")) p.slowness = fx.get("slowness").getAsInt();
        if (fx.has("jump_boost")) p.jumpBoost = fx.get("jump_boost").getAsInt();
        if (fx.has("slow_falling")) p.slowFalling = fx.get("slow_falling").getAsBoolean();
        if (sc.has("hotbar")) p.hotbar = Hotbar.of(Hotbar.parse(sc.get("hotbar").getAsString()));
        JsonArray trace = sc.getAsJsonArray("trace");
        int t = 0;
        for (JsonElement item : sc.getAsJsonArray("inputs")) {
            JsonArray a = item.getAsJsonArray();
            int ticks = a.get(0).getAsInt();
            Set<String> k = Set.of(a.get(1).getAsString().split(" "));
            if (a.size() > 2) p.yaw = a.get(2).getAsFloat();
            JsonObject use = a.size() > 3 ? a.get(3).getAsJsonObject() : new JsonObject();
            int slot = use.has("slot") ? use.get("slot").getAsInt() : -1;
            float pitch = use.has("pitch") ? use.get("pitch").getAsFloat() : Float.NaN;
            Inputs in = new Inputs(k.contains("forward"), k.contains("back"), k.contains("left"), k.contains("right"),
                    k.contains("jump"), k.contains("sneak"), k.contains("sprint"), k.contains("use"), p.yaw, slot, pitch);
            for (int i = 0; i < ticks; i++, t++) {
                p.tick(in);
                JsonArray exp = trace.get(t).getAsJsonArray();
                String at = name + " tick " + (t + 1);
                assertEquals(exp.get(0).getAsDouble(), p.x, 1e-12, at + " x");
                assertEquals(exp.get(1).getAsDouble(), p.y, 1e-12, at + " y");
                assertEquals(exp.get(2).getAsDouble(), p.z, 1e-12, at + " z");
                assertEquals(exp.get(3).getAsDouble(), p.vx, 1e-12, at + " vx");
                assertEquals(exp.get(4).getAsDouble(), p.vy, 1e-12, at + " vy");
                assertEquals(exp.get(5).getAsDouble(), p.vz, 1e-12, at + " vz");
                assertEquals(exp.get(6).getAsBoolean(), p.onGround, at + " onGround");
                assertEquals(exp.get(7).getAsBoolean(), p.sprinting, at + " sprinting");
                assertEquals(exp.get(8).getAsString(), p.pose.name().toLowerCase(), at + " pose");
            }
        }
    }
}
