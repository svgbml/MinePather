package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.TrialRecords;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.KnownCourse;
import io.github.svgbml.minepather.core.view.GhostRun;
import io.github.svgbml.minepather.core.view.Trial;
import io.github.svgbml.minepather.core.view.WalkCycle;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The time trial (#trial): your own run between two blocks, through checkpoints, timed in client ticks while the game
 * isn't paused, with a split at each checkpoint and your best time per course and world (Stats.trials). The rules are
 * core Trial's: it starts when your feet leave the start block, and restarts when they are back in it. The HUD part
 * "trial" shows the clock under the compass bar. Each run is recorded (core GhostRun); a new best's run is kept as a
 * file in .minecraft/minepather/ghosts/, and the next runs show it as a gold ghost, at the same tick as you run.
 */
final class Trials {
    private Trials() {
    }

    /** How long the HUD shows a split or the finish, in ms. */
    static final long FLASH = 3000;

    /** The trial set, its records key (TrialRecords.pack, stage or hand) and its name; null when none. */
    static Trial trial;
    static String course, title;
    /** The world and dimension the trial was set in: it runs only there. */
    private static String world, dim;
    /** The pack it times (stage 0: the whole pack, else that stage), or null for a trial set by hand. */
    private static KnownCourse pack;
    private static int stage;
    /** #trial start and #trial finish, until both are set. */
    private static Goal.Block handStart, handFinish;
    /** The split before, for the time of a pack's stage. */
    private static int lastSplit;
    /** What the HUD shows for a few seconds after a split or the finish, its colour, and until when. */
    private static String flash;
    private static int flashColour;
    private static long flashUntil;
    /** Whether the best run's ghost shows (#trial ghost, "trialGhost" in the config). */
    static boolean ghostOn = true;
    /** The run under way, recorded a tick at a time from its start. */
    private static GhostRun ghostNow;

    /** The best run's ghost, with its feet a tick apart and its walk cycle (core WalkCycle) for the arms and legs. */
    private record Best(GhostRun run, List<double[]> points, double[] cycle) {
        static Best of(GhostRun g) {
            List<double[]> points = new ArrayList<>(g.size());
            for (int i = 0; i < g.size(); i++) points.add(g.at(i));
            return new Best(g, points, WalkCycle.cycle(points));
        }
    }

    /** The ghost of the trial's best, or null (none yet, or still loading). */
    private static Best best;
    /** Counts the loads, so a load finished after another trial was set is dropped. */
    private static int loads;

    /** Sets a trial in the world the player is in now. */
    static void set(Goal.Block start, List<Goal.Block> cps, Goal.Block finish, String course, String title) {
        Minecraft mc = Minecraft.getInstance();
        trial = new Trial(start, cps, finish);
        Trials.course = course;
        Trials.title = title;
        world = Config.world(mc);
        dim = mc.level == null ? null : Compat.dimension(mc.level);
        flash = null;
        lastSplit = 0;
        ghostNow = null;
        loadGhost();
    }

    /** .minecraft/minepather/ghosts/&lt;world&gt;/&lt;course&gt;.ghost: the best run's ghost of the trial set. */
    private static Path ghostFile() {
        return MinePatherClient.folder("ghosts").resolve(Memory.safe(world == null ? "none" : world)).resolve(Memory.safe(course) + ".ghost");
    }

    /** Reads the best run's ghost on the tools' thread; a missing file is no ghost, a broken one says so. */
    private static void loadGhost() {
        best = null;
        int load = ++loads;
        Path file = ghostFile();
        Minecraft mc = Minecraft.getInstance();
        MinePatherClient.TOOLS.execute(() -> {
            Best b = null;
            String why = null;
            try (InputStream in = Files.newInputStream(file)) {
                b = Best.of(GhostRun.read(in));
            } catch (NoSuchFileException e) {
                // no best yet
            } catch (IOException | RuntimeException e) {
                why = "the best run's ghost " + file.getFileName() + " didn't read: " + e.getMessage();
            }
            Best got = b;
            String said = why;
            mc.execute(() -> {
                if (load != loads) return;
                best = got;
                if (said != null) Messages.chat(said);
            });
        });
    }

    /**
     * The best run's ghost to draw now: at the tick the trial is at, between ticks by {@code partial} (as the game
     * draws you between your last two positions), its arms and legs swinging as the coach's ghost does. Null while
     * no trial runs here, with no best run, or with the ghost off.
     */
    static Coach.Ghost ghost(float partial) {
        Minecraft mc = Minecraft.getInstance();
        Best b = best;
        if (!ghostOn || b == null || b.run().size() == 0 || !here(mc) || !trial.running()) return null;
        double t = Math.max(0, trial.ticks() - 1 + partial);
        double[] at = b.run().at(t);
        int g = (int) Math.floor(t);
        return new Coach.Ghost(new double[]{at[0], at[1], at[2]}, (float) at[3], (float) WalkCycle.limb(b.cycle(), g, t - g),
                (float) WalkCycle.swing(b.points(), g + 1));
    }

    /** #trial course (and #course load): the whole pack, stage 1's start to the finish, a split at every stage goal. */
    static String course(KnownCourse k) {
        List<KnownCourse.Stage> stages = k.stages();
        List<Goal.Block> cps = new ArrayList<>();
        for (int i = 0; i < stages.size() - 1; i++) cps.add(stages.get(i).goal());
        set(stages.get(0).startBlock(), cps, Courses.finish(k), TrialRecords.pack(k.id()), k.name());
        pack = k;
        stage = 0;
        return "trial set: " + k.name() + ", " + stages.size() + (stages.size() == 1 ? " stage" : " stages") + " from " + trial.start()
                + "; stand on the start to begin";
    }

    /** #trial stage n: one stage of the pack. */
    static String stage(KnownCourse k, int n) {
        KnownCourse.Stage s = k.stages().get(n - 1);
        set(s.startBlock(), List.of(), s.goal(), TrialRecords.stage(k.id(), n), k.name() + ", " + s.name());
        pack = k;
        stage = n;
        return "trial set: " + title + " from " + trial.start() + " to " + trial.finish() + "; stand on the start to begin";
    }

    /** #trial start or #trial finish on block b; once both are set, the trial, with the checkpoints there are now. */
    static String hand(Goal.Block b, boolean start) {
        if (start) handStart = b;
        else handFinish = b;
        if (handStart == null) return "trial finish at " + b + "; now look at the start block and #trial start";
        if (handFinish == null) return "trial start at " + b + "; now look at the finish block and #trial finish";
        List<Goal.Block> cps = new ArrayList<>(MinePatherClient.DRIVER.checkpoints);
        Goal.Block s = handStart, f = handFinish;
        set(s, cps, f, TrialRecords.hand(new int[]{s.x(), s.y(), s.z()}, new int[]{f.x(), f.y(), f.z()}), "from " + s + " to " + f);
        pack = null;
        stage = 0;
        return "trial set " + title + (cps.isEmpty() ? "" : " via " + cps.size() + (cps.size() == 1 ? " checkpoint" : " checkpoints"))
                + "; stand on the start to begin";
    }

    /** A generated course (#generate): from its start block to its finish, a split at each goal before. */
    static void generated(Goal.Block start, List<Goal.Block> cps, Goal.Block finish, long seed) {
        set(start, cps, finish, TrialRecords.hand(new int[]{start.x(), start.y(), start.z()}, new int[]{finish.x(), finish.y(), finish.z()}),
                "generated course (seed " + seed + ")");
        pack = null;
        stage = 0;
    }

    static String stop() {
        if (trial == null) return "no trial set";
        trial = null;
        flash = null;
        ghostNow = null;
        best = null;
        return "trial stopped";
    }

    /** Whether the trial set belongs here (this world and dimension). */
    static boolean here(Minecraft mc) {
        return trial != null && mc.level != null && world != null && world.equals(Config.world(mc)) && Compat.dimension(mc.level).equals(dim);
    }

    /** Every tick after the coach's, not while paused: the feet block into the trial, and what it says. */
    static void tick(Minecraft mc) {
        if (mc.player == null || mc.isPaused() || !here(mc)) return;
        Trial.Event e = trial.tick(Compat.blockX(mc.player), Compat.blockY(mc.player), Compat.blockZ(mc.player));
        if (trial.early()) flash("checkpoint " + (trial.next() + 1) + " missed", Screens.RED);
        // the run's ghost: a tick from the start on (the start's tick is tick 0, as the trial counts)
        if (e != null && e.kind() == Trial.Kind.STARTED) ghostNow = new GhostRun();
        if (ghostNow != null && (trial.running() || e != null && e.kind() == Trial.Kind.FINISHED))
            ghostNow.add(mc.player.getX(), mc.player.getY(), mc.player.getZ(), Compat.yaw(mc.player));
        if (e == null) return;
        switch (e.kind()) {
            case ARMED -> Messages.show("trial ready: leave the start to begin", Screens.WHITE, Messages.KEY);
            case STARTED -> {
                lastSplit = 0;
                flash = null;
                Messages.show("trial started", Screens.WHITE, Messages.KEY);
            }
            case RESET -> {
                ghostNow = null;
                Messages.show("back on the start: trial restarted", Screens.WHITE, Messages.KEY);
            }
            case SPLIT -> split(e);
            case FINISHED -> finish(e);
        }
    }

    private static void split(Trial.Event e) {
        int leg = e.leg();
        TrialRecords.Best best = Stats.trials.best(world, course);
        String text = "checkpoint " + leg + " · " + Trial.seconds(e.ticks()) + " s";
        if (best != null && best.splits().length >= leg) {
            int d = e.ticks() - best.splits()[leg - 1];
            text += " (" + Trial.gap(d) + " against your best)";
            flash(Trial.clock(e.ticks()) + " · checkpoint " + leg + " " + Trial.gap(d), d <= 0 ? Screens.GREEN : Screens.RED);
        } else flash(Trial.clock(e.ticks()) + " · checkpoint " + leg, Screens.WHITE);
        if (pack != null && stage == 0) Stats.trials.offerStage(world, TrialRecords.pack(pack.id()), leg, e.ticks() - lastSplit);
        lastSplit = e.ticks();
        Messages.chat(text);
    }

    private static void finish(Trial.Event e) {
        int ticks = e.ticks();
        if (world != null) Stats.runs.route(world);
        if (pack != null) {
            String key = TrialRecords.pack(pack.id());
            if (stage == 0) Stats.trials.offerStage(world, key, pack.stages().size(), ticks - lastSplit);
            else Stats.trials.offerStage(world, key, stage, ticks);
        }
        TrialRecords.Best was = Stats.trials.best(world, course);
        GhostRun run = ghostNow;
        ghostNow = null;
        boolean isBest;
        try {
            isBest = GhostRun.keepIfBest(Stats.trials, ghostFile(), world, course, ticks, trial.splits(), LocalDate.now(), run);
        } catch (IOException ex) {
            // the time is offered before the ghost is written: only the ghost is lost
            isBest = was == null || ticks < was.ticks();
            Messages.chat("couldn't save the best run's ghost: " + ex.getMessage());
        }
        if (isBest) {
            if (run != null && run.complete() && run.size() > 0) best = Best.of(run);
            else best = null;
            loads++; // a load still under way would bring back the old ghost
        }
        String text = "finish · " + Trial.seconds(ticks) + " s";
        if (isBest) {
            text += " · new best" + (was == null ? "" : " (" + Trial.gap(ticks - was.ticks()) + ")");
            flash(Trial.clock(ticks) + " · new best" + (was == null ? "" : " " + Trial.gap(ticks - was.ticks())), Screens.GREEN);
        } else {
            text += " (" + Trial.gap(ticks - was.ticks()) + " on your best " + Trial.seconds(was.ticks()) + " s)";
            flash(Trial.clock(ticks) + " · " + Trial.gap(ticks - was.ticks()), Screens.RED);
        }
        Messages.chat(text);
    }

    private static void flash(String text, int colour) {
        flash = text;
        flashColour = colour;
        flashUntil = System.currentTimeMillis() + FLASH;
    }

    /** What is next on the running trial: a checkpoint, or the finish. */
    private static String next() {
        int n = trial.next();
        return n < trial.checkpoints().size() ? "checkpoint " + (n + 1) : "finish";
    }

    /** #trial: what is set, its state, and the best here. */
    static String status(Minecraft mc) {
        if (trial == null) {
            if (handStart != null) return "trial start at " + handStart + "; look at the finish block and #trial finish";
            if (handFinish != null) return "trial finish at " + handFinish + "; look at the start block and #trial start";
            return "no trial set (#trial start and #trial finish on the blocks you look at, or #trial course with a course pack loaded)";
        }
        String state = !here(mc) ? "set in another world or dimension"
                : trial.running() ? "running " + Trial.clock(trial.ticks()) + ", next " + next()
                : trial.finished() ? "finished in " + Trial.seconds(trial.ticks()) + " s; back on the start for another go"
                : trial.armed() ? "ready: leave the start to begin" : "stand on the start (" + trial.start() + ") to begin";
        TrialRecords.Best b = Stats.trials.best(world, course);
        return "trial " + title + " · " + state + " · " + (b == null ? "no best yet" : "best " + Trial.seconds(b.ticks()) + " s (" + b.date() + ")");
    }

    /** #trial best: the bests in this world, a line each. */
    static String bests(Minecraft mc) {
        String w = Config.world(mc);
        List<String> lines = new ArrayList<>();
        if (w != null)
            for (String k : Stats.trials.courses(w)) {
                TrialRecords.Best b = Stats.trials.best(w, k);
                if (b != null) lines.add(name(k) + " · " + Trial.seconds(b.ticks()) + " s (" + b.date() + ")");
            }
        if (lines.isEmpty()) return "no trial bests in this world yet";
        return "trial bests here:\n" + String.join("\n", lines);
    }

    /** A records key as a name: the pack's (and stage), or "from x y z to x y z". */
    static String name(String key) {
        if (key.startsWith("hand:")) {
            String[] ends = key.substring(5).split(">");
            return ends.length == 2 ? "from " + ends[0].replace(',', ' ') + " to " + ends[1].replace(',', ' ') : key;
        }
        if (key.startsWith("pack:")) {
            String id = key.substring(5);
            int slash = id.lastIndexOf('/');
            String stage = slash < 0 ? null : id.substring(slash + 1);
            if (slash >= 0) id = id.substring(0, slash);
            KnownCourse k = Courses.find(id);
            String name = k == null ? id : k.name();
            return stage == null ? name : name + ", stage " + stage;
        }
        return key;
    }

    /** The HUD part "trial": under the compass bar, the clock and what is next; a split or the finish in colour for 3 s. */
    static void hud(Gfx g, Minecraft mc) {
        if (!here(mc) || Compat.debugShown(mc)) return;
        String text;
        int colour = Screens.WHITE;
        if (flash != null && System.currentTimeMillis() < flashUntil) {
            text = flash;
            colour = flashColour;
        } else if (trial.running()) text = Trial.clock(trial.ticks()) + " · next: " + next();
        else if (trial.armed() && !trial.finished()) text = Trial.clock(0) + " · leave the start";
        else return;
        int mid = Compat.guiWidth(mc) / 2, y = 2 + 19 * Compat.bossBars(mc) + 12, half = mc.font.width(text) / 2;
        g.panel(mid - half - 4, y - 2, mid + half + 4, y + 10);
        g.centered(mc.font, text, mid, y, colour);
    }
}
