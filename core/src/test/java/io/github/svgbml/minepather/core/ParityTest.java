package io.github.svgbml.minepather.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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

/** Replays the Python reference sim's traces (python-sim/make_parity.py) and demands the same numbers. */
class ParityTest {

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
        JsonArray trace = sc.getAsJsonArray("trace");
        int t = 0;
        for (JsonElement item : sc.getAsJsonArray("inputs")) {
            JsonArray a = item.getAsJsonArray();
            int ticks = a.get(0).getAsInt();
            Set<String> k = Set.of(a.get(1).getAsString().split(" "));
            if (a.size() > 2) p.yaw = a.get(2).getAsFloat();
            Inputs in = new Inputs(k.contains("forward"), k.contains("back"), k.contains("left"), k.contains("right"),
                    k.contains("jump"), k.contains("sneak"), k.contains("sprint"), false, p.yaw);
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
