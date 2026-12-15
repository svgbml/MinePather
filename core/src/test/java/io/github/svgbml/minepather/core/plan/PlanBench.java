package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Whole gotos on the {@link HardRoutes} maps, as {@link HardRoutesTest} runs them but on the wall clock
 * ({@code cpuTimeBudget} off), three rounds so the JIT has settled, printing the last: each scenario's result, then
 * the median planning time, the nodes and the search time (the guide maps left out) over all. Args: [threads]
 * [scenario...] (all scenarios by default); threads is {@link PlanSettings#threads}.
 */
final class PlanBench {
    public static void main(String[] a) {
        int threads = a.length > 0 ? Integer.parseInt(a[0]) : 1;
        Set<String> only = a.length > 1 ? Set.of(Arrays.copyOfRange(a, 1, a.length)) : Set.of();
        List<HardRoutes.Scenario> scenarios = new ArrayList<>();
        for (HardRoutes.Scenario s : HardRoutes.all()) if (only.isEmpty() || only.contains(s.name())) scenarios.add(s);
        List<String> lines = new ArrayList<>();
        long[] ms = new long[scenarios.size()];
        long nodes = 0, search = 0;
        for (int round = 0; round < 3; round++) {
            lines.clear();
            nodes = 0;
            search = 0;
            for (int i = 0; i < scenarios.size(); i++) {
                HardRoutes.Scenario s = scenarios.get(i);
                World w = s.world().get();
                PlanSettings ps = s.settings();
                ps.cpuTimeBudget = false;
                ps.threads = threads;
                RouteRunner.Result r = RouteRunner.run(w, s.player(w), s.goal(), ps, null);
                lines.add(String.format(Locale.ROOT, "%-14s %s  search %d ms", s.name(), r, r.searchMillis()));
                ms[i] = r.millis();
                nodes += r.nodes();
                search += r.searchMillis();
            }
        }
        lines.forEach(System.out::println);
        long[] sorted = ms.clone();
        Arrays.sort(sorted);
        long median = sorted.length == 0 ? 0 : sorted.length % 2 == 1 ? sorted[sorted.length / 2]
                : (sorted[sorted.length / 2 - 1] + sorted[sorted.length / 2]) / 2;
        System.out.printf(Locale.ROOT, "median %d ms, total %d nodes, search %d ms%n", median, nodes, search);
    }
}
