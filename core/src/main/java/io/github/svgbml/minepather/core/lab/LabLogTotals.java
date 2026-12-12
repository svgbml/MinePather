package io.github.svgbml.minepather.core.lab;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The totals at the top of docs/LAB_LOG.md: every logged run's jumps added up, per code version (newest first) and
 * over all of them. Rebuilt from the entries after each one is logged, so it never drifts from them.
 */
public final class LabLogTotals {
    public static final String START = "<!-- totals: rebuilt from the entries below after every run -->";
    public static final String END = "<!-- end of totals -->";
    private static final Pattern VERSION = Pattern.compile(", code (\\S+)\\s*$");
    private static final Pattern ROW = Pattern.compile("^\\| (.+?) \\| (\\d+) \\| (\\d+) \\| \\d+% \\|$");

    private LabLogTotals() {}

    /** Rewrites the log file's totals in place. */
    public static void main(String[] args) throws IOException {
        update(args.length > 0 ? Path.of(args[0]) : Trials.logFile());
    }

    static void update(Path log) throws IOException {
        if (!Files.exists(log)) return;
        Files.write(log, rewrite(Files.readAllLines(log, StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
    }

    /** The log's lines with its totals section (re)built after the intro, before the first entry. */
    public static List<String> rewrite(List<String> lines) {
        List<String> body = new ArrayList<>();
        boolean inTotals = false;
        for (String l : lines) {
            if (l.equals(START)) inTotals = true;
            else if (l.equals(END)) inTotals = false;
            else if (!inTotals) body.add(l);
        }
        // runs, attempted, made per version, in the order versions first appear
        Map<String, long[]> per = new LinkedHashMap<>();
        long[] run = null;
        String newest = null;
        for (String l : body) {
            if (l.startsWith("## ")) {
                Matcher m = VERSION.matcher(l);
                newest = m.find() ? m.group(1) : "unknown";
                run = per.computeIfAbsent(newest, k -> new long[3]);
                run[0]++;
                continue;
            }
            Matcher m = ROW.matcher(l);
            // controls (built to fail) aren't doable jumps: older entries list them in the main table
            if (run != null && m.matches() && !m.group(1).equals("**total**") && !m.group(1).contains("(control")) {
                run[1] += Long.parseLong(m.group(2));
                run[2] += Long.parseLong(m.group(3));
            }
        }
        int first = 0;
        while (first < body.size() && !body.get(first).startsWith("## ")) first++;
        // keep one blank line between the intro and the totals, and between the totals and the first entry
        int introEnd = first;
        while (introEnd > 0 && body.get(introEnd - 1).isBlank()) introEnd--;
        List<String> out = new ArrayList<>(body.subList(0, introEnd));
        out.add("");
        out.add(START);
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
        out.add(END);
        out.add("");
        out.addAll(body.subList(first, body.size()));
        return out;
    }

    private static String line(String name, long[] t) {
        return String.format(Locale.ROOT, "| %s | %d | %d | %d | %d%% |", name, t[0], t[1], t[2],
                t[1] == 0 ? 0 : Math.round(100.0 * t[2] / t[1]));
    }
}
