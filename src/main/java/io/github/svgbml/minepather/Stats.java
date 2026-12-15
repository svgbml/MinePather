package io.github.svgbml.minepather;

import com.google.gson.JsonObject;
import io.github.svgbml.minepather.core.io.StatsFile;
import io.github.svgbml.minepather.core.io.TrialRecords;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Records that grow with play, in .minecraft/config/minepather-stats.json (core StatsFile), kept as Config keeps its
 * file: read at game start, written within a second of a change, only when the text differs. A file that won't parse
 * is moved to minepather-stats.json.broken (never overwritten), with one line in chat, and the records start afresh.
 */
final class Stats {
    private Stats() {
    }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("minepather-stats.json");
    /** The file's object: the sections this version knows are written into it, the others stay as read. */
    private static JsonObject root = new JsonObject();
    /** Time trial bests, per world and course. Game thread only. */
    static TrialRecords trials = new TrialRecords();
    /** The jumps the coach graded, per day and kind (#skills). Game thread only. */
    static io.github.svgbml.minepather.core.view.SkillProfile skills = new io.github.svgbml.minepather.core.view.SkillProfile();
    /** Routes, jumps, falls, time on foot and the hardest jump, per world (#stats). Game thread only. */
    static io.github.svgbml.minepather.core.view.RunStats runs = new io.github.svgbml.minepather.core.view.RunStats();
    /** The furthest school lesson passed, per world (#school). Game thread only. */
    static io.github.svgbml.minepather.core.io.SchoolProgress school = new io.github.svgbml.minepather.core.io.SchoolProgress();
    /** The ground trainer's makes, per world and lesson (#train). Game thread only. */
    static io.github.svgbml.minepather.core.io.TrainProgress train = new io.github.svgbml.minepather.core.io.TrainProgress();
    /** The text as last read or written: written again only when this changes. */
    private static String saved = "";
    /** A file that couldn't be read for another reason than its text: it is never written over this session. */
    private static boolean readOnly;
    /** The line to say once a player is there (a broken file moved aside). */
    private static String note;
    private static int ticks;

    /** At game start. */
    static void load() {
        String text = null;
        try {
            if (Files.exists(FILE)) text = Files.readString(FILE);
        } catch (IOException e) {
            readOnly = true;
            note = "couldn't read " + FILE.getFileName() + " (" + e.getMessage() + "): records this session aren't saved";
        }
        try {
            root = StatsFile.read(text);
        } catch (IOException bad) {
            Path to = broken();
            try {
                Files.move(FILE, to);
                note = FILE.getFileName() + " didn't read (" + bad.getMessage() + "): moved to " + to.getFileName() + ", records start afresh";
            } catch (IOException e) {
                readOnly = true;
                note = FILE.getFileName() + " didn't read and couldn't be moved aside: records this session aren't saved";
            }
            root = new JsonObject();
        }
        trials = TrialRecords.read(root);
        skills = io.github.svgbml.minepather.core.view.SkillProfile.read(root);
        runs = io.github.svgbml.minepather.core.view.RunStats.read(root);
        school = io.github.svgbml.minepather.core.io.SchoolProgress.read(root);
        train = io.github.svgbml.minepather.core.io.TrainProgress.read(root);
        writeAll();
        saved = StatsFile.write(root);
    }

    /** minepather-stats.json.broken, or .broken-2, -3, … when that is taken: a broken file is never written over. */
    private static Path broken() {
        Path p = FILE.resolveSibling(FILE.getFileName() + ".broken");
        for (int i = 2; Files.exists(p); i++) p = FILE.resolveSibling(FILE.getFileName() + ".broken-" + i);
        return p;
    }

    private static void writeAll() {
        trials.write(root);
        skills.write(root);
        runs.write(root);
        school.write(root);
        train.write(root);
    }

    /** Every tick: the run statistics' tick; the note, once there is a player; once a second, the file if it changed. */
    static void tick(Minecraft mc) {
        runTick(mc);
        if (note != null && mc.player != null) {
            Messages.chat(note);
            note = null;
        }
        if (++ticks < 20) return;
        ticks = 0;
        writeAll();
        String text = StatsFile.write(root);
        if (text.equals(saved) || readOnly) return;
        saved = text;
        try {
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, text);
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // records that can't be saved still count for this session
        }
    }

    /** The player's tick into the run statistics: not while paused, and not riding (as flying). */
    private static void runTick(Minecraft mc) {
        var p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) return;
        String w = Config.world(mc);
        if (w == null) return;
        double dx = p.getX() - p.xo, dy = p.getY() - p.yo, dz = p.getZ() - p.zo;
        boolean flying = Compat.flying(p) || p.isPassenger();
        runs.tick(w, p.getY(), Compat.onGround(p), p.isInWater() || p.isInLava(), p.onClimbable(), flying,
                Math.sqrt(dx * dx + dy * dy + dz * dz), p.getHealth());
    }
}
