package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Repeated attempts at one jump from slightly different start spots (in the game you never stand on exactly the same
 * spot twice), the success-rate table and the log they go to: docs/LAB_LOG.md in the repository.
 */
final class Trials {
    /** How far a start may move from the given one, in blocks along x and z. */
    static final double JITTER = 0.15;

    private Trials() {}

    /**
     * {@code n} start spots: the given one first, then random ones within {@link #JITTER} that rest on the same floor
     * (checked by standing still for a few ticks). Each is {x, y, z, yaw}. The same seed gives the same spots.
     */
    static List<double[]> starts(World w, double[] start, int n, long seed) {
        float yaw = start.length > 3 ? (float) start[3] : 0;
        double[] home = settle(w, start[0], start[1], start[2], yaw);
        List<double[]> out = new ArrayList<>();
        out.add(home != null ? home : new double[]{start[0], start[1], start[2], yaw});
        Random r = new Random(seed);
        for (int tries = 0; out.size() < n && tries < n * 100; tries++) {
            double[] s = settle(w, start[0] + (r.nextDouble() * 2 - 1) * JITTER, start[1],
                    start[2] + (r.nextDouble() * 2 - 1) * JITTER, yaw);
            if (s != null && home != null && Math.abs(s[1] - home[1]) < 1e-6) out.add(s);
        }
        while (out.size() < n) out.add(out.get(0)); // a spot too narrow to move on: repeat the given one
        return out;
    }

    /** Stands still for a few ticks; the spot it rests on, or null if the player didn't end up on the ground. */
    private static double[] settle(World w, double x, double y, double z, float yaw) {
        PlayerSim p = new PlayerSim(w, x, y, z, yaw);
        for (int i = 0; i < 10; i++) p.tick(Inputs.none(yaw));
        return p.onGround ? new double[]{p.x, p.y, p.z, yaw} : null;
    }

    /**
     * One table row: jump type, attempted, made. A control is a station built to be impossible (a check that the
     * physics and planner refuse it): it gets a table of its own and stays out of the success rate.
     */
    record Row(String type, int attempted, int made, boolean control) {
        Row(String type, int attempted, int made) {
            this(type, attempted, made, false);
        }

        static Row control(String type, int attempted, int made) {
            return new Row(type, attempted, made, true);
        }

        /** A control's line: no success rate (so the lab log totals skip it), just whether it failed as it should. */
        String controlLine() {
            return String.format(Locale.ROOT, "| %s | %d | %d | %s |", type, attempted, made,
                    made == 0 ? "fails, as it should" : "MADE " + made + " times: a bug");
        }

        String line() {
            return String.format(Locale.ROOT, "| %s | %d | %d | %.0f%% |", type, attempted, made,
                    attempted == 0 ? 0.0 : 100.0 * made / attempted);
        }
    }

    /**
     * The table as markdown, with a total row when there's more than one jump type. The success rate counts doable
     * jumps only: the controls follow in a table of their own.
     */
    static List<String> table(List<Row> rows) {
        List<Row> doable = rows.stream().filter(r -> !r.control()).toList();
        List<Row> controls = rows.stream().filter(Row::control).toList();
        List<String> out = new ArrayList<>();
        out.add("| jump type | jumps attempted | jumps made | % success rate |");
        out.add("|---|---:|---:|---:|");
        for (Row r : doable) out.add(r.line());
        if (doable.size() > 1) {
            int a = doable.stream().mapToInt(Row::attempted).sum(), m = doable.stream().mapToInt(Row::made).sum();
            out.add(new Row("**total**", a, m).line());
        }
        if (!controls.isEmpty()) {
            out.add("");
            out.add("| control (built to fail) | jumps attempted | jumps made | result |");
            out.add("|---|---:|---:|---|");
            for (Row r : controls) out.add(r.controlLine());
        }
        return out;
    }

    /** Prints the table and appends it, under a dated heading, to docs/LAB_LOG.md. */
    static void report(String what, List<Row> rows) {
        List<String> table = table(rows);
        System.out.println();
        table.forEach(System.out::println);
        Path log = logFile();
        List<String> entry = new ArrayList<>();
        entry.add("");
        entry.add("## " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + ", " + what
                + version());
        entry.add("");
        entry.addAll(table);
        try {
            if (!Files.exists(log)) {
                Files.createDirectories(log.getParent());
                Files.writeString(log, """
                        # Lab log

                        Success rates from `course run --trials N` and `Lab ... --trials N`, newest at the bottom. \
                        Each attempt starts up to %.2f blocks from the given spot along x and z; the planner's \
                        budget counts CPU time, so runs side by side get the same search.
                        """.formatted(JITTER), StandardCharsets.UTF_8);
            }
            Files.write(log, entry, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            LabLogTotals.update(log);
            System.out.println("logged to " + log);
        } catch (IOException e) {
            System.out.println("could not write the log " + log + ": " + e.getMessage());
        }
    }

    /** docs/LAB_LOG.md in the repository (found from the working directory up), else in the working directory. */
    static Path logFile() {
        for (Path d = Path.of("").toAbsolutePath(); d != null; d = d.getParent()) {
            if (Files.exists(d.resolve("settings.gradle")) || Files.exists(d.resolve("settings.gradle.kts")))
                return d.resolve("docs").resolve("LAB_LOG.md");
        }
        return Path.of("LAB_LOG.md");
    }

    /** ", code abc1234" (with "+changes" when the working copy differs), or nothing outside a git checkout. */
    private static String version() {
        try {
            Process p = new ProcessBuilder("git", "describe", "--always", "--dirty=+changes").redirectErrorStream(true).start();
            String v = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            return p.waitFor() == 0 && !v.isEmpty() ? ", code " + v : "";
        } catch (IOException | InterruptedException e) {
            return "";
        }
    }
}
