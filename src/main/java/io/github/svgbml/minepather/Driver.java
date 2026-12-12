package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Pose;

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

    /** Show-path-only mode (#path): the search for the whole route, then the route it found, drawn and not walked. */
    private CompletableFuture<java.util.List<double[]>> previewing;
    private java.util.concurrent.atomic.AtomicBoolean previewStop = new java.util.concurrent.atomic.AtomicBoolean();
    private java.util.List<double[]> shownPath;
    private java.util.List<Goal> shownGoals = java.util.List.of();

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
        if (busy()) say(why);
        clearPath();
        stopQuietly();
    }

    /**
     * Finds the route to g (through the checkpoints) the way a goto would run it, by playing every plan in the
     * physics instead of the game, and draws it. The player doesn't move.
     */
    void preview(Goal g) {
        stopQuietly();
        clearPath();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        java.util.List<Goal> legs = new java.util.ArrayList<>(checkpoints);
        legs.add(g);
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p), m = PlanSettings.AREA_MARGIN;
        int x1 = px, y1 = py, z1 = pz, x2 = px, y2 = py, z2 = pz;
        for (Goal l : legs) {
            x1 = Math.min(x1, l.x());
            y1 = Math.min(y1, l.y());
            z1 = Math.min(z1, l.z());
            x2 = Math.max(x2, l.x());
            y2 = Math.max(y2, l.y());
            z2 = Math.max(z2, l.z());
        }
        Snapshot snap = new Snapshot(mc.level, Math.max(x1 - m, px - RADIUS), Math.max(y1 - 24, py - PlanSettings.HEIGHT),
                Math.max(z1 - m, pz - RADIUS), Math.min(x2 + m, px + RADIUS), Math.min(y2 + 16, py + PlanSettings.HEIGHT),
                Math.min(z2 + m, pz + RADIUS));
        PlayerSim start = toSim(snap, p);
        PlanSettings s = settings.copy();
        java.util.concurrent.atomic.AtomicBoolean cancelled = previewStop;
        shownGoals = legs;
        title = "path to " + g;
        previewing = CompletableFuture.supplyAsync(() -> io.github.svgbml.minepather.core.lab.Lab.preview(
                snap.world, snap.bounds, start, legs, s, cancelled::get), worker);
        say("finding a path to " + g + (checkpoints.isEmpty() ? "" : " via " + checkpoints.size() + " checkpoint(s)") + ", without walking it");
    }

    /** Takes the preview's result once the worker has it. */
    private void previewDone() {
        java.util.List<double[]> path;
        try {
            path = previewing.join();
        } catch (RuntimeException e) {
            say("path search failed: " + e.getMessage());
            clearPath();
            return;
        }
        previewing = null;
        shownPath = path;
        Goal g = shownGoals.get(shownGoals.size() - 1);
        double[] end = path.get(path.size() - 1);
        boolean made = (int) Math.floor(end[0]) == g.x() && (int) Math.floor(end[1]) == g.y() && (int) Math.floor(end[2]) == g.z();
        String time = String.format(java.util.Locale.ROOT, "%.1f s", (path.size() - 1) / 20.0);
        if (made) {
            say("path to " + g + " found: " + time + " of running. #path clear hides it");
            toast("Path found", time + " of running to " + g);
        } else {
            say("no whole path to " + g + "; the line shows how far it got (" + time + ")");
            toast("No whole path", "Shown as far as it got");
        }
    }

    private void clearPath() {
        previewStop.set(true);
        previewStop = new java.util.concurrent.atomic.AtomicBoolean();
        previewing = null;
        shownPath = null;
        shownGoals = java.util.List.of();
    }

    private void stopQuietly() {
        goal = null;
        route.clear();
        plan = null;
    }


    void tick(Minecraft mc) {
        if (previewing != null && previewing.isDone()) previewDone();
    }


    static PlayerSim toSim(Snapshot snap, LocalPlayer p) {
        PlayerSim s = new PlayerSim(snap.world, p.getX(), p.getY(), p.getZ(), Compat.yaw(p));
        s.vx = p.getDeltaMovement().x;
        s.vy = p.getDeltaMovement().y;
        s.vz = p.getDeltaMovement().z;
        s.onGround = Compat.onGround(p);
        s.sprinting = p.isSprinting();
        s.airSprint = s.sprinting; // what old versions read for air acceleration next tick
        s.fallDistance = (float) p.fallDistance;
        s.horizontalCollision = p.horizontalCollision;
        s.speed = p.getSpeed();
        s.pose = p.getPose() == Pose.CROUCHING ? PlayerSim.Pose.CROUCHING
                : p.getPose() == Pose.SWIMMING ? PlayerSim.Pose.SWIMMING : PlayerSim.Pose.STANDING;
        s.crouching = p.isCrouching();
        s.sneakKey = p.isShiftKeyDown();
        s.speedEffect = level(p, "speed");
        s.slowness = level(p, "slowness");
        s.jumpBoost = level(p, "jump_boost");
        s.slowFalling = Compat.effect(p, "slow_falling") != null;
        s.blind = Compat.effect(p, "blindness") != null;
        s.speedTicks = ticks(p, "speed");
        s.slownessTicks = ticks(p, "slowness");
        s.jumpTicks = ticks(p, "jump_boost");
        s.blindTicks = ticks(p, "blindness");
        return s;
    }

    /** Ticks left of an effect, -1 for good (or none). */
    private static int ticks(LocalPlayer p, String effect) {
        var inst = Compat.effect(p, effect);
        return inst == null || Compat.infinite(inst) ? -1 : inst.getDuration();
    }

    private static int level(LocalPlayer p, String effect) {
        var inst = Compat.effect(p, effect);
        return inst == null ? 0 : inst.getAmplifier() + 1;
    }


    static void toast(String title, String msg) {
        Compat.toast(title, msg);
    }

    static void say(String msg) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) p.displayClientMessage(Compat.text("[MinePather] " + msg), false);
    }
}
