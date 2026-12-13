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
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Finds routes and shows them (#path): snapshots the world and plays every plan in the physics on a worker thread.
 */
final class Driver {
    static final int RADIUS = PlanSettings.RADIUS;

    final PlanSettings settings = new PlanSettings();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MinePather planner");
        t.setDaemon(true);
        return t;
    });


    private Goal goal;
    /** Checkpoints the player set; a goto visits them in order before its goal. Kept for the next goto. */
    final java.util.List<Goal> checkpoints = new java.util.ArrayList<>();
    /** What is left of the current goto after {@link #goal}. */
    private final java.util.ArrayDeque<Goal> route = new java.util.ArrayDeque<>();
    private int clock;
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
    /** The world the goto or the shown path belongs to; null when there is neither, so no old world is held. */
    private Object inLevel;

    boolean active() {
        return goal != null;
    }

    boolean previewRunning() {
        return previewing != null;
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
            for (Section s : m.applied(new Section.Pos(g.x(), g.y(), g.z()))) if (!out.contains(s)) out.add(s);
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

    /**
     * Finds the route to g (through the checkpoints) the way a goto would run it, by playing every plan in the
     * physics instead of the game, and draws it. The player doesn't move.
     */
    void preview(Goal g, Messages.Source from) {
        this.from = from;
        Messages.clear();
        stopQuietly();
        clearPath();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        java.util.List<Goal> legs = new java.util.ArrayList<>(checkpoints);
        legs.add(g);
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p);
        int[] box = io.github.svgbml.minepather.core.plan.PlanArea.preview(px, py, pz, legs);
        if (box == null) {
            fail("too far for #path: it looks at most " + io.github.svgbml.minepather.core.plan.PlanArea.PREVIEW_REACH
                    + " blocks from you" + (checkpoints.isEmpty() ? "" : ", checkpoints included"));
            return;
        }
        for (Goal l : legs)
            if (!Compat.loaded(mc.level, l.x() >> 4, l.z() >> 4)) {
                fail("can't find a path to " + l + ": its chunk isn't loaded");
                return;
            }
        int k = io.github.svgbml.minepather.core.plan.PlanArea.PREVIEW_SKIN;
        Snapshot snap = new Snapshot(mc.level, box[0] - k, box[1], box[2] - k, box[3] + k, box[4], box[5] + k, null, java.util.Set.of(), true);
        wallsFor(mc.level);
        barriers.apply(snap.world);
        int[] mb = {box[0], Math.max(box[1], snap.bounds[1]), box[2], box[3], snap.bounds[4], box[5]};
        PlayerSim start = PlayerState.toSim(snap, p);
        PlanSettings s = settings.copy();
        s.memory = Memory.current();
        s.barriers = barriers;
        java.util.concurrent.atomic.AtomicBoolean cancelled = previewStop;
        inLevel = mc.level;
        shownGoals = legs;
        title = "path to " + g;
        java.util.List<Inputs> keys = new java.util.ArrayList<>();
        previewKeys = keys;
        java.util.List<Section> sections = new java.util.ArrayList<>();
        previewSections = sections;
        previewing = CompletableFuture.supplyAsync(() -> {
            java.util.List<double[]> path = io.github.svgbml.minepather.core.lab.Lab.preview(snap.world, mb, start, legs, s, cancelled::get, keys);
            if (!cancelled.get()) sections.addAll(new io.github.svgbml.minepather.core.memory.Sectioner(snap.world).sections(
                    io.github.svgbml.minepather.core.lab.Lab.previewSteps(start, keys), java.time.LocalDate.now()));
            return path;
        }, worker);
        say("finding a path to " + g + (checkpoints.isEmpty() ? "" : " via " + checkpoints.size() + " checkpoint(s)") + ", without walking it");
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
        Goal g = shownGoals.get(shownGoals.size() - 1);
        double[] end = path.get(path.size() - 1);
        boolean made = (int) Math.floor(end[0]) == g.x() && (int) Math.floor(end[1]) == g.y() && (int) Math.floor(end[2]) == g.z();
        String time = String.format(java.util.Locale.ROOT, "%.1f s", (path.size() - 1) / 20.0);
        if (made && Memory.current() != null) Memory.current().addShown(previewSections); // so the #goto after it plans along it
        if (made) {
            say("path to " + g + " found: " + time + " of running. #path clear hides it" + usedTag());
            toast("Path found", time + " of running to " + g);
        } else {
            fail("no whole path to " + g + "; the line shows how far it got (" + time + ")");
            toast("No whole path", "Shown as far as it got");
        }
    }

    private String usedTag() {
        return usedMemory() ? " · used memory" : "";
    }

    /** Hides the shown path and stops its search; a goto runs on (#path clear). */
    void clearPath() {
        previewStop.set(true);
        previewStop = new java.util.concurrent.atomic.AtomicBoolean();
        previewing = null;
        shownPath = null;
        shownKeys = null;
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

    void clearWalls() {
        barriers = new io.github.svgbml.minepather.core.plan.Barriers();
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
        for (Goal g : goals) keep.add(new double[]{g.x() + 0.5, g.y(), g.z() + 0.5});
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

    /** A run message: in chat and on screen for a typed command, on screen only for a key (see Messages). */
    private void say(String msg) {
        Messages.say(from, msg, false);
    }

    private void fail(String msg) {
        Messages.say(from, msg, true);
    }
}
