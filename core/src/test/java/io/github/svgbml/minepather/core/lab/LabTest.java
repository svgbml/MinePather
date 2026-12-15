package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.io.ReportFile;
import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.ItemAct;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LabTest {
    /** PreviewTest's flat world. */
    private static final World FLAT = new World().fill(-40, -1, -40, 40, -1, 40, "grass_block");

    @Test
    void runsAReport(@TempDir Path dir) throws Exception {
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 1500;
        ReportFile.Report r = new ReportFile.Report(MapFile.of(FLAT, -40, -1, -40, 40, 3, 40), new double[]{0.5, 0, 0.5, 0},
                List.of(new Goal.Block(6, 0, -8), new Goal.Block(14, 0, 10)), ReportFile.settings(s), List.of(), "1.20.1");
        Path f = dir.resolve("report.json");
        ReportFile.write(f, r);
        assertEquals(2, Lab.runReport(f, 1));
    }

    /** Saves chunk x, z of {@code w} the way the game's history does. */
    private static void save(Path root, String date, World w, int cx, int cz) throws Exception {
        MapFile.ofChunks(w::get, List.of(new int[]{cx, cz}), -2, 5).write(root.resolve(date).resolve("c" + cx + "_" + cz + ".json"));
    }

    @Test
    void historyMergesNewestPerChunk(@TempDir Path root) throws Exception {
        save(root, "2026-12-01", new World().set(1, 0, 1, "stone"), 0, 0);
        save(root, "2026-12-01", new World().set(17, 0, 1, "dirt"), 1, 0);
        save(root, "2026-12-05", new World().set(2, 0, 2, "glass"), 0, 0); // chunk 0,0 changed: the stone went
        save(root, "2026-12-09", new World().set(18, 0, 1, "gold_block"), 1, 0); // after the date asked for

        World w = Lab.history(root, LocalDate.of(2026, 12, 7)).toWorld();
        assertNotNull(w.get(2, 0, 2));
        assertNull(w.get(1, 0, 1));
        assertEquals("dirt", w.get(17, 0, 1).name);
        assertNull(w.get(18, 0, 1));
        assertEquals(2, w.size());

        assertThrows(java.io.IOException.class, () -> Lab.history(root, LocalDate.of(2026, 11, 30)));
    }

    /**
     * {@code maps run --failed}: a line per stage that fails every attempt, with why (last plan, the guide step it
     * was stuck on, the closest spot reached and the guide's way on from there). {@code --stage} runs only the stages named.
     */
    @Test
    void mapsRunWritesTheFailedStages(@TempDir Path dir) throws Exception {
        // a 2-block gap, then a 5-block gap on flat ground (the course's 5b control: no jump clears it)
        World w = new World().fill(0, 0, 0, 2, 0, 4, "stone").fill(0, 0, 7, 2, 0, 10, "stone").fill(0, 0, 16, 2, 0, 20, "stone");
        MapFile.of(w, -2, 0, -2, 4, 4, 22).write(dir.resolve("gaps.json"));
        new MapStages("gaps.json", List.of(
                new MapStages.Stage("2b", new double[]{1.5, 1, 0.5, 0}, new int[]{1, 1, 9}, null, 0),
                new MapStages.Stage("5b", new double[]{1.5, 1, 7.5, 0}, new int[]{1, 1, 18}, null, 0)))
                .write(dir.resolve("gaps.stages.json"));
        Path failed = dir.resolve("failed.txt");

        Lab.MapsRun run = Lab.runMaps(dir, 1, 500, false, null, false, failed);
        assertEquals(2, run.attempted());
        assertEquals(1, run.made());
        List<String> lines = Files.readAllLines(failed);
        assertEquals(1, lines.size(), String.join("\n", lines));
        String l = lines.get(0);
        assertTrue(l.startsWith("gaps | 5b | last plan "), l);
        assertTrue(l.contains(" | stuck on "), l);
        // the closest spot stood on is on the 5b's run-up, at most 4 blocks short of the landing
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(" \\| closest (\\S+) (\\S+) (\\S+) \\(").matcher(l);
        assertTrue(m.find(), l);
        double z = Double.parseDouble(m.group(3));
        assertTrue(z > 7 && z < 11.5, l);
        assertTrue(l.contains(" | guide "), l);

        // --stage: only the stage it names runs; nothing fails, so the file is empty
        run = Lab.runMaps(dir, 1, 500, false, "2b", false, failed);
        assertEquals(1, run.attempted());
        assertEquals(1, run.made());
        assertTrue(Files.readAllLines(failed).isEmpty());
    }

    /** The lab plays a goto through an iron door as the driver does: to the lever, flip it, plan on through the door. */
    @Test
    void leverDoorReplay() {
        // PlannerTest.leverRoom: a room shut by an iron door, the goal inside, the lever on the wall outside
        World w = new World().fill(-20, -1, -20, 20, -1, 20, "grass_block").fill(-3, 0, 5, 3, 2, 11, "stone")
                .fill(-2, 0, 6, 2, 1, 10, "air")
                .set(0, 0, 5, "iron_door[facing=north,half=lower,hinge=left,open=false]")
                .set(0, 1, 5, "iron_door[facing=north,half=upper,hinge=left,open=false]")
                .set(3, 1, 4, "lever[face=wall,facing=north,powered=false]");
        PlanSettings s = new PlanSettings();
        s.useLevers = true;
        s.cpuTimeBudget = true;
        io.github.svgbml.minepather.core.physics.PlayerSim p = new io.github.svgbml.minepather.core.physics.PlayerSim(w, 0.5, 0, -5.5, 0);
        Goal g = new Goal.Block(0, 0, 9);
        java.io.PrintStream quiet = new java.io.PrintStream(java.io.OutputStream.nullOutputStream());
        Lab.playTo(w, w.bounds(), p, g, s, false, 0, quiet, new long[]{0}, null, () -> false);
        assertTrue(g.reached(p), "ends at " + p.x + " " + p.y + " " + p.z);
        assertEquals("true", w.get(0, 0, 5).prop("open", "false"));
    }

    /**
     * An item act ends a plan (Plan.Status.ITEM): the lab plays the plan, then the act, as the driver does, and the
     * next plan starts from what the act gave. Here a hand-made plan that stops and eats bread at 6 food: after it
     * the player may sprint, and a 3-block gap that was out of reach is found.
     */
    @Test
    void anActEndsThePlan() {
        World w = new World().fill(-6, -1, -6, 6, -1, 2, "stone").fill(-6, -1, 6, 6, -1, 14, "stone");
        io.github.svgbml.minepather.core.physics.PlayerSim p = new io.github.svgbml.minepather.core.physics.PlayerSim(w, 0.5, 0, -3.5, 0);
        p.food = 6;
        p.hotbar = Hotbar.of(null, Hotbar.parse("bread*2"));
        Goal g = new Goal.Block(0, 0, 9);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        assertTrue(new Planner(w, w.bounds(), g, s, 20).plan(p.copy()).status().noRoute(), "hungry: no sprint, no way over");
        List<Inputs> stop = List.of(Inputs.none(0), Inputs.none(0));
        Plan eat = Plan.failed(Plan.Status.ITEM, 0, 0).with(stop, List.of(new double[3], new double[3]), false, Plan.Status.ITEM, null)
                .withItem(new ItemAct(ItemAct.Kind.EAT, 1, 0, Float.NaN, 32, null));
        assertEquals("partial (to use an item)", eat.text());
        java.io.PrintStream quiet = new java.io.PrintStream(java.io.OutputStream.nullOutputStream());
        List<double[]> path = new java.util.ArrayList<>();
        assertEquals(2 + 32, Lab.play(w, p, eat, 0, false, quiet, path, null));
        assertEquals(34, path.size());
        assertEquals(11, p.food);
        assertEquals(1, p.hotbar.get(1).count());
        Plan next = new Planner(w, w.bounds(), g, s, 20).plan(p.copy());
        assertEquals(Plan.Status.FOUND, next.status(), next.text());
        assertTrue(next.inputs().stream().anyMatch(Inputs::sprint), "sprints over");
        // ItemAct.apply gives the same, on a copy
        io.github.svgbml.minepather.core.physics.PlayerSim q = new io.github.svgbml.minepather.core.physics.PlayerSim(w, 0.5, 0, -3.5, 0);
        q.food = 6;
        q.hotbar = Hotbar.of(null, Hotbar.parse("bread*2"));
        io.github.svgbml.minepather.core.physics.PlayerSim fed = ItemAct.apply(q, eat.item(), null);
        assertEquals(11, fed.food);
        assertEquals(6, q.food, "apply leaves its start alone");
    }
}
