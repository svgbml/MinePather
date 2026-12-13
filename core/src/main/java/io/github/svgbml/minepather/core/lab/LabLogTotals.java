package io.github.svgbml.minepather.core.lab;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The lab log: docs/LAB_LOG.md holds the totals (every logged run's jumps added up, per code version, newest first,
 * and over all of them) and links to one file per month in docs/lab-log/, which hold the runs themselves. The totals
 * are rebuilt from the month files after each run, so they never drift from them.
 * <p>
 * Runs logged the old way, straight into LAB_LOG.md (from a branch made before the split, even with git's conflict
 * markers still in the file), are moved into their month files by {@link #update}; a run that is already there isn't
 * added twice. So merging such a branch is: merge, then {@code gradlew :core:run --args="lablog"}.
 */
public final class LabLogTotals {
    public static final String START = "<!-- totals: rebuilt from the month files in lab-log/ after every run -->";
    public static final String END = "<!-- end of totals -->";
    private static final Pattern VERSION = Pattern.compile(", code (\\S+)\\s*$");
    private static final Pattern ROW = Pattern.compile("^\\| (.+?) \\| (\\d+) \\| (\\d+) \\| \\d+% \\|$");
    /** A run's heading: "## 2026-12-11 17:52, what was run, code abc1234". */
    private static final Pattern ENTRY = Pattern.compile("^## (\\d{4}-\\d{2})-\\d{2}");

    private LabLogTotals() {}

    /** Moves runs left in the log into the month files and rewrites the totals: {@code lablog [log file]}. */
    public static void main(String[] args) throws IOException {
        Path log = args.length > 0 ? Path.of(args[0]) : Trials.logFile();
        int moved = update(log);
        System.out.println((moved > 0 ? "moved " + moved + " run(s) into " + monthDir(log) + ", " : "") + "rebuilt the totals in " + log);
    }

    /** The folder with a file per month, next to the log. */
    public static Path monthDir(Path log) {
        return log.toAbsolutePath().resolveSibling("lab-log");
    }

    /** Adds one run (its heading first) to the end of its month's file and rebuilds the totals. Returns that file. */
    public static Path append(Path log, List<String> entry) throws IOException {
        Path month = monthFile(log, monthOf(entry.get(0)));
        if (!Files.exists(month)) {
            Files.createDirectories(month.getParent());
            save(month, header(monthOf(entry.get(0))));
        }
        List<String> lines = new ArrayList<>(Files.readAllLines(month, StandardCharsets.UTF_8));
        lines.add("");
        lines.addAll(entry);
        save(month, lines);
        update(log);
        return month;
    }

    /**
     * Moves the runs still in the log into their month files (skipping each that is there already), then rewrites
     * the log: its intro, the totals over every month file, and a list of the months. Returns how many runs moved.
     */
    public static int update(Path log) throws IOException {
        List<List<String>> sides = sides(Files.exists(log) ? Files.readAllLines(log, StandardCharsets.UTF_8) : List.of());
        int moved = 0;
        for (List<String> side : sides) {
            Map<String, List<List<String>>> stray = new TreeMap<>();
            for (List<String> e : entries(side)) stray.computeIfAbsent(monthOf(e.get(0)), k -> new ArrayList<>()).add(e);
            for (Map.Entry<String, List<List<String>>> m : stray.entrySet())
                moved += merge(monthFile(log, m.getKey()), m.getKey(), m.getValue());
        }
        List<String> lines = sides.get(0);

        List<String> all = new ArrayList<>();
        List<String> months = new ArrayList<>();
        Path dir = monthDir(log);
        if (Files.isDirectory(dir)) {
            List<Path> files;
            try (Stream<Path> s = Files.list(dir)) {
                files = s.filter(p -> p.getFileName().toString().matches("\\d{4}-\\d{2}\\.md")).sorted().toList();
            }
            for (Path f : files) {
                List<List<String>> runs = entries(Files.readAllLines(f, StandardCharsets.UTF_8));
                runs.forEach(all::addAll);
                String name = f.getFileName().toString();
                months.add(String.format(Locale.ROOT, "- [%s](lab-log/%s): %d run%s", name.substring(0, 7), name,
                        runs.size(), runs.size() == 1 ? "" : "s"));
            }
        }
        List<String> out = new ArrayList<>(intro(lines));
        out.add("");
        out.add(START);
        out.addAll(totals(all));
        out.add("");
        out.add("## Runs by month");
        out.add("");
        out.add("Each run's table, oldest first:");
        out.add("");
        out.addAll(months);
        out.add(END);
        Files.createDirectories(log.toAbsolutePath().getParent());
        save(log, out);
        return moved;
    }

    /** Adds the runs to a month file unless they are in it already, keeping it in time order. Returns how many were added. */
    private static int merge(Path file, String month, List<List<String>> runs) throws IOException {
        List<String> lines = Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : header(month);
        List<List<String>> have = entries(lines);
        Map<String, Integer> count = new HashMap<>();
        for (List<String> e : have) count.merge(key(e), 1, Integer::sum);
        List<List<String>> added = new ArrayList<>();
        for (List<String> e : runs) {
            // the same run twice in one minute is possible, so match them one for one
            if (count.merge(key(e), -1, Integer::sum) < 0) added.add(e);
        }
        if (added.isEmpty()) return 0;
        List<List<String>> merged = new ArrayList<>(have);
        merged.addAll(added);
        merged.sort(Comparator.comparing(e -> e.get(0).substring(3, Math.min(19, e.get(0).length())))); // stable
        List<String> out = new ArrayList<>(intro(lines));
        for (List<String> e : merged) {
            out.add("");
            out.addAll(e);
        }
        Files.createDirectories(file.getParent());
        save(file, out);
        return added.size();
    }

    private static String key(List<String> entry) {
        return String.join("\n", entry.stream().map(String::strip).toList());
    }

    private static Path monthFile(Path log, String month) {
        return monthDir(log).resolve(month + ".md");
    }

    private static String monthOf(String heading) {
        Matcher m = ENTRY.matcher(heading);
        if (!m.find()) throw new IllegalArgumentException("not a lab log entry: " + heading);
        return m.group(1);
    }

    private static List<String> header(String month) {
        return List.of("# Lab log, " + month, "",
                "This month's runs, oldest first. The totals are in [LAB_LOG.md](../LAB_LOG.md).");
    }

    /** The lines before the totals or the first heading after the title, without blank lines at the end. */
    private static List<String> intro(List<String> lines) {
        int end = 0;
        while (end < lines.size() && !boundary(lines.get(end)) && !(end > 0 && lines.get(end).startsWith("## "))) end++;
        while (end > 0 && lines.get(end - 1).isBlank()) end--;
        if (end > 0) return new ArrayList<>(lines.subList(0, end));
        return new ArrayList<>(List.of("# Lab log", "", String.format(Locale.ROOT,
                "Success rates from `course run --trials N` and `Lab ... --trials N`. Each attempt starts up to %.2f "
                        + "blocks from the given spot along x and z; the planner's budget counts CPU time, so runs side "
                        + "by side get the same search.", Trials.JITTER)));
    }

    /** The totals markers, from this version or from before the split. */
    private static boolean boundary(String l) {
        return l.startsWith("<!-- totals") || l.equals(END);
    }

    /**
     * A file with git's conflict markers as the two files that were merged (the lines both share, plus each one's
     * side of every conflict), since a conflict can start or end inside a run; any other file as it is.
     */
    static List<List<String>> sides(List<String> lines) {
        if (lines.stream().noneMatch(l -> l.startsWith("<<<<<<<"))) return List.of(lines);
        List<String> ours = new ArrayList<>(), theirs = new ArrayList<>();
        int in = 0; // 0 both, 1 ours, 2 the common ancestor (diff3 style), 3 theirs
        for (String l : lines) {
            if (l.startsWith("<<<<<<<")) in = 1;
            else if (l.startsWith("|||||||") && in == 1) in = 2;
            else if (l.startsWith("=======") && in > 0) in = 3;
            else if (l.startsWith(">>>>>>>") && in == 3) in = 0;
            else {
                if (in == 0 || in == 1) ours.add(l);
                if (in == 0 || in == 3) theirs.add(l);
            }
        }
        return List.of(ours, theirs);
    }

    /**
     * The runs in a log or month file: each from its dated heading up to the next heading or totals marker, without
     * blank lines at the end. Everything else (intro, totals, month list) is left out.
     */
    public static List<List<String>> entries(List<String> lines) {
        List<List<String>> out = new ArrayList<>();
        List<String> cur = null;
        for (String l : lines) {
            if (ENTRY.matcher(l).find()) {
                cur = new ArrayList<>();
                cur.add(l.strip());
                out.add(cur);
            } else if (boundary(l) || l.startsWith("#")) {
                cur = null;
            } else if (cur != null) {
                cur.add(l.stripTrailing());
            }
        }
        for (List<String> e : out) while (e.get(e.size() - 1).isBlank()) e.remove(e.size() - 1);
        return out;
    }

    /**
     * Writes the lines to a file next to the log, then moves it over the log in one step: a run that stops halfway
     * leaves the old log, not half a new one.
     */
    static void save(Path log, List<String> lines) throws IOException {
        Path tmp = Files.createTempFile(log.toAbsolutePath().getParent(), log.getFileName().toString(), ".tmp");
        try {
            Files.write(tmp, lines, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, log, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, log, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** The totals section for these runs (in time order): a table per code version, newest first, and overall. */
    public static List<String> totals(List<String> runs) {
        // runs, attempted, made per version, in the order versions first appear
        Map<String, long[]> per = new LinkedHashMap<>();
        long[] run = null;
        String newest = null, version = null;
        for (String l : runs) {
            if (l.startsWith("## ")) {
                Matcher m = VERSION.matcher(l);
                version = m.find() ? m.group(1) : "unknown";
                run = null; // a run counts once it has a row of jumps (a map batch's own table doesn't)
                continue;
            }
            Matcher m = ROW.matcher(l);
            // controls (built to fail) aren't doable jumps: older entries list them in the main table
            if (version != null && m.matches() && !m.group(1).equals("**total**") && !m.group(1).contains("(control")) {
                if (run == null) {
                    newest = version;
                    run = per.computeIfAbsent(version, k -> new long[3]);
                    run[0]++;
                }
                run[1] += Long.parseLong(m.group(2));
                run[2] += Long.parseLong(m.group(3));
            }
        }
        List<String> out = new ArrayList<>();
        out.add("## Totals");
        out.add("");
        out.add("Every logged run added up (station and map runs alike, controls left out), per code version, newest first.");
        out.add("");
        out.add("| code version | runs | jumps attempted | jumps made | % success rate |");
        out.add("|---|---:|---:|---:|---:|");
        List<String> versions = new ArrayList<>(per.keySet());
        if (newest != null) {
            versions.remove(newest);
            versions.add(newest);
        }
        long[] all = new long[3];
        for (int i = versions.size() - 1; i >= 0; i--) {
            String v = versions.get(i);
            long[] t = per.get(v);
            for (int k = 0; k < 3; k++) all[k] += t[k];
            out.add(line(v.equals(newest) ? v + " (newest)" : v, t));
        }
        out.add(line("**all versions**", all));
        return out;
    }

    private static String line(String name, long[] t) {
        return String.format(Locale.ROOT, "| %s | %d | %d | %d | %d%% |", name, t[0], t[1], t[2],
                t[1] == 0 ? 0 : Math.round(100.0 * t[2] / t[1]));
    }
}
