package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.HistoryIndex;
import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.io.ReportFile;
import io.github.svgbml.minepather.core.memory.Sectioner;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.Pearl;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.DeadEnds;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.GuideCache;
import io.github.svgbml.minepather.core.plan.ItemAct;
import io.github.svgbml.minepather.core.plan.Levers;
import io.github.svgbml.minepather.core.plan.PlanArea;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.World;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline runner: plans on an exported map and checks the plan by replaying it in the physics.
 * <pre>
 * gradlew :core:run --args="map.json [--goal x y z | y H | surface | area x1 z1 x2 z2] [--start x y z] [--ignore-fall] [--levers] [--fall-damage N] [--budget ms] [--weight w] [--trace] [--guide] [--via x y z]... [--area x1 y1 z1 x2 y2 z2] [--trials N [--name jump]] [--json-out run.json] [--routes file] | --history folder --date yyyy-MM-dd [the same options] | --report report.json [--trials N] | maps run [--trials N] [--dir dir] [--budget ms] [--stage name] [--trace] [--failed file] | course ... | lablog"
 * </pre>
 * Start and goal default to the ones saved in the map. {@code --history} plays on a server's map history as it was
 * on a day (see {@link #history}) instead of a map file. {@code --report} plans a goto saved with {@code #report} again,
 * {@code maps run} runs the real maps in {@code maps/real} against their stages (see {@link #runMaps}).
 */
public final class Lab {
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("usage: Lab map.json [--goal x y z | y H | surface | area x1 z1 x2 z2] [--start x y z] [--ignore-fall] [--levers] [--fall-damage N] [--budget ms] [--weight w] [--trace] [--guide] [--via x y z]... [--area x1 y1 z1 x2 y2 z2] [--trials N [--name jump]] [--json-out run.json] [--routes file] | --history folder --date yyyy-MM-dd [the same options] | --report report.json [--trials N] | maps run [--trials N] [--dir dir] [--budget ms] [--stage name] [--trace] [--failed file] | course ... | lablog");
            System.exit(2);
        }
        if (args[0].equals("course")) {
            JumpCourse.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args[0].equals("lablog")) { // move runs logged the old way into the month files, rebuild the totals
            LabLogTotals.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args[0].equals("--report")) {
            if (args.length < 2) throw new IllegalArgumentException("--report needs a report file");
            int n = 1;
            for (int i = 2; i < args.length; i++) {
                if (args[i].equals("--trials")) n = Integer.parseInt(args[++i]);
                else throw new IllegalArgumentException("unknown option " + args[i]);
            }
            ReportFile.Report r = ReportFile.read(Path.of(args[1]));
            int reached = runReport(r, Path.of(args[1]).getFileName().toString(), n);
            System.exit(reached == r.goals().size() ? 0 : 1);
        }
        if (args[0].equals("maps")) {
            if (args.length < 2 || !args[1].equals("run"))
                throw new IllegalArgumentException("usage: maps run [--trials N] [--dir dir] [--budget ms] [--stage name] [--trace] [--failed file]");
            int n = 10;
            long budget = 2000;
            Path dir = Path.of("maps", "real"), failed = null;
            String stage = null;
            boolean trace = false;
            for (int i = 2; i < args.length; i++) {
                switch (args[i]) {
                    case "--trials" -> n = Integer.parseInt(args[++i]);
                    case "--dir" -> dir = Path.of(args[++i]);
                    case "--budget" -> budget = Long.parseLong(args[++i]);
                    case "--stage" -> stage = args[++i]; // a stage's name, or a part of the names
                    case "--trace" -> trace = true; // every stage run once more, printing each tick (Lab --trace)
                    case "--failed" -> failed = Path.of(args[++i]); // a line per stage that fails every attempt, with why
                    default -> throw new IllegalArgumentException("unknown option " + args[i]);
                }
            }
            if (!Files.isDirectory(dir)) {
                System.out.println("no folder " + dir.toAbsolutePath() + ": put the real maps and their .stages.json files there");
                System.exit(2);
            }
            MapsRun run = runMaps(dir, n, budget, true, stage, trace, failed);
            System.out.printf("%d of %d attempts made%n", run.made(), run.attempted());
            return;
        }
        MapFile map;
        String mapName;
        int first = 1;
        if (args[0].equals("--history")) {
            if (args.length < 4 || !args[2].equals("--date"))
                throw new IllegalArgumentException("usage: --history <server folder> --date <yyyy-MM-dd> [options]");
            LocalDate date = LocalDate.parse(args[3]);
            map = history(Path.of(args[1]), date);
            mapName = Path.of(args[1]).getFileName() + " on " + date;
            first = 4;
            int[] b = map.bounds();
            System.out.printf("history %s: %d x %d blocks, y %d to %d%n", mapName, map.size[0], map.size[2], b[1], b[4]);
        } else {
            map = MapFile.read(Path.of(args[0]));
            mapName = Path.of(args[0]).getFileName().toString();
        }
        // the movement of the version the map was exported from, unless -Dminepather.mc says otherwise
        MoveRules.current = MoveRules.of(System.getProperty("minepather.mc", map.mc));
        double[] start = map.player;
        Goal goal = map.goal == null ? null : new Goal.Block(map.goal[0], map.goal[1], map.goal[2]);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true; // the same search however many runs share the computer
        boolean trace = false, guide = false;
        String jsonOut = null;
        int trials = 0;
        String name = null;
        List<Goal> via = new ArrayList<>();
        int[] mb = map.bounds();
        for (int i = first; i < args.length; i++) {
            switch (args[i]) {
                case "--goal" -> { // x y z, y <h>, surface or area <x1> <z1> <x2> <z2> (Goal.parse)
                    int words = switch (args[i + 1]) {
                        case "y" -> 2;
                        case "surface" -> 1;
                        case "area" -> 5;
                        default -> 3;
                    };
                    goal = Goal.parse(String.join(" ", java.util.Arrays.copyOfRange(args, i + 1, i + 1 + words)));
                    i += words;
                }
                case "--start" -> start = new double[]{Double.parseDouble(args[++i]), Double.parseDouble(args[++i]),
                        Double.parseDouble(args[++i]), 0};
                case "--ignore-fall" -> s.ignoreFallDamage = true;
                case "--levers" -> s.useLevers = true; // plan to the lever of an iron door, and flip it, as the driver does
                case "--fall-damage" -> { // take up to this much fall damage per drop, as a survival player may
                    s.maxFallDamagePerJump = Integer.parseInt(args[++i]);
                    s.minHealth = 1;
                }
                case "--budget" -> s.timeBudgetMs = Long.parseLong(args[++i]);
                case "--weight" -> s.heuristicWeight = Double.parseDouble(args[++i]);
                case "--trace" -> trace = true;
                case "--json-out" -> jsonOut = args[++i]; // the run for tools/viewer: blocks, ticks, inputs, plans
                case "--guide" -> guide = true;
                case "--trials" -> trials = Integer.parseInt(args[++i]);
                case "--name" -> name = args[++i];
                case "--via" -> via.add(new Goal.Block(Integer.parseInt(args[++i]), Integer.parseInt(args[++i]), Integer.parseInt(args[++i])));
                case "--area" -> { // keep the planner inside this box, e.g. a building whose outside is off limits
                    int[] a = new int[6];
                    for (int k = 0; k < 6; k++) a[k] = Integer.parseInt(args[++i]);
                    mb = new int[]{Math.max(mb[0], Math.min(a[0], a[3])), Math.max(mb[1], Math.min(a[1], a[4])),
                            Math.max(mb[2], Math.min(a[2], a[5])), Math.min(mb[3], Math.max(a[0], a[3])),
                            Math.min(mb[4], Math.max(a[1], a[4])), Math.min(mb[5], Math.max(a[2], a[5]))};
                }
                case "--routes" -> { // a route memory file from the game (minepather/routes/...); read, never written
                    s.memory = io.github.svgbml.minepather.core.memory.RouteMemory.read(Path.of(args[++i]));
                    System.out.println("route memory: " + s.memory.sections().size() + " remembered section(s)");
                }
                default -> throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (start == null || goal == null) throw new IllegalArgumentException("map has no start/goal; pass --start and --goal");

        World w = map.toWorld();
        PlayerSim p = new PlayerSim(w, start[0], start[1], start[2], start.length > 3 ? (float) start[3] : 0);
        Goal g = goal;
        if (trials > 0) {
            if (name == null) name = String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f to %s", start[0], start[1], start[2], g);
            trials(map, mb, mapName, start, via, g, s, trials, name);
            return;
        }
        if (guide) {
            for (double[] c : new Planner(w, area(mb, p, g), g, s, 20).guideRoute(p))
                System.out.printf("guide %4.0f %4.0f %4.0f  feet %7.3f  %6.1f ticks to go%n", c[0], c[1], c[2], c[3], c[4]);
        }
        boolean reached = jsonOut(w, mb, p, via, g, s, trace, mapName, jsonOut == null ? null : Path.of(jsonOut), System.out);
        System.exit(reached ? 0 : 1);
    }

    /**
     * The run as the in-game driver makes it: checkpoints ({@code via}) first, in order, then the goal, printing as it
     * goes; with {@code file}, the run written there for tools/viewer ({@code --json-out}). Whether the goal is reached.
     */
    static boolean jsonOut(World w, int[] mb, PlayerSim p, List<Goal> via, Goal g, PlanSettings s, boolean trace, String mapName,
                           Path file, java.io.PrintStream out) throws IOException {
        PlayerSim replay = p.copy();
        PlanView view = file == null ? null : new PlanView(replay);
        int t = 0;
        long[] ahead = {0};
        via.add(g);
        for (Goal target : via) {
            if (target != g) out.println("checkpoint " + target);
            PlanSettings ls = s.copy();
            ls.stopAtGoal = s.stopAtGoal && target == g; // a checkpoint: run on
            t = playTo(w, mb, replay, target, ls, trace, t, out, ahead, null, () -> false, view);
            if (!target.reached(replay)) break;
            if (target != g) out.printf("  checkpoint reached after %d ticks (%.1f s)%n", t, t / 20.0);
        }
        String end = String.format(java.util.Locale.ROOT, "replay ends at %.2f %.2f %.2f after %d ticks (%.1f s), goal %s%s, fall damage %d",
                replay.x, replay.y, replay.z, t, t / 20.0, g, g.reached(replay) ? " reached" : " NOT reached", replay.totalFallDamage);
        out.println(end);
        if (view != null) {
            view.write(file, w, mapName, via, g.reached(replay), end);
            out.println("wrote " + file.toAbsolutePath() + ": open it in tools/viewer/index.html");
        }
        return g.reached(replay);
    }

    /** A chunk file of the map history: {@code c<x>_<z>.json}. */
    private static final Pattern CHUNK_FILE = Pattern.compile("c(-?\\d+)_(-?\\d+)\\.json");

    /**
     * A server's map history (see {@link HistoryIndex}) as it was on {@code date}: for each chunk, the newest file
     * saved on or before that day. The box spans every chunk found; the chunks never saved are air.
     */
    static MapFile history(Path folder, LocalDate date) throws IOException {
        HistoryIndex index = new HistoryIndex(folder, Long.MAX_VALUE);
        Map<Long, Path> newest = new HashMap<>();
        LocalDate last = null;
        for (LocalDate d : index.dates()) {
            if (d.isAfter(date)) break;
            for (Path f : index.files(d)) {
                Matcher m = CHUNK_FILE.matcher(f.getFileName().toString());
                if (!m.matches()) continue;
                newest.put(MapFile.chunkKey(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))), f); // a later day wins
                last = d;
            }
        }
        if (newest.isEmpty()) throw new IOException("no chunks saved in " + folder + " up to " + date);
        Map<Long, World> worlds = new HashMap<>();
        List<int[]> chunks = new ArrayList<>();
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        String mc = null;
        for (Map.Entry<Long, Path> e : newest.entrySet()) {
            MapFile m = MapFile.read(e.getValue());
            worlds.put(e.getKey(), m.toWorld());
            long k = e.getKey();
            chunks.add(new int[]{(int) (k >> 32), (int) k});
            int[] b = m.bounds();
            minY = Math.min(minY, b[1]);
            maxY = Math.max(maxY, b[4]);
            if (mc == null || e.getValue().getParent().getFileName().toString().equals(last.toString())) mc = m.mc;
        }
        MapFile merged = MapFile.ofChunks((x, y, z) -> {
            World w = worlds.get(MapFile.chunkKey(x >> 4, z >> 4));
            return w == null ? null : w.get(x, y, z);
        }, chunks, minY, maxY);
        merged.mc = mc;
        return merged;
    }

    /**
     * Plans a report (see {@link ReportFile}) again, the way the plain lab run does: from its start through its
     * checkpoints to its goal, with its settings. Prints a line per goal. With {@code trials} above 1, it then runs
     * the whole route that many times from slightly different start spots and logs the success rate, like
     * {@code --trials}. Returns how many goals the first run reached.
     */
    public static int runReport(Path file, int trials) throws IOException, InterruptedException {
        return runReport(ReportFile.read(file), file.getFileName().toString(), trials);
    }

    static int runReport(ReportFile.Report r, String name, int trials) throws InterruptedException {
        MoveRules before = MoveRules.current;
        MoveRules.current = MoveRules.of(System.getProperty("minepather.mc", r.mc()));
        try {
            PlanSettings s = new PlanSettings();
            ReportFile.apply(r.settings(), s);
            s.cpuTimeBudget = true; // the same search however many runs share the computer
            int[] mb = r.map().bounds();
            double[] start = r.start();
            List<Goal> goals = r.goals();
            Goal g = goals.get(goals.size() - 1);
            System.out.printf(java.util.Locale.ROOT, "report %s (made in %s): from %.2f %.2f %.2f, %d goal(s), budget %d ms%n",
                    name, r.mc(), start[0], start[1], start[2], goals.size(), s.timeBudgetMs);
            for (ReportFile.PlanLine p : r.lastPlans())
                System.out.printf("  in the game: %s, %d ticks, %d nodes, %d ms%n", p.text(), p.ticks(), p.nodes(), p.millis());
            World w = r.map().toWorld();
            PlayerSim replay = new PlayerSim(w, start[0], start[1], start[2], start.length > 3 ? (float) start[3] : 0);
            int t = 0, reached = 0;
            long[] ahead = {0};
            for (int k = 0; k < goals.size(); k++) {
                Goal target = goals.get(k);
                String what = target == g ? "goal " + target : "checkpoint " + (k + 1) + " (" + target + ")";
                PlanSettings ls = s.copy();
                ls.stopAtGoal = s.stopAtGoal && target == g; // a checkpoint: run on
                t = playTo(w, mb, replay, target, ls, false, t, System.out, ahead, null, () -> false);
                if (!target.reached(replay)) {
                    System.out.printf(java.util.Locale.ROOT, "%s NOT reached: ends at %.2f %.2f %.2f after %d ticks (%.1f s)%n",
                            what, replay.x, replay.y, replay.z, t, t / 20.0);
                    break;
                }
                reached++;
                System.out.printf(java.util.Locale.ROOT, "%s reached after %d ticks (%.1f s), fall damage %d%n",
                        what, t, t / 20.0, replay.totalFallDamage);
            }
            if (trials > 1) trials(r.map(), mb, name, start, new ArrayList<>(goals.subList(0, goals.size() - 1)), g, s, trials,
                    "report " + name);
            return reached;
        } finally {
            MoveRules.current = before;
        }
    }

    /** What {@code maps run} did: attempts in all, and how many of them reached their goal. */
    public record MapsRun(int attempted, int made) {}

    /**
     * Runs every real map in {@code dir}: for each {@code <name>.stages.json}, the map file it names (relative to
     * {@code dir}), each stage {@code trials} times from slightly different start spots, the way the jump course runs
     * a station. Prints a table per map and logs it.
     */
    public static MapsRun runMaps(Path dir, int trials, long budgetMs) throws IOException, InterruptedException {
        return runMaps(dir, trials, budgetMs, true);
    }

    /** The same; with {@code log} false (for tests) there is no warm-up and nothing goes to the lab log. */
    static MapsRun runMaps(Path dir, int trials, long budgetMs, boolean log) throws IOException, InterruptedException {
        return runMaps(dir, trials, budgetMs, log, null, false, null);
    }

    /**
     * The same, for the stages named {@code stage} only (or whose names contain it, when none is named that; null: all).
     * With {@code trace} each of them is played once more after its attempts, as a goto in the lab is, printing every
     * plan and tick ({@link #playTo}). With {@code failed} set, that file gets a line for each stage that failed every
     * attempt ({@link #failedLine}); it is written empty when none did.
     */
    static MapsRun runMaps(Path dir, int trials, long budgetMs, boolean log, String stage, boolean trace, Path failed)
            throws IOException, InterruptedException {
        List<String> failedLines = failed == null ? null : new ArrayList<>();
        int stagesRun = 0;
        List<Path> files;
        try (java.util.stream.Stream<Path> list = Files.list(dir)) {
            files = list.filter(f -> f.getFileName().toString().endsWith(STAGES)).sorted().toList();
        }
        if (files.isEmpty()) System.out.println("no <map>" + STAGES + " files in " + dir.toAbsolutePath());
        int attempted = 0, made = 0;
        for (Path f : files) {
            String name = f.getFileName().toString();
            name = name.substring(0, name.length() - STAGES.length());
            MapStages stages;
            MapFile map;
            try {
                stages = MapStages.read(f);
                map = MapFile.read(dir.resolve(stages.map()));
            } catch (IOException e) {
                System.out.println("skipped " + name + ": " + e.getMessage());
                continue;
            }
            if (stages.stages().isEmpty()) {
                System.out.println("skipped " + name + ": no stages");
                continue;
            }
            List<JumpCourse.Station> picked = pick(stations(name, map, stages), stage);
            if (picked.isEmpty()) continue;
            stagesRun += picked.size();
            MoveRules before = MoveRules.current;
            MoveRules.current = MoveRules.of(System.getProperty("minepather.mc", map.mc));
            try {
                int[] r = runMap(name, map, picked, trials, budgetMs, log, stage, trace, failedLines);
                attempted += r[0];
                made += r[1];
            } finally {
                MoveRules.current = before;
            }
        }
        if (stage != null && stagesRun == 0 && !files.isEmpty()) System.out.println("no stage named " + stage);
        if (failed != null) {
            Files.write(failed, failedLines);
            System.out.printf("%d stage(s) failed every attempt: %s%n", failedLines.size(), failed.toAbsolutePath());
        }
        return new MapsRun(attempted, made);
    }

    /** The stages named f; when none is, those whose names contain f; all of them for null. */
    static List<JumpCourse.Station> pick(List<JumpCourse.Station> all, String f) {
        if (f == null) return all;
        List<JumpCourse.Station> named = all.stream().filter(s -> s.id.equals(f)).toList();
        return !named.isEmpty() ? named : all.stream().filter(s -> s.id.contains(f)).toList();
    }

    /**
     * A {@code --failed} line for stage s of map, from one of its failed attempts (a, or null when every attempt
     * threw: then {@code threw} says what): {@code map | stage | last plan STATUS: text | stuck on <guide step> |
     * closest x y z (d from the goal) | guide <next step from there>}. "stuck on" is the last {@link Plan#stuckOn}
     * of the attempt's plans, the guide step its search couldn't make; "closest" the spot nearest the goal block it
     * stood (swam, climbed) on; "guide" the guide map's next step from that spot, the jump to make there. A "-" is
     * nothing known.
     */
    static String failedLine(String map, World w, JumpCourse.Station s, JumpCourse.Attempt a, String threw, long budgetMs) {
        StringBuilder b = new StringBuilder(map).append(" | ").append(s.id).append(" | ");
        if (a == null) return b.append(threw == null ? "not attempted" : threw).toString();
        Plan p = a.plan();
        b.append("last plan ").append(p == null ? "-" : p.status() + ": " + (p.complete() ? JumpCourse.failure(a) : p.text()));
        b.append(" | stuck on ").append(a.stuckOn() == null ? "-" : a.stuckOn().toString());
        double[] c = a.closest();
        if (c == null) return b.append(" | closest - | guide -").toString();
        b.append(String.format(java.util.Locale.ROOT, " | closest %.2f %.2f %.2f (%.1f from the goal)", c[0], c[1], c[2], c[4]));
        Goal g = new Goal.Block(s.goal[0], s.goal[1], s.goal[2]);
        List<double[]> route = new Planner(w, s.bounds, g, JumpCourse.settings(s, budgetMs), 20)
                .guideRoute(new PlayerSim(w, c[0], c[1], c[2], (float) c[3]));
        b.append(" | guide ");
        if (route.size() >= 2) b.append(cell(route.get(0))).append(" -> ").append(cell(route.get(1)));
        else b.append(route.isEmpty() ? "-" : "no way on from " + cell(route.get(0)));
        return b.toString();
    }

    /** A guide route entry's cell, "x y z" (as DeadEnds.Step writes it). */
    private static String cell(double[] r) {
        return (int) r[0] + " " + (int) r[1] + " " + (int) r[2];
    }

    static final String STAGES = ".stages.json";

    /** The stages as jump course stations: area clipped to the map (the whole map without one). */
    private static List<JumpCourse.Station> stations(String name, MapFile map, MapStages stages) {
        int[] mb = map.bounds();
        List<JumpCourse.Station> out = new ArrayList<>();
        for (MapStages.Stage st : stages.stages()) {
            JumpCourse.Station s = new JumpCourse.Station();
            s.id = st.name();
            s.name = st.name();
            s.section = name;
            s.expected = "normal";
            s.start = st.start().length > 3 ? st.start().clone() : new double[]{st.start()[0], st.start()[1], st.start()[2], 0};
            s.goal = st.goal().clone();
            int[] a = st.area();
            s.bounds = a == null ? mb : new int[]{Math.max(mb[0], Math.min(a[0], a[3])), Math.max(mb[1], Math.min(a[1], a[4])),
                    Math.max(mb[2], Math.min(a[2], a[5])), Math.min(mb[3], Math.max(a[0], a[3])),
                    Math.min(mb[4], Math.max(a[1], a[4])), Math.min(mb[5], Math.max(a[2], a[5]))};
            s.maxFallDamage = st.maxFallDamage();
            out.add(s);
        }
        return out;
    }

    /**
     * Every station of one map {@code trials} times, spread over the cores; prints (and logs) its table. {attempted, made}.
     * With {@code trace} each station is then played once more, printing every tick; to {@code failed} (when not null)
     * goes a line for each station no attempt made.
     */
    private static int[] runMap(String name, MapFile map, List<JumpCourse.Station> stations, int trials, long budgetMs, boolean log,
                                String filter, boolean trace, List<String> failed) throws InterruptedException {
        World world = map.toWorld();
        // the world caches block shapes as it goes, so every thread gets its own copy
        ThreadLocal<World> worlds = ThreadLocal.withInitial(map::toWorld);
        int n = stations.size();
        int[] attempted = new int[n], made = new int[n];
        JumpCourse.Attempt[] missed = new JumpCourse.Attempt[n]; // the last failed attempt per station, for --failed
        String[] threw = new String[n];
        List<java.util.Map<String, Integer>> why = new ArrayList<>();
        for (int k = 0; k < n; k++) why.add(new java.util.TreeMap<>());
        if (log) { // warm-up, not counted: the first searches run before Java has compiled the planner
            System.out.printf("%s: warming up...%n", name);
            long end = System.currentTimeMillis() + 8000;
            for (int k = 0; System.currentTimeMillis() < end; k = (k + 1) % n) {
                JumpCourse.Station s = stations.get(k);
                JumpCourse.attempt(world, s, new PlayerSim(world, s.start[0], s.start[1], s.start[2], (float) s.start[3]), budgetMs);
            }
        }
        int threads = Math.max(1, Math.min(n * trials, Runtime.getRuntime().availableProcessors() / 2));
        System.out.printf("%s: %d stage(s) x %d attempts on %d threads...%n", name, n, trials, threads);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        for (int k = 0; k < n; k++) {
            JumpCourse.Station s = stations.get(k);
            int stage = k;
            for (double[] st : Trials.starts(world, s.start, trials, (name + "/" + s.id).hashCode())) {
                pool.submit(() -> {
                    String reason;
                    boolean ok = false;
                    JumpCourse.Attempt a = null;
                    // the pool keeps what a task throws in a future nobody reads: catch it here, so it counts as missed
                    try {
                        World w = worlds.get();
                        a = JumpCourse.attempt(w, s, new PlayerSim(w, st[0], st[1], st[2], (float) st[3]), budgetMs);
                        ok = a.ok();
                        reason = ok ? null : JumpCourse.failure(a);
                    } catch (RuntimeException | Error e) {
                        reason = "threw " + e.getClass().getSimpleName();
                        synchronized (System.out) {
                            System.out.println("  " + s.id + " from " + java.util.Arrays.toString(st) + ": " + e);
                            e.printStackTrace(System.out);
                        }
                    }
                    synchronized (made) {
                        attempted[stage]++;
                        if (ok) made[stage]++;
                        else {
                            why.get(stage).merge(reason, 1, Integer::sum);
                            if (a != null) missed[stage] = a;
                            else threw[stage] = reason;
                        }
                    }
                });
            }
        }
        pool.shutdown();
        pool.awaitTermination(1, java.util.concurrent.TimeUnit.DAYS);
        if (trace) {
            for (JumpCourse.Station s : stations) {
                System.out.printf("%s, %s traced:%n", name, s.id);
                PlayerSim p = new PlayerSim(world, s.start[0], s.start[1], s.start[2], (float) s.start[3]);
                Goal g = new Goal.Block(s.goal[0], s.goal[1], s.goal[2]);
                // like an attempt: the first plan without stopping first
                int t = playTo(world, s.bounds, p, g, JumpCourse.settings(s, budgetMs), true, 0, System.out, new long[]{budgetMs},
                        null, () -> false);
                System.out.printf(java.util.Locale.ROOT, "  %s after %d ticks, ends at %.2f %.2f %.2f%n",
                        g.reached(p) ? "made" : "missed", t, p.x, p.y, p.z);
            }
        }
        List<Trials.Row> rows = new ArrayList<>();
        int tried = 0, hit = 0;
        for (int k = 0; k < n; k++) {
            rows.add(new Trials.Row(stations.get(k).id, attempted[k], made[k]));
            tried += attempted[k];
            hit += made[k];
            if (!why.get(k).isEmpty()) System.out.println("  " + stations.get(k).id + ": " + why.get(k));
            if (failed != null && attempted[k] > 0 && made[k] == 0)
                failed.add(failedLine(name, world, stations.get(k), missed[k], threw[k], budgetMs));
        }
        Trials.report(String.format(java.util.Locale.ROOT, "map %s%s, %d attempts per stage, budget %d ms%s", name,
                filter == null ? "" : " (" + filter + ")", trials, budgetMs, JumpCourse.IGNORE_FALL ? ", fall damage ignored" : ""),
                rows, log);
        return new int[]{tried, hit};
    }

    /** A few plans whose results are thrown away, so the measured ones run compiled code. */
    static void warmUp(World w, int[] mb, double[] st, Goal g, PlanSettings s) {
        PlayerSim p = new PlayerSim(w, st[0], st[1], st[2], (float) st[3]);
        long end = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < end) new Planner(w, area(mb, p, g), g, s, 20).plan(p.copy());
    }

    /**
     * Plan, play it, plan on from its end like the driver: the next plan is made while this one plays, with the
     * budget that leaves, or after a stop when the plan is too short for that. Returns the tick count.
     * {@code ahead} carries the budget for the first plan from one leg to the next (0: stop first). When
     * {@code path} isn't null, every played tick adds the feet position to it.
     */
    static int playTo(World w, int[] mb, PlayerSim replay, Goal target, PlanSettings s, boolean trace, int t,
                      java.io.PrintStream out, long[] ahead, List<double[]> path, java.util.function.BooleanSupplier cancelled) {
        return playTo(w, mb, replay, target, s, trace, t, out, ahead, path, cancelled, null);
    }

    /** {@link #playTo} that also adds every tick and plan to {@code rec}, when it isn't null. */
    static int playTo(World w, int[] mb, PlayerSim replay, Goal target, PlanSettings s, boolean trace, int t,
                      java.io.PrintStream out, long[] ahead, List<double[]> path, java.util.function.BooleanSupplier cancelled,
                      PlanView rec) {
        // like the driver: look again after "no progress", banning the guide step it got stuck on
        DeadEnds dead = new DeadEnds();
        s = s.copy();
        s.deadEnds = dead.banned();
        s.guides = new GuideCache();
        long budget = ahead[0];
        for (int round = 0; round <= MAX_REPLANS && !cancelled.getAsBoolean(); round++) {
            if (budget == 0) t = settle(replay, t, rec);
            PlanSettings ps = s.copy();
            if (budget > 0) ps.timeBudgetMs = budget;
            budget = 0; // after a plan that comes back empty the driver stops, then plans with the full budget
            // like the driver: a rough map of the area ahead picks the box along the way round
            Goal.Block aim = aim(replay, target);
            ps.coarse = s.guides.coarse(w, mb, replay, target, ps.maxSafeDrop(20), PlanArea.needsCoarse(mb, replay, aim, dead.margin()));
            int[] box = s.guides.area(PlanArea.box(mb, replay, aim, dead.margin(), ps.coarse), target);
            Plan plan = new Planner(w, box, target, ps, 20).plan(replay.copy());
            int before = dead.banned().size();
            if (dead.retry(plan)) {
                String then = dead.banned().size() > before ? "banned the step " + plan.stuckOn()
                        : plan.status().noRoute() ? "looking " + dead.margin() + " blocks around" : "looking again";
                out.printf("%s, %d nodes: %s%n", plan.text(), plan.nodesExpanded(), then);
                if (rec != null) rec.plan(t, plan, then);
                continue;
            }
            out.printf("%s: %d ticks (%.1f s), %d nodes, %d ms%n", plan.text(), plan.ticks(), plan.ticks() / 20.0,
                    plan.nodesExpanded(), plan.millis());
            if (rec != null) rec.plan(t, plan, null);
            int failed = replay.failedUses;
            t = play(w, replay, plan, t, trace, out, path, rec);
            if (plan.item() != null && replay.failedUses > failed) {
                out.printf("  couldn't %s%n", plan.item());
                break;
            }
            if (plan.lever() != null || plan.item() != null) {
                // like the driver: after the lever or the item, stop and plan again
                ahead[0] = 0;
                continue;
            }
            budget = s.aheadBudget(plan.ticks());
            ahead[0] = budget;
            if (plan.complete() || plan.ticks() == 0 || target.reached(replay)) break;
            if (!replay.onGround && !replay.inWater) break; // the game would be falling or flying here
        }
        return t;
    }

    /**
     * Plays one plan on {@code replay} from tick t, as the driver does: its keys, then the lever it ends at (here wired
     * to its door) or its item act. Every tick goes into {@code path} and {@code rec} when they aren't null. Returns the
     * tick count after it.
     */
    static int play(World w, PlayerSim replay, Plan plan, int t, boolean trace, java.io.PrintStream out,
                    List<double[]> path, PlanView rec) {
        List<Inputs> keys = new ArrayList<>(plan.inputs());
        int act = keys.size();
        if (plan.item() != null) keys.addAll(plan.item().inputs());
        double[] pearl = null; // where a pearl's flight teleports you, worked out at the throw
        int failed = replay.failedUses;
        for (int k = 0; k < keys.size(); k++) {
            Inputs in = keys.get(k);
            if (k == act) {
                out.printf("  ends at %.2f %.2f %.2f, then %s%n", replay.x, replay.y, replay.z, plan.item());
                pearl = ItemAct.landing(replay, plan.item(), replay.throwSpread);
                failed = replay.failedUses;
            }
            replay.tick(in);
            t++;
            if (path != null) path.add(new double[]{replay.x, replay.y, replay.z});
            if (rec != null) rec.tick(in, replay);
            if (trace) out.printf("%4d %-40s %8.3f %8.3f %8.3f%n", t, describe(in), replay.x, replay.y, replay.z);
        }
        if (pearl != null && replay.failedUses == failed) replay.teleport(pearl[0], pearl[1], pearl[2], Pearl.DAMAGE);
        if (!plan.complete() && plan.item() == null) out.printf("  ends at %.2f %.2f %.2f%n", replay.x, replay.y, replay.z);
        if (plan.lever() != null) {
            Levers.flip(w, plan.lever());
            out.printf("  flipped the lever at %s%n", plan.lever());
        }
        return t;
    }

    /**
     * The whole route the way a goto finds it before moving, without playing it in the game: leg by leg, plans,
     * plays each plan in the physics and plans on from its end. Returns the feet position at every tick, from the
     * start; it ends short of the last goal when no way was found or {@code cancelled} turned true.
     */
    public static List<double[]> preview(World w, int[] mb, PlayerSim start, List<Goal> legs, PlanSettings s,
                                         java.util.function.BooleanSupplier cancelled) {
        return preview(w, mb, start, legs, s, cancelled, null);
    }

    /** The same, and the keys of every tick after the first point into {@code inputs} (null: not wanted). */
    public static List<double[]> preview(World w, int[] mb, PlayerSim start, List<Goal> legs, PlanSettings s,
                                         java.util.function.BooleanSupplier cancelled, List<Inputs> inputs) {
        return preview(w, mb, start, legs, s, cancelled, inputs, null);
    }

    /**
     * The same, and into {@code legEnds} (null: not wanted) the index of the path point where each leg that is
     * reached ends, for the split times.
     */
    public static List<double[]> preview(World w, int[] mb, PlayerSim start, List<Goal> legs, PlanSettings s,
                                         java.util.function.BooleanSupplier cancelled, List<Inputs> inputs,
                                         List<Integer> legEnds) {
        PlayerSim at = start.copy();
        settle(at, 0); // the driver waits until the player stands still before its first plan
        List<double[]> path = new ArrayList<>();
        path.add(new double[]{at.x, at.y, at.z});
        for (Goal g : legs) {
            PlanSettings ls = s.copy();
            ls.stopAtGoal = s.stopAtGoal && g == legs.get(legs.size() - 1); // a checkpoint: run on
            ls.useLevers = false; // a route found without moving flips no lever: an iron door stays a wall
            // nor eats, drinks or throws: a preview uses no item
            ls.eat = ls.drink = ls.windCharges = ls.riptide = ls.bucket = ls.pearls = false;
            at = wholeLeg(w, mb, at, g, ls, path, cancelled, inputs);
            if (!g.reached(at) || cancelled.getAsBoolean()) break;
            if (legEnds != null) legEnds.add(path.size() - 1);
        }
        return path;
    }

    /**
     * Replays a preview from its start with its keys and gives the positions stood on, climbed or swum, a tick each,
     * the way the game's Recorder collects them on a goto: for the route memory (Sectioner).
     */
    public static List<Sectioner.Step> previewSteps(PlayerSim start, List<Inputs> inputs) {
        PlayerSim at = start.copy();
        settle(at, 0);
        List<Sectioner.Step> out = new ArrayList<>();
        boolean airborne = false, jumped = false;
        for (Inputs in : inputs) {
            at.tick(in);
            boolean climbing = at.onClimbable() && !at.onGround;
            if (!at.onGround && !climbing && !at.inWater) {
                if (!airborne) jumped = at.vy > 0;
                airborne = true;
                continue;
            }
            Sectioner.How how = climbing ? Sectioner.How.CLIMB : at.inWater ? Sectioner.How.SWIM
                    : airborne && jumped ? Sectioner.How.JUMP : Sectioner.How.WALK;
            airborne = false;
            out.add(new Sectioner.Step((int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z), how));
        }
        return out;
    }

    /**
     * One leg of {@link #preview}, like the driver's search for the whole route: each part is planned with the full
     * budget from where the parts so far end, in the air too. A dead end (a search from there that gets nowhere)
     * throws those parts away and searches again from the leg's start, with the step it was stuck on banned; the
     * same search from the dead end itself would only find the same dead end. Adds the played ticks to path and
     * returns the player where they end.
     */
    static PlayerSim wholeLeg(World w, int[] mb, PlayerSim from, Goal target, PlanSettings s, List<double[]> path,
                              java.util.function.BooleanSupplier cancelled, List<Inputs> inputs) {
        DeadEnds dead = new DeadEnds();
        s = s.copy();
        s.deadEnds = dead.banned();
        s.guides = new GuideCache();
        int mark = path.size();
        PlayerSim at = from.copy();
        for (int round = 0, parts = 0; round <= MAX_REPLANS && parts < MAX_REPLANS && !cancelled.getAsBoolean(); round++) {
            PlanSettings ps = s.copy();
            Goal.Block aim = aim(at, target);
            ps.coarse = s.guides.coarse(w, mb, at, target, ps.maxSafeDrop(20), PlanArea.needsCoarse(mb, at, aim, dead.margin()));
            int[] box = s.guides.area(PlanArea.box(mb, at, aim, dead.margin(), ps.coarse), target);
            Plan plan = new Planner(w, box, target, ps, 20).plan(at.copy());
            if (dead.retry(plan)) {
                if (path.size() > mark) { // back to the leg's start
                    if (inputs != null) inputs.subList(inputs.size() - (path.size() - mark), inputs.size()).clear();
                    path.subList(mark, path.size()).clear();
                    at = from.copy();
                    parts = 0;
                }
                continue;
            }
            for (Inputs in : plan.inputs()) {
                at.tick(in);
                path.add(new double[]{at.x, at.y, at.z});
                if (inputs != null) inputs.add(in);
            }
            parts++;
            if (plan.complete() || plan.ticks() == 0 || target.reached(at)) break;
        }
        return at;
    }

    /** The driver lets go of the keys and waits (up to 20 ticks) until the player stands still. */
    /** Lets go of every key until the player stands still (at most 20 ticks), as the driver waits before its first plan. */
    public static int settle(PlayerSim replay, int t) {
        return settle(replay, t, null);
    }

    static int settle(PlayerSim replay, int t, PlanView rec) {
        for (int k = 0; k < 20 && !(replay.onGround && Math.hypot(replay.vx, replay.vz) < 0.003); k++) {
            Inputs in = Inputs.none(replay.yaw);
            replay.tick(in);
            t++;
            if (rec != null) rec.tick(in, replay);
        }
        return t;
    }

    /**
     * The whole run (checkpoints, replans) {@code n} times from slightly different start spots, on several threads;
     * prints and logs the success rate.
     */
    static void trials(MapFile map, int[] mb, String mapName, double[] start, List<Goal> via, Goal g, PlanSettings s, int n, String name)
            throws InterruptedException {
        ThreadLocal<World> worlds = ThreadLocal.withInitial(map::toWorld); // the world caches shapes: one per thread
        List<double[]> starts = Trials.starts(map.toWorld(), start, n, name.hashCode());
        int threads = Math.max(1, Math.min(n, Runtime.getRuntime().availableProcessors() / 2));
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.io.PrintStream quiet = new java.io.PrintStream(java.io.OutputStream.nullOutputStream());
        java.util.concurrent.atomic.AtomicInteger made = new java.util.concurrent.atomic.AtomicInteger();
        // warm-up, not counted: the first searches run before Java has compiled the planner and get far fewer nodes
        System.out.printf("%s: warming up...%n", name);
        warmUp(map.toWorld(), mb, starts.get(0), g, s);
        System.out.printf("%s: %d attempts on %d threads...%n", name, n, threads);
        for (double[] st : starts) {
            pool.submit(() -> {
                // the pool keeps what a task throws in a future nobody reads: catch it here, so it shows as a miss
                try {
                    World w = worlds.get();
                    PlayerSim replay = new PlayerSim(w, st[0], st[1], st[2], (float) st[3]);
                    int t = 0;
                    long[] ahead = {0};
                    List<Goal> route = new ArrayList<>(via);
                    route.add(g);
                    StringBuilder splits = new StringBuilder();
                    for (Goal target : route) {
                        PlanSettings ls = s.copy();
                        ls.stopAtGoal = s.stopAtGoal && target == g; // a checkpoint: run on
                        t = playTo(w, mb, replay, target, ls, false, t, quiet, ahead, null, () -> false);
                        if (!target.reached(replay)) break;
                        if (target != g) splits.append(splits.length() == 0 ? " (checkpoints at tick " : ", ").append(t);
                    }
                    if (splits.length() > 0) splits.append(")");
                    boolean ok = g.reached(replay);
                    if (ok) made.incrementAndGet();
                    synchronized (System.out) {
                        System.out.printf(java.util.Locale.ROOT, "  from %.2f %.2f %.2f: %s after %d ticks%s, ends at %.2f %.2f %.2f%n",
                                st[0], st[1], st[2], ok ? "made" : "missed", t, splits, replay.x, replay.y, replay.z);
                    }
                } catch (RuntimeException | Error e) {
                    synchronized (System.out) {
                        System.out.printf(java.util.Locale.ROOT, "  from %.2f %.2f %.2f: missed, the attempt threw%n", st[0], st[1], st[2]);
                        e.printStackTrace(System.out);
                    }
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(1, java.util.concurrent.TimeUnit.DAYS);
        String opts = (s.ignoreFallDamage ? ", fall damage ignored" : "") + (via.isEmpty() ? "" : ", " + via.size() + " checkpoint(s)");
        Trials.report(String.format(java.util.Locale.ROOT, "%s, budget %d ms%s", mapName, s.timeBudgetMs, opts),
                List.of(new Trials.Row(name, n, made.get())));
    }

    /** Same as the driver (Driver.MAX_REPLANS). */
    static final int MAX_REPLANS = 40;

    /** The box around player and goal that the in-game driver plans in, clipped to the export. */
    static int[] area(int[] mb, PlayerSim p, Goal g) {
        return area(mb, p, g, PlanSettings.AREA_MARGIN);
    }

    static int[] area(int[] mb, PlayerSim p, Goal g, int m) {
        // the same box as the driver's: around player and goal, at most RADIUS from the player (see PlanSettings.boxLo)
        return PlanArea.around(mb, p, aim(p, g), m);
    }

    /** The block that stands in for goal g seen from p (Goal.nearest): what the box and the rough map are made around. */
    static Goal.Block aim(PlayerSim p, Goal g) {
        return g.nearest(p.world, p.bx(), p.by(), p.bz());
    }

    public static String describe(Inputs in) {
        StringBuilder sb = new StringBuilder(String.format("yaw %6.1f", in.yaw()));
        if (in.forward()) sb.append(" fwd");
        if (in.back()) sb.append(" back");
        if (in.left()) sb.append(" left");
        if (in.right()) sb.append(" right");
        if (in.sprint()) sb.append(" sprint");
        if (in.jump()) sb.append(" jump");
        if (in.sneak()) sb.append(" sneak");
        if (in.useItem()) sb.append(" use");
        if (in.itemTick()) sb.append(" slot ").append(in.slot());
        if (!Float.isNaN(in.pitch())) sb.append(String.format(java.util.Locale.ROOT, " pitch %.0f", in.pitch()));
        return sb.toString();
    }
}
