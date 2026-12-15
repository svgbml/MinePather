package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Finds routes and shows them (#path): snapshots the world and plays every plan in the physics on a worker thread.
 */
final class Driver {
    static final int RADIUS = PlanSettings.RADIUS;

    final PlanSettings settings = new PlanSettings();
    {
        // cores the search simulates a node's moves on (not a player setting). Its helpers spin while they wait for
        // the next node's moves, so a computer with few cores, where the game's render, network and chunk threads want
        // them too, gets fewer: under load a crew that waits on a helper the system put aside is slower than one thread
        // (4 logical cores: 1, 6: 2, 8 or more: 3)
        int cores = Runtime.getRuntime().availableProcessors();
        settings.threads = Integer.getInteger("minepather.threads", Math.max(1, Math.min(3, cores / 2 - 1)));
    }
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MinePather planner");
        t.setDaemon(true);
        return t;
    });


    private Goal goal;
    /** Checkpoints the player set; a goto visits them in order before its goal. Kept for the next goto. */
    final java.util.List<Goal.Block> checkpoints = new java.util.ArrayList<>();
    /** What is left of the current goto after {@link #goal}. */
    private final java.util.ArrayDeque<Goal> route = new java.util.ArrayDeque<>();
    private int clock;
    /** Where the last goto or #path began (x, y, z, yaw) and its goals, for #report; null before the first. */
    record ReportStart(double[] start, java.util.List<Goal> goals) {}

    private ReportStart reportStart;
    /** The last plans taken over (at most {@link #REPORT_PLANS}), oldest first, for #report. */
    private final java.util.ArrayDeque<io.github.svgbml.minepather.core.io.ReportFile.PlanLine> lastPlans = new java.util.ArrayDeque<>();
    static final int REPORT_PLANS = 5;

    ReportStart reportStart() {
        return reportStart;
    }

    java.util.List<io.github.svgbml.minepather.core.io.ReportFile.PlanLine> lastPlans() {
        return java.util.List.copyOf(lastPlans);
    }

    /** A goto or #path begins here, for the goals given: what #report saves. */
    private void noteStart(LocalPlayer p, java.util.List<Goal> goals) {
        reportStart = new ReportStart(new double[]{p.getX(), p.getY(), p.getZ(), Compat.yaw(p)}, java.util.List.copyOf(goals));
        lastPlans.clear();
    }

    private Plan plan;
    private int index;

    /** What the HUD shows: "going to 1 2 3" or the course name, and how many legs this run has. */
    private String title = "";
    private int legsTotal;
    /** How the current goto or #path was started, which says where its messages go (see Messages). */
    private Messages.Source from = Messages.Source.COMMAND;

    /** Show-path-only mode (#path): the search for the whole route, then the route it found, drawn and not walked. */
    private CompletableFuture<java.util.List<double[]>> previewing;
    private java.util.concurrent.atomic.AtomicBoolean previewStop = new java.util.concurrent.atomic.AtomicBoolean();
    private java.util.List<double[]> shownPath;
    /** The keys of the shown path, one a step (from point i to i + 1), for the coach; and those of the search. */
    private java.util.List<Inputs> shownKeys, previewKeys;
    /** The sections of the route the search found, for the route memory once it reaches the goal (see addShown). */
    private java.util.List<Section> previewSections;
    private java.util.List<Goal> shownGoals = java.util.List.of();
    /**
     * The index of the shown path's point where each leg reached ends (for split times), the search's list for it,
     * and whether the shown path reaches its goal.
     */
    private java.util.List<Integer> shownLegEnds = java.util.List.of(), previewLegEnds;
    private boolean shownWhole;
    /**
     * What #walk and #export route need of the shown path: where #path started, the world it searched, and the box it
     * searched in.
     */
    private PlayerSim previewStart;
    private World previewWorld;
    private int[] previewBox;
    /** The world the goto or the shown path belongs to; null when there is neither, so no old world is held. */
    private Object inLevel;

    boolean active() {
        return goal != null;
    }

    boolean previewRunning() {
        return previewing != null;
    }

    /** A path #path found is shown, and its search is done: #walk can walk it. */
    boolean hasShownPath() {
        return shownPath != null && previewStart != null && previewing == null;
    }

    /** Walking, searching for a path to show, or showing one: something #stop ends. */
    boolean busy() {
        return goal != null || previewing != null || shownPath != null;
    }

    /** The line to draw: the shown path, else the plan being played. Null when there is none. */
    java.util.List<double[]> pathToDraw() {
        if (shownPath != null) return shownPath;
        return plan == null ? null : plan.predicted();
    }

    /** The path #path found, drawn and not walked, or null. */
    java.util.List<double[]> shownPath() {
        return shownPath;
    }

    java.util.List<Inputs> shownKeys() {
        return shownKeys;
    }

    /** Where each leg of the shown path ends (point indices), for the legs it reaches. */
    java.util.List<Integer> shownLegEnds() {
        return shownLegEnds;
    }

    /** Whether the shown path reaches its goal. */
    boolean shownWhole() {
        return shownWhole;
    }

    /** The first point of {@link #pathToDraw} still ahead of the player. */
    int pathFrom() {
        return shownPath != null || plan == null ? 0 : Math.max(0, index - 1);
    }

    /** Checkpoints still to come and the goal, last; drawn as boxes. */
    java.util.List<Goal> goalsToDraw() {
        if (goal == null) return shownGoals;
        java.util.List<Goal> l = new java.util.ArrayList<>();
        l.add(goal);
        l.addAll(route);
        return l;
    }

    String title() {
        return title;
    }

    /** The remembered sections that applied when the goals to draw were planned for; drawn as a faint line. */
    java.util.List<Section> memoryToDraw() {
        io.github.svgbml.minepather.core.memory.RouteMemory m = Memory.current();
        if (m == null) return java.util.List.of();
        java.util.List<Section> out = new java.util.ArrayList<>();
        for (Goal g : goalsToDraw())
            if (g instanceof Goal.Block b)
                for (Section s : m.applied(new Section.Pos(b.x(), b.y(), b.z()))) if (!out.contains(s)) out.add(s);
        return out;
    }

    /**
     * The remembered sections the drawn path stands on (two or more of its blocks; the route's own after a #path),
     * for #share; empty without a path.
     */
    java.util.List<Section> shareSections() {
        java.util.List<double[]> path = pathToDraw();
        io.github.svgbml.minepather.core.memory.RouteMemory m = Memory.current();
        if (path == null || m == null) return java.util.List.of();
        java.util.List<Section> out = new java.util.ArrayList<>();
        for (Section s : m.sections())
            if (io.github.svgbml.minepather.core.memory.RouteMemory.follows(path, java.util.List.of(s))) out.add(s);
        return out;
    }

    private java.util.List<double[]> usedPath;
    private boolean used;

    /** Whether the line drawn (the plan being played or the shown path) leans on a remembered section. */
    boolean usedMemory() {
        java.util.List<double[]> path = pathToDraw();
        if (path == null) return false;
        if (path != usedPath) {
            usedPath = path;
            used = io.github.svgbml.minepather.core.memory.RouteMemory.follows(path, memoryToDraw());
        }
        return used;
    }

    /** 1-based number of the leg being walked now. */
    int leg() {
        return legsTotal - route.size();
    }

    int legs() {
        return legsTotal;
    }

    Goal target() {
        return goal;
    }

    /** True while there is no plan to play: the player stands still and waits for one. */
    boolean waiting() {
        return plan == null;
    }


    double seconds() {
        return clock / 20.0;
    }



    void stop(String why) {
        stop(why, false);
    }

    /** With failed, the message shows in red and stays longer. */
    private void stop(String why, boolean failed) {
        if (busy()) Messages.say(from, why, failed);
        clearPath();
        stopQuietly();
    }

    /** The most blocks across a run #export route writes. */
    static final int EXPORT_ACROSS = 256;

    /** A run for the plan viewer: its ticks, the blocks round it, its goals and how it ended; or why there is none. */
    record RouteRun(io.github.svgbml.minepather.core.lab.PlanView view, World world, java.util.List<Goal> legs, boolean reached,
                    String end, String why) {
        static RouteRun none(String why) {
            return new RouteRun(null, null, java.util.List.of(), false, "", why);
        }
    }

    /**
     * #export route, on the game thread: the shown path (its keys replayed from where #path started, in the world it
     * searched), else (MinePather+) the last goto as it was played, with the blocks round it copied now.
     */
    RouteRun routeRun(Minecraft mc) {
        if (shownPath != null && previewStart != null && shownKeys != null && previewing == null) {
            var v = io.github.svgbml.minepather.core.lab.PlanView.replay(previewStart, shownKeys, shownLegEnds);
            if (tooWide(v.bounds())) return RouteRun.none("the path is more than " + EXPORT_ACROSS + " blocks across");
            return new RouteRun(v, previewWorld, shownGoals, shownWhole, (shownWhole ? "shown path, " : "shown path, not to the goal, ")
                    + String.format(java.util.Locale.ROOT, "%.1f s", (shownPath.size() - 1) / 20.0), null);
        }
        return RouteRun.none("nothing to export: show a path with #path first");
    }

    private static boolean tooWide(double[] b) {
        return b != null && (b[3] - b[0] > EXPORT_ACROSS || b[5] - b[2] > EXPORT_ACROSS);
    }

    /** What a #path (or #deepplan) searches: the legs, the world and box, where the player starts, the settings. */
    private record PreviewJob(java.util.List<Goal> legs, World world, int[] mb, PlayerSim start, PlanSettings s) {
        /** The sections of the route these keys run, for the route memory and the rest spots. */
        java.util.List<Section> sections(java.util.List<Inputs> keys) {
            return new io.github.svgbml.minepather.core.memory.Sectioner(world).sections(
                    io.github.svgbml.minepather.core.lab.Lab.previewSteps(start, keys), java.time.LocalDate.now());
        }
    }

    /**
     * Ends what runs and is shown, then makes the world and start a #path to g searches from (through the
     * checkpoints), and notes it as the shown route's (goals, title, and what walking it needs). Null, with
     * the reason in chat, when it can't.
     */
    private PreviewJob previewJob(Goal g, Messages.Source from) {
        if (gliding(from)) return null;
        this.from = from;
        Messages.clear();
        stopQuietly();
        clearPath();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return null;
        java.util.List<Goal> legs = new java.util.ArrayList<>(checkpoints);
        legs.add(g);
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p);
        // a goal other than a block by the block that stands in for it, seen from where the leg before ends
        World sky = Snapshot.sky(mc.level);
        java.util.List<Goal.Block> aims = new java.util.ArrayList<>();
        Goal.Block from0 = new Goal.Block(px, py, pz);
        for (Goal l : legs) aims.add(from0 = l.nearest(sky, from0.x(), from0.y(), from0.z()));
        int[] box = io.github.svgbml.minepather.core.plan.PlanArea.preview(px, py, pz, aims);
        if (box == null) {
            fail("too far for #path: it looks at most " + io.github.svgbml.minepather.core.plan.PlanArea.PREVIEW_REACH
                    + " blocks from you" + (checkpoints.isEmpty() ? "" : ", checkpoints included"));
            return null;
        }
        // a course pack loaded here: the search never looks outside its area, so it can't take a shortcut round the map
        if (Courses.outside(mc, px, py, pz)) {
            fail("you're outside the course's area (#course unload)");
            return null;
        }
        for (Goal.Block a : aims)
            if (Courses.outside(mc, a.x(), a.y(), a.z())) {
                fail("the goal is outside the course's area (#course unload)");
                return null;
            }
        box = Courses.clip(box);
        for (int i = 0; i < legs.size(); i++)
            if (!Compat.loaded(mc.level, aims.get(i).x() >> 4, aims.get(i).z() >> 4)) {
                fail("can't find a path to " + legs.get(i) + ": its chunk isn't loaded");
                return null;
            }
        int k = io.github.svgbml.minepather.core.plan.PlanArea.PREVIEW_SKIN;
        // the world as a goto sees it (doors as the door toggles say, the block under each goal as it is, the walls
        // learned here), or #path finds no way where #goto walks one
        java.util.Set<Long> under = new java.util.HashSet<>();
        for (Goal l : legs) if (l instanceof Goal.Block b) under.add(BlockPos.asLong(b.x(), b.y() - 1, b.z()));
        Snapshot snap = new Snapshot(mc.level, box[0] - k, box[1], box[2] - k, box[3] + k, box[4], box[5] + k, settings,
                under, true);
        if (legs.stream().anyMatch(l -> l instanceof Goal.Surface)) snap.withSurface(mc.level);
        wallsFor(mc.level);
        barriers.apply(snap.world);
        int[] mb = {box[0], Math.max(box[1], snap.bounds[1]), box[2], box[3], snap.bounds[4], box[5]};
        PlayerSim start = PlayerState.toSim(snap, p);
        PlanSettings s = settings.copy();
        s.mobs = java.util.List.copyOf(snap.mobs); // copied on the game thread, never changed after
        s.memory = Memory.current();
        s.barriers = barriers;
        noteStart(p, legs);
        inLevel = mc.level;
        shownGoals = legs;
        title = "path to " + g;
        previewStart = start;
        previewWorld = snap.world;
        previewBox = mb;
        return new PreviewJob(legs, snap.world, mb, start, s);
    }

    /**
     * Finds the route to g (through the checkpoints) the way a goto would run it, by playing every plan in the
     * physics instead of the game, and draws it. The player doesn't move.
     */
    void preview(Goal g, Messages.Source from) {
        PreviewJob job = previewJob(g, from);
        if (job == null) return;
        java.util.concurrent.atomic.AtomicBoolean cancelled = previewStop;
        java.util.List<Inputs> keys = new java.util.ArrayList<>();
        previewKeys = keys;
        java.util.List<Integer> legEnds = new java.util.ArrayList<>();
        previewLegEnds = legEnds;
        java.util.List<Section> sections = new java.util.ArrayList<>();
        previewSections = sections;
        previewing = CompletableFuture.supplyAsync(() -> {
            java.util.List<double[]> path = io.github.svgbml.minepather.core.lab.Lab.preview(job.world(), job.mb(), job.start(), job.legs(),
                    job.s(), cancelled::get, keys, legEnds);
            if (!cancelled.get()) sections.addAll(job.sections(keys));
            return path;
        }, worker);
        say("finding a path to " + g + (checkpoints.isEmpty() ? "" : " via " + checkpoints.size() + " checkpoint(s)") + ", without walking it");
    }

    /** #deepplan's thread: minutes of searching on the worker would hold up every #path and goto behind it. */
    private final ExecutorService deepWorker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MinePather deep plan");
        t.setDaemon(true);
        return t;
    });
    /** #deepplan stop for the deep plan running (it keeps its best route shown); null when none runs. */
    private java.util.concurrent.atomic.AtomicBoolean deepStop;

    /**
     * #deepplan: minutes on one route to g (through the checkpoints), as #path finds one: four whole searches at
     * difficulty 10, weight 3 to 1.2 (core DeepPlan), on a thread of its own. Each better route replaces the shown
     * one as it comes. A new #path, #path clear, #stop, or a goto ends it (they clear the shown path), and so
     * does #deepplan stop, which keeps the route.
     */
    void deepPlan(Goal g, int minutes, Messages.Source from) {
        PreviewJob job = previewJob(g, from);
        if (job == null) return;
        java.util.concurrent.atomic.AtomicBoolean shown = previewStop, stopped = new java.util.concurrent.atomic.AtomicBoolean();
        deepStop = stopped;
        title = "deep plan to " + g;
        long total = minutes * 60_000L, t0 = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        var run = io.github.svgbml.minepather.core.lab.DeepPlan.previews(job.world(), job.mb(), job.start(), job.legs(), job.s());
        int weights = io.github.svgbml.minepather.core.lab.DeepPlan.WEIGHTS.length;
        deepWorker.execute(() -> {
            int[] done = {0};
            io.github.svgbml.minepather.core.lab.DeepPlan.Result best;
            try {
                best = io.github.svgbml.minepather.core.lab.DeepPlan.best((w, ms, cut) -> {
                    var r = run.run(w, ms, cut);
                    done[0]++;
                    return r;
                }, total, () -> shown.get() || stopped.get(), r -> {
                    java.util.List<Section> sections = job.sections(r.keys());
                    long left = Math.max(0, total - (System.nanoTime() - t0) / 1_000_000L);
                    int more = weights - done[0];
                    mc.execute(() -> deepFound(shown, r, sections, more, left));
                });
            } catch (RuntimeException e) {
                mc.execute(() -> {
                    if (deepStop == stopped) deepStop = null;
                    if (!shown.get()) fail("deep plan failed: " + e.getMessage());
                });
                return;
            }
            mc.execute(() -> deepDone(shown, stopped, best, g));
        });
        say("deep plan to " + g + (checkpoints.isEmpty() ? "" : " via " + checkpoints.size() + " checkpoint(s)") + ": " + minutes
                + " min, four searches at difficulty 10; each better route replaces the shown one. #deepplan stop ends it");
    }

    /** A better route from the deep plan: shown the way previewDone shows one, unless the shown path was cleared since. */
    private void deepFound(java.util.concurrent.atomic.AtomicBoolean shown, io.github.svgbml.minepather.core.lab.DeepPlan.Result r,
                           java.util.List<Section> sections, int more, long msLeft) {
        if (shown.get()) return;
        shownPath = r.path();
        shownKeys = r.keys();
        shownLegEnds = java.util.List.copyOf(r.legEnds());
        shownWhole = r.made();
        previewSections = sections;
        long sec = (msLeft + 999) / 1000;
        say(String.format(java.util.Locale.ROOT, "deep plan: weight %s found %.1f s%s (best so far; %s, %d:%02d left)",
                weightText(r.weight()), r.ticks() / 20.0, r.made() ? "" : " of the way, not to the goal",
                more == 0 ? "no more weights" : more + (more == 1 ? " more weight" : " more weights"), sec / 60, sec % 60));
    }

    private static String weightText(double w) {
        return w == Math.rint(w) ? String.valueOf((int) w) : String.valueOf(w);
    }

    /** The deep plan ended: by its time, its last weight, or #deepplan stop; the route it keeps goes into the route memory. */
    private void deepDone(java.util.concurrent.atomic.AtomicBoolean shown, java.util.concurrent.atomic.AtomicBoolean stopped,
                          io.github.svgbml.minepather.core.lab.DeepPlan.Result best, Goal g) {
        if (deepStop == stopped) deepStop = null;
        Memory.save(); // the searches may have dropped stale sections
        if (shown.get()) return; // the shown path was cleared: a #path, #stop or goto took over
        if (best == null) {
            fail("deep plan " + (stopped.get() ? "stopped" : "ended") + " before it found a route to " + g);
            return;
        }
        String time = String.format(java.util.Locale.ROOT, "%.1f s", best.ticks() / 20.0);
        String how = (stopped.get() ? "deep plan stopped: " : "deep plan done: ") + "the best is weight " + weightText(best.weight());
        if (!best.made()) {
            fail(how + ", " + time + " of the way; no whole route to " + g);
            return;
        }
        if (Memory.current() != null) Memory.current().addShown(previewSections); // so the #goto after it plans along it
        say(how + ", " + time + " of running to " + g + ". #path clear hides it");
        toast("Deep plan done", time + " of running to " + g);
        offerRestSpots(best.ticks(), g);
    }

    /** #deepplan stop: ends the deep plan running and keeps its best route shown. False when none runs. */
    boolean stopDeepPlan() {
        if (deepStop == null) return false;
        deepStop.set(true);
        return true;
    }

    /** Takes the preview's result once the worker has it. */
    private void previewDone() {
        java.util.List<double[]> path;
        try {
            path = previewing.join();
        } catch (RuntimeException e) {
            fail("path search failed: " + e.getMessage());
            clearPath();
            return;
        }
        previewing = null;
        Memory.save(); // the search may have dropped stale sections
        shownPath = path;
        shownKeys = previewKeys;
        shownLegEnds = java.util.List.copyOf(previewLegEnds);
        Goal g = shownGoals.get(shownGoals.size() - 1);
        double[] end = path.get(path.size() - 1);
        var lvl = Minecraft.getInstance().level;
        boolean made = g.contains(lvl == null ? new World() : Snapshot.sky(lvl), (int) Math.floor(end[0]), (int) Math.floor(end[1]),
                (int) Math.floor(end[2]));
        String time = String.format(java.util.Locale.ROOT, "%.1f s", (path.size() - 1) / 20.0);
        shownWhole = made;
        if (made && Memory.current() != null) Memory.current().addShown(previewSections); // so the #goto after it plans along it
        if (made) {
            say("path to " + g + " found: " + time + " of running. #path clear hides it" + usedTag());
            toast("Path found", time + " of running to " + g);
            offerRestSpots(path.size() - 1, g); // after the found line: a long route's rest spots, with [add]
        } else {
            fail("no whole path to " + g + "; the line shows how far it got (" + time + ")");
            toast("No whole path", "Shown as far as it got");
        }
    }

    /** The rest spots of the last long #path, offered as checkpoints (#checkpoint suggested); empty when none. */
    java.util.List<Goal.Block> suggested = java.util.List.of();

    /** After a #path of 30 s or more: its rest spots (core Suggest) in one chat line, with one [add]. */
    private void offerRestSpots(int ticks, Goal g) {
        suggested = io.github.svgbml.minepather.core.view.Suggest.checkpoints(previewSections == null ? java.util.List.of() : previewSections,
                ticks, checkpoints, g);
        LocalPlayer p = Minecraft.getInstance().player;
        if (suggested.isEmpty() || p == null) return;
        StringBuilder b = new StringBuilder("[MinePather] this route has " + suggested.size() + (suggested.size() == 1 ? " rest spot: " : " rest spots: "));
        for (int i = 0; i < suggested.size(); i++) {
            if (i == SHOWN_SPOTS) {
                b.append("… ");
                break;
            }
            Goal.Block c = suggested.get(i);
            b.append(c.x()).append(' ').append(c.y()).append(' ').append(c.z()).append(i == suggested.size() - 1 ? " " : ", ");
        }
        p.displayClientMessage(Compat.text(b.toString()).append(Compat.runOnClick(Compat.text("[add]"), "/pk checkpoint suggested")), false);
    }

    /** How many rest spots the offer names; the rest are only "…". */
    static final int SHOWN_SPOTS = 6;

    private String usedTag() {
        return usedMemory() ? " · used memory" : "";
    }

    // ---- side paths (#measure, #compare): previews beside the shown path, in colours of their own; the coach
    // and #share don't use them

    /**
     * A side path: the feet at every tick, its colour, the label drawn at its end (empty: none), and a colour for each
     * step (step i from point i - 1 to i; null: all in its colour), as #canjump draws a jump by its hardness.
     */
    record Side(java.util.List<double[]> path, float[] colour, String label, float[][] steps) {
        Side(java.util.List<double[]> path, float[] colour, String label) {
            this(path, colour, label, null);
        }
    }

    private java.util.List<Side> sides = java.util.List.of();
    private java.util.concurrent.atomic.AtomicBoolean sideStop = new java.util.concurrent.atomic.AtomicBoolean();
    /** When the side paths shown for a while go (System.currentTimeMillis); 0: they stay. */
    private long sidesUntil;

    java.util.List<Side> sides() {
        if (sidesUntil != 0 && System.currentTimeMillis() > sidesUntil) {
            sides = java.util.List.of();
            sidesUntil = 0;
        }
        return sides;
    }

    /** Shows these side paths (in place of the ones shown). */
    void showSides(java.util.List<Side> s) {
        sides = java.util.List.copyOf(s);
        sidesUntil = 0;
    }

    /** Shows these side paths for {@code seconds} (#canjump's jump). */
    void showSidesFor(java.util.List<Side> s, int seconds) {
        clearSides();
        sides = java.util.List.copyOf(s);
        sidesUntil = System.currentTimeMillis() + seconds * 1000L;
    }

    /** Hides the side paths and stops their search (#path clear, #stop, #measure clear, #compare clear). */
    void clearSides() {
        sideStop.set(true);
        sideStop = new java.util.concurrent.atomic.AtomicBoolean();
        sides = java.util.List.of();
        sidesUntil = 0;
    }

    /**
     * The world a side preview plans in, over box {x0, y0, z0, x1, y1, z1} (PlanArea.preview's): as #path's, with
     * its skin round it, doors as #doors says and the walls learned here; and the box the search may use.
     */
    record SideWorld(Snapshot snap, int[] box) {}

    SideWorld sideWorld(net.minecraft.client.multiplayer.ClientLevel level, int[] box) {
        int k = io.github.svgbml.minepather.core.plan.PlanArea.PREVIEW_SKIN;
        Snapshot snap = toolSnapshot(level, new int[]{box[0] - k, box[1], box[2] - k, box[3] + k, box[4], box[5] + k});
        int[] mb = {box[0], Math.max(box[1], snap.bounds[1]), box[2], box[3], snap.bounds[4], box[5]};
        return new SideWorld(snap, mb);
    }

    /** The settings a side preview plans with: the player's, as #path takes them. */
    PlanSettings sideSettings(Snapshot snap, LocalPlayer p) {
        PlanSettings s = settings.copy();
        s.mobs = java.util.List.copyOf(snap.mobs);
        s.memory = Memory.current();
        s.barriers = barriers;
        return s;
    }

    /**
     * Previews each leg list in w from start with its settings, one after the other on the planner's worker, and hands
     * the paths (as sides in the colours given, without labels) to {@code done} on the game thread, unless cleared
     * before.
     */
    void sidePreviews(PlayerSim start, World w, int[] box, java.util.List<java.util.List<Goal>> legs, java.util.List<PlanSettings> s,
                      java.util.List<float[]> colours, java.util.function.Consumer<java.util.List<Side>> done) {
        clearSides();
        java.util.concurrent.atomic.AtomicBoolean cancelled = sideStop;
        Minecraft mc = Minecraft.getInstance();
        var lvl = mc.level;
        CompletableFuture.runAsync(() -> {
            java.util.List<Side> out = new java.util.ArrayList<>();
            for (int i = 0; i < legs.size() && !cancelled.get(); i++)
                out.add(new Side(io.github.svgbml.minepather.core.lab.Lab.preview(w, box, start, legs.get(i), s.get(i), cancelled::get),
                        colours.get(i), ""));
            mc.execute(() -> {
                if (!cancelled.get() && mc.level == lvl) done.accept(out);
            });
        }, worker).exceptionally(e -> {
            mc.execute(() -> Messages.chat("side path search failed: " + e));
            return null;
        });
    }

    /**
     * Shows a path planned elsewhere (the school's, on a lesson's own blocks) as #path shows one: drawn, with its keys
     * for the coach and its goal. What was walked or shown before stops. {@code world}, {@code box} and {@code start}
     * are what it was planned in and from.
     */
    void show(java.util.List<double[]> path, java.util.List<Inputs> keys, Goal g, String title, World world, int[] box, PlayerSim start) {
        stopQuietly();
        clearPath();
        shownPath = path;
        shownKeys = keys;
        shownLegEnds = java.util.List.of(path.size() - 1);
        shownWhole = true;
        shownGoals = java.util.List.of(g);
        this.title = title;
        inLevel = Minecraft.getInstance().level;
        previewStart = start;
        previewWorld = world;
        previewBox = box;
    }

    /** Hides the shown path and stops its search; a goto runs on (#path clear). */
    void clearPath() {
        previewStop.set(true);
        previewStop = new java.util.concurrent.atomic.AtomicBoolean();
        previewing = null;
        shownPath = null;
        shownKeys = null;
        previewKeys = null;
        previewLegEnds = null;
        shownLegEnds = java.util.List.of();
        shownWhole = false;
        previewSections = null;
        suggested = java.util.List.of();
        previewStart = null;
        previewWorld = null;
        previewBox = null;
        shownGoals = java.util.List.of();
        if (goal == null) inLevel = null;
    }

    private void stopQuietly() {
        goal = null;
        route.clear();
        plan = null;
        if (previewing == null && shownPath == null) inLevel = null;
    }


    void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (busy() && (p == null || mc.level == null || mc.level != inLevel)) {
            // disconnected, or through a portal or to another server: what is shown or walked belongs to the old
            // world (no message without a player to show it)
            stop("stopped: world changed", true);
            return;
        }
        if (previewing != null && previewing.isDone()) previewDone();
    }

    /**
     * Columns a goto couldn't get through, or that #alternative walled off (core Barriers): walls in every copy of the
     * world planned in, #path's too.
     */
    private io.github.svgbml.minepather.core.plan.Barriers barriers = new io.github.svgbml.minepather.core.plan.Barriers();
    /** The world the walls were learned in; weak, as the walls outlive the goto but shouldn't keep an old world. */
    private java.lang.ref.WeakReference<Object> barriersLevel = new java.lang.ref.WeakReference<>(null);

    /** Walls stay for one world (same server, same dimension), for the next gotos and paths too: a new world starts without. */
    private void wallsFor(Object level) {
        if (level == barriersLevel.get()) return;
        barriers = new io.github.svgbml.minepather.core.plan.Barriers();
        barriersLevel = new java.lang.ref.WeakReference<>(level);
    }

    int walls() {
        return barriers.size();
    }

    /**
     * A copy of box for the tools (#reach, #path forward): the world as a goto here sees it, doors as #doors says and
     * the walls learned here, as #path's; every column up to its top, so a hill cut off at the box's top is no floor.
     */
    Snapshot toolSnapshot(net.minecraft.client.multiplayer.ClientLevel level, int[] b) {
        Snapshot snap = new Snapshot(level, b[0], b[1], b[2], b[3], b[4], b[5], settings, java.util.Set.of(), true);
        wallsFor(level);
        barriers.apply(snap.world);
        return snap;
    }

    void clearWalls() {
        barriers = new io.github.svgbml.minepather.core.plan.Barriers();
    }

    /**
     * #walls undo: lifts the walls of the last #alternative (core Barriers.undo), and only those. Returns how many
     * went, 0 with nothing to undo.
     */
    int undoWalls() {
        int n = barriers.undo();
        if (n == 0) return 0;
        return n;
    }

    /** How many #alternative sets of walls #walls undo can still lift. */
    int undoableWalls() {
        return barriers.undoable();
    }

    /** The walls of {@code level} (#walls show draws them), or null when they were learned in another world. */
    io.github.svgbml.minepather.core.plan.Barriers wallsOf(Object level) {
        return level != null && level == barriersLevel.get() ? barriers : null;
    }

    /**
     * #alternative: the route shown (or walked) goes where the player can't (an invisible border, a button or door they
     * can't use). Walls along the rest of it (core Barriers.avoid), and the search again, so it finds another way.
     * The walls stay, as learned ones do, until #walls clear.
     */
    void alternative(Messages.Source source) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        java.util.List<double[]> path = previewing == null ? shownPath : null;
        int from = 0;
        java.util.List<Goal> goals = shownGoals;
        boolean walking = false;
        if (path == null) {
            say("no route to find another way round: #path first");
            return;
        }
        wallsFor(mc.level);
        java.util.List<double[]> keep = new java.util.ArrayList<>();
        keep.add(new double[]{p.getX(), p.getY(), p.getZ()});
        if (from < path.size()) keep.add(path.get(from));
        World sky = Snapshot.sky(mc.level);
        for (Goal g : goals) {
            Goal.Block b = g.nearest(sky, Compat.blockX(p), Compat.blockY(p), Compat.blockZ(p));
            keep.add(new double[]{b.x() + 0.5, b.y(), b.z() + 0.5});
        }
        int n = barriers.avoid(path, from, keep);
        if (n == 0) {
            say("the route only runs near you and the goal: nothing to go round");
            return;
        }
        say("walled off " + n + " spots along the old route, looking for another way (#walls clear undoes it)");
        preview(goals.get(goals.size() - 1), source);
    }




    static void toast(String title, String msg) {
        Compat.toast(title, msg);
    }

    /**
     * True, and says so, while the player glides with an elytra: a plan made now would be a glide at a fixed pitch
     * that neither the planner nor the driver can steer, so nothing starts until they land.
     */
    private boolean gliding(Messages.Source from) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !p.isFallFlying()) return false;
        Messages.say(from, "gliding: land first", true);
        return true;
    }

    /** A run message: in chat and on screen for a typed command, on screen only for a key (see Messages). */
    private void say(String msg) {
        Messages.say(from, msg, false);
    }

    private void fail(String msg) {
        Messages.say(from, msg, true);
    }
}
