package io.github.svgbml.minepather.core.view;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The skill profile (#skills): per day and jump kind (as {@code JumpKind} names it), the jumps the coach graded made
 * and tried. Kept in the stats file under {@code "skills"}: {@code {"2026-12-15": {"neo": [made, tries]}}}; days
 * older than {@link #KEEP_DAYS} are dropped on write. Only Gson 2.8.0 calls.
 */
public final class SkillProfile {
    public static final String KEY = "skills";
    /** Days kept; tries a kind needs to be listed; tries over 30 days a kind needs to be the weakest. */
    public static final int KEEP_DAYS = 90, SHOW_MIN = 3, WEAKEST_MIN = 5;

    /** Made of tries for one kind. */
    public record Rate(String kind, int made, int tries) {
        public double share() {
            return tries == 0 ? 0 : (double) made / tries;
        }
    }

    private final TreeMap<LocalDate, Map<String, int[]>> days = new TreeMap<>();

    public void add(String kind, boolean made, LocalDate day) {
        int[] c = days.computeIfAbsent(day, d -> new LinkedHashMap<>()).computeIfAbsent(kind, k -> new int[2]);
        if (made) c[0]++;
        c[1]++;
    }

    /** Every kind tried in the last {@code days} days (today included), summed. */
    private Map<String, int[]> sums(LocalDate today, int span) {
        Map<String, int[]> out = new LinkedHashMap<>();
        for (Map.Entry<LocalDate, Map<String, int[]>> d : days.subMap(today.minusDays(span - 1L), true, today, true).entrySet())
            for (Map.Entry<String, int[]> k : d.getValue().entrySet()) {
                int[] s = out.computeIfAbsent(k.getKey(), x -> new int[2]);
                s[0] += k.getValue()[0];
                s[1] += k.getValue()[1];
            }
        return out;
    }

    private static List<Rate> sorted(Map<String, int[]> sums, int min) {
        List<Rate> out = new ArrayList<>();
        for (Map.Entry<String, int[]> e : sums.entrySet())
            if (e.getValue()[1] >= min) out.add(new Rate(e.getKey(), e.getValue()[0], e.getValue()[1]));
        out.sort(Comparator.comparingDouble(Rate::share).thenComparing(Comparator.comparingInt(Rate::tries).reversed())
                .thenComparing(Rate::kind));
        return out;
    }

    /** The kinds with {@link #SHOW_MIN} tries or more in the last {@code days} days, the lowest share first. */
    public List<Rate> rates(LocalDate today, int days) {
        return sorted(sums(today, days), SHOW_MIN);
    }

    /** The kind with the lowest share over 30 days among those with {@link #WEAKEST_MIN} tries or more; null if none. */
    public String weakest(LocalDate today) {
        List<Rate> r = sorted(sums(today, 30), WEAKEST_MIN);
        return r.isEmpty() ? null : r.get(0).kind();
    }

    /** The profile under {@code "skills"}: a day that isn't a date, or a kind that isn't two numbers, is skipped. */
    public static SkillProfile read(JsonObject stats) {
        SkillProfile p = new SkillProfile();
        JsonElement all = stats.get(KEY);
        if (all == null || !all.isJsonObject()) return p;
        for (Map.Entry<String, JsonElement> d : all.getAsJsonObject().entrySet()) {
            LocalDate day;
            try {
                day = LocalDate.parse(d.getKey());
            } catch (DateTimeParseException e) {
                continue;
            }
            if (!d.getValue().isJsonObject()) continue;
            for (Map.Entry<String, JsonElement> k : d.getValue().getAsJsonObject().entrySet()) {
                if (!k.getValue().isJsonArray()) continue;
                JsonArray a = k.getValue().getAsJsonArray();
                if (a.size() != 2 || !number(a.get(0)) || !number(a.get(1))) continue;
                int made = a.get(0).getAsInt(), tries = a.get(1).getAsInt();
                if (made < 0 || tries < made) continue;
                int[] c = p.days.computeIfAbsent(day, x -> new LinkedHashMap<>()).computeIfAbsent(k.getKey(), x -> new int[2]);
                c[0] += made;
                c[1] += tries;
            }
        }
        return p;
    }

    private static boolean number(JsonElement e) {
        return e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
    }

    public void write(JsonObject stats) {
        write(stats, LocalDate.now());
    }

    /** Writes the {@code "skills"} key, dropping (here too) the days more than {@link #KEEP_DAYS} before today. */
    public void write(JsonObject stats, LocalDate today) {
        days.headMap(today.minusDays(KEEP_DAYS), false).clear();
        JsonObject all = new JsonObject();
        for (Map.Entry<LocalDate, Map<String, int[]>> d : days.entrySet()) {
            JsonObject kinds = new JsonObject();
            for (Map.Entry<String, int[]> k : d.getValue().entrySet()) {
                JsonArray a = new JsonArray();
                a.add(k.getValue()[0]);
                a.add(k.getValue()[1]);
                kinds.add(k.getKey(), a);
            }
            all.add(d.getKey().toString(), kinds);
        }
        stats.add(KEY, all);
    }
}
