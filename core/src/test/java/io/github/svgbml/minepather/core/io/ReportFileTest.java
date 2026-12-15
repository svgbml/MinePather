package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonObject;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportFileTest {
    @Test
    void roundTrip(@TempDir Path dir) throws Exception {
        World w = new World().fill(0, 0, 0, 3, 0, 3, "stone").set(1, 1, 2, "oak_slab[type=bottom]");
        MapFile map = MapFile.of(w, 0, 0, 0, 3, 1, 3);
        PlanSettings s = new PlanSettings();
        s.difficulty = 3;
        s.ignoreFallDamage = true;
        s.timeBudgetMs = 1234;
        List<ReportFile.PlanLine> plans = List.of(
                new ReportFile.PlanLine("FOUND", "found", 40, true, 1200, 85, new double[]{3.5, 1, 3.5}),
                new ReportFile.PlanLine("NO_ROUTE", "no route: nothing connects to the goal", 0, false, 7, 3, null));
        ReportFile.Report r = new ReportFile.Report(map, new double[]{0.5, 1, 0.5, 90},
                List.of(new Goal.Block(2, 1, 0), new Goal.Block(3, 1, 3)), ReportFile.settings(s), plans, "1.21.11");
        Path f = dir.resolve("report.json");
        ReportFile.write(f, r);
        assertTrue(Files.readString(f).contains("\"format\":\"minepather-report\""));

        ReportFile.Report back = ReportFile.read(f);
        assertArrayEquals(map.bounds(), back.map().bounds());
        assertEquals(w.size(), back.map().toWorld().size());
        assertArrayEquals(r.start(), back.start());
        assertEquals(r.goals(), back.goals());
        assertEquals(r.settings(), back.settings());
        assertEquals(plans, back.lastPlans());
        assertEquals("1.21.11", back.mc());

        PlanSettings t = new PlanSettings();
        ReportFile.apply(back.settings(), t);
        assertEquals(3, t.difficulty);
        assertTrue(t.ignoreFallDamage);
        assertEquals(1234, t.timeBudgetMs);
    }

    @Test
    void settingsKeepOnlyThePlainFields() {
        JsonObject o = ReportFile.settings(new PlanSettings());
        assertTrue(o.has("heuristicWeight"));
        assertTrue(o.has("useDoors"));
        for (String gone : List.of("memory", "guides", "coarse", "barriers", "deadEnds", "AREA_MARGIN"))
            assertFalse(o.has(gone), gone);
    }

    @Test
    void applySkipsUnknownAndWrongKeys() {
        JsonObject o = new JsonObject();
        o.addProperty("difficulty", 4);
        o.addProperty("noSuchSetting", 1);
        o.addProperty("minHealth", "lots");
        PlanSettings s = new PlanSettings();
        ReportFile.apply(o, s);
        assertEquals(4, s.difficulty);
        assertEquals(new PlanSettings().minHealth, s.minHealth);
    }

    @Test
    void readsWithoutOptionalFields(@TempDir Path dir) throws Exception {
        MapFile map = MapFile.of(new World().fill(0, 0, 0, 1, 0, 1, "stone"), 0, 0, 0, 1, 1, 1);
        Path m = dir.resolve("map.json");
        map.write(m);
        String json = "{\"format\":\"minepather-report\",\"version\":1,\"start\":[0.5,1,0.5],\"goals\":[[1,1,1]],"
                + "\"map\":" + Files.readString(m) + "}";
        Path f = Files.writeString(dir.resolve("report.json"), json);

        ReportFile.Report r = ReportFile.read(f);
        assertEquals(List.of(new Goal.Block(1, 1, 1)), r.goals());
        assertEquals(List.of(), r.lastPlans());
        assertEquals(new JsonObject(), r.settings());
        assertEquals(map.mc, r.mc());
        PlanSettings s = new PlanSettings();
        ReportFile.apply(r.settings(), s);
        assertEquals(new PlanSettings().difficulty, s.difficulty);
    }

    @Test
    void planLineWithoutAnEnd() {
        ReportFile.PlanLine p = ReportFile.PlanLine.of(io.github.svgbml.minepather.core.plan.Plan.failed(
                io.github.svgbml.minepather.core.plan.Plan.Status.NO_ROUTE_FOUND, 12, 30));
        assertEquals("NO_ROUTE_FOUND", p.status());
        assertEquals("no route found", p.text());
        assertEquals(12, p.nodes());
        assertEquals(30, p.millis());
        assertFalse(p.complete());
        assertNull(p.end());
    }

    /** A version 1 report: its goals are blocks, [x, y, z] each. */
    @Test
    void readsTheOldGoals(@TempDir Path dir) throws Exception {
        MapFile map = MapFile.of(new World().fill(0, 0, 0, 1, 0, 1, "stone"), 0, 0, 0, 1, 1, 1);
        Path m = dir.resolve("map.json");
        map.write(m);
        String json = "{\"format\":\"minepather-report\",\"version\":1,\"start\":[0.5,1,0.5],\"goals\":[[1,1,0],[1,1,1]],"
                + "\"map\":" + Files.readString(m) + "}";
        ReportFile.Report r = ReportFile.read(Files.writeString(dir.resolve("old.json"), json));
        assertEquals(List.of(new Goal.Block(1, 1, 0), new Goal.Block(1, 1, 1)), r.goals());
    }

    @Test
    void everyGoalKindRoundTrips(@TempDir Path dir) throws Exception {
        MapFile map = MapFile.of(new World().fill(0, 0, 0, 3, 0, 3, "stone"), 0, 0, 0, 3, 1, 3);
        List<Goal> goals = List.of(new Goal.Block(2, 1, 0), new Goal.Height(5), new Goal.Surface(), new Goal.Area(3, 3, 0, 1));
        Path f = dir.resolve("report.json");
        ReportFile.write(f, new ReportFile.Report(map, new double[]{0.5, 1, 0.5, 0}, goals, new JsonObject(), List.of(), "1.20.1"));
        String text = Files.readString(f);
        assertTrue(text.contains("\"version\":2"), text);
        assertTrue(text.contains("[2,1,0]"), "a block as before: " + text);
        assertTrue(text.contains("\"y 5\""), text);
        assertEquals(goals, ReportFile.read(f).goals());
    }
}
