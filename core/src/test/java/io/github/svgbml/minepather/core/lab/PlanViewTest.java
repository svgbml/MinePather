package io.github.svgbml.minepather.core.lab;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanViewTest {
    private static final int[] MB = {0, 63, 0, 9, 70, 9};

    /** A floor of 10 by 10 with a 2-block gap across it at z 4 and 5. */
    private static World map() {
        World w = new World();
        for (int x = 0; x < 10; x++)
            for (int z = 0; z < 10; z++) if (z != 4 && z != 5) w.set(x, 63, z, BlockState.parse("stone"));
        return w;
    }

    private static PlayerSim start(World w) {
        return new PlayerSim(w, 4.5, 64, 1.5, 0);
    }

    private static JsonObject read(Path f) throws IOException {
        return JsonParser.parseString(Files.readString(f)).getAsJsonObject();
    }

    private static Set<String> keys(JsonElement o) {
        return new TreeSet<>(o.getAsJsonObject().keySet());
    }

    @Test
    void writesWhatTheViewerReads(@TempDir Path dir) throws IOException {
        World w = map();
        Goal g = new Goal.Block(4, 64, 8);
        PrintStream quiet = new PrintStream(OutputStream.nullOutputStream());
        Path lab = dir.resolve("lab.json"), replayed = dir.resolve("replay.json");
        assertTrue(Lab.jsonOut(w, MB, start(w), new ArrayList<>(), g, new PlanSettings(), false, "test", lab, quiet));
        List<Inputs> keys = new ArrayList<>();
        List<Integer> legEnds = new ArrayList<>();
        Lab.preview(w, MB, start(w), List.of(g), new PlanSettings(), () -> false, keys, legEnds);
        PlanView.replay(start(w), keys, legEnds).write(replayed, w, "test", List.of(g), true, "replayed");
        JsonObject a = read(lab), b = read(replayed);
        assertEquals(keys(a), keys(b));
        assertEquals(keys(a.getAsJsonArray("ticks").get(0)), keys(b.getAsJsonArray("ticks").get(0)));
        assertEquals(keys(a.getAsJsonArray("blocks").get(0)), keys(b.getAsJsonArray("blocks").get(0)));
        assertEquals(keys(a.getAsJsonArray("plans").get(0)), keys(b.getAsJsonArray("plans").get(0)));
    }

    @Test
    void replayMatchesThePreview() {
        World w = map();
        List<Inputs> keys = new ArrayList<>();
        List<Integer> legEnds = new ArrayList<>();
        List<double[]> path = Lab.preview(w, MB, start(w), List.of(new Goal.Block(4, 64, 8)), new PlanSettings(), () -> false, keys, legEnds);
        PlanView v = PlanView.replay(start(w), keys, legEnds);
        List<double[]> at = v.positions();
        assertTrue(at.size() >= path.size());
        List<double[]> tail = at.subList(at.size() - path.size(), at.size());
        for (int i = 0; i < path.size(); i++)
            for (int k = 0; k < 3; k++) assertEquals(path.get(i)[k], tail.get(i)[k], 1e-3, "tick " + i);
        assertEquals(1, v.legs());
    }

    @Test
    void aRecordedRunWritesItsTicks(@TempDir Path dir) throws IOException {
        World w = map();
        PlanView v = PlanView.recorded();
        v.tick(new double[]{4.5, 64, 1.5}, new double[]{0.6, 1.8}, 0f, "", true);
        v.tick(new double[]{4.5, 64, 1.8}, new double[]{0.6, 1.8}, 0f, "W sprint", true);
        v.tick(new double[]{4.5, 64.4, 2.2}, new double[]{0.6, 1.8}, 0f, "W sprint jump", false);
        assertEquals(3, v.ticks());
        Path f = dir.resolve("run.json");
        v.write(f, w, "goto", List.of(new Goal.Block(4, 64, 8)), false, "stopped");
        JsonObject o = read(f);
        JsonArray ticks = o.getAsJsonArray("ticks");
        assertEquals(3, ticks.size());
        assertEquals("W sprint jump", ticks.get(2).getAsJsonObject().get("keys").getAsString());
        assertEquals(false, ticks.get(2).getAsJsonObject().get("ground").getAsBoolean());
        assertTrue(o.getAsJsonArray("blocks").size() > 0);
        // the oldest ticks go past the cap
        PlanView big = PlanView.recorded();
        for (int i = 0; i < PlanView.MAX_RECORDED + 5; i++) big.tick(new double[]{4.5, 64, 1.5}, new double[]{0.6, 1.8}, 0f, "", true);
        assertEquals(PlanView.MAX_RECORDED, big.ticks());
    }
}
