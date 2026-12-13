package io.github.svgbml.minepather.core.memory;

import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The route memory of one world (or server) and dimension: the sections of the routes walked there. The game adds
 * routes and forgets them, the planner reads them and drops stale ones, on another thread: every method locks.
 * Kept in a small text file, one section per line (see {@link #write}).
 */
public final class RouteMemory {
    /** A new section replaces an old one of its kind when more than this share of its positions are within a block of it. */
    static final double OVERLAP = 0.7;

    private final List<Section> sections = new ArrayList<>();
    private int lastRoute;
    private boolean changed;
    /** The sections of the route #path last showed: used like the walked ones but never written (see {@link #addShown}). */
    private final List<Section> shown = new ArrayList<>();
    /** The sections that applied lately, per goal (see {@link #noteApplied}); the oldest goals make room. */
    private final Map<Pos, List<Section>> applied = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Pos, List<Section>> e) {
            return size() > 16;
        }
    };

    public synchronized List<Section> sections() {
        return List.copyOf(sections);
    }

    public synchronized boolean isEmpty() {
        return sections.isEmpty();
    }

    /**
     * Adds a remembered route (its sections, from {@link Sectioner}). Each new section replaces the older ones of
     * the same kind it overlaps, so walking the same tree twice keeps one climb. Returns the sections as stored.
     */
    public synchronized List<Section> add(List<Section> route) {
        if (route.isEmpty()) return List.of();
        int id = ++lastRoute;
        List<Section> out = new ArrayList<>();
        for (Section s : route) {
            sections.removeIf(old -> old.route() != id && old.kind() == s.kind() && overlaps(s, old));
            Section t = s.withRoute(id);
            sections.add(t);
            out.add(t);
        }
        shown.retainAll(sections);
        changed = true;
        return out;
    }

    /**
     * Adds the route #path found and showed, so the #goto after it plans along it. It isn't walked yet, so it stays
     * out of the file: the next shown route replaces it, and walking it replaces it with the walked sections.
     * Sections that overlap one already remembered are left out. Returns the sections added.
     */
    public synchronized List<Section> addShown(List<Section> route) {
        sections.removeAll(shown);
        shown.clear();
        int id = ++lastRoute;
        for (Section s : route) {
            if (sections.stream().anyMatch(old -> old.kind() == s.kind() && overlaps(s, old))) continue;
            Section t = s.withRoute(id);
            sections.add(t);
            shown.add(t);
        }
        return List.copyOf(shown);
    }

    /** More than {@link #OVERLAP} of a's positions are within a block of one of b's. */
    static boolean overlaps(Section a, Section b) {
        int near = 0;
        for (Pos p : a.at())
            for (Pos q : b.at())
                if (p.near(q, 1)) {
                    near++;
                    break;
                }
        return near > OVERLAP * a.at().size();
    }

    /** Forgets everything; returns how many sections there were. */
    public synchronized int forget() {
        int n = sections.size();
        sections.clear();
        shown.clear();
        changed |= n > 0;
        return n;
    }

    /** Forgets the sections with a position within r blocks of x y z; returns how many. */
    public synchronized int forgetNear(double x, double y, double z, double r) {
        int before = sections.size();
        sections.removeIf(s -> s.at().stream().anyMatch(p -> {
            double dx = p.x() + 0.5 - x, dy = p.y() - y, dz = p.z() + 0.5 - z;
            return dx * dx + dy * dy + dz * dz <= r * r;
        }));
        shown.retainAll(sections);
        changed |= sections.size() != before;
        return before - sections.size();
    }

    /** Drops a section whose blocks are gone (see GuideMap). */
    public synchronized void drop(Section s) {
        shown.remove(s);
        changed |= sections.remove(s);
    }

    /** The planner found these sections apply to a goal (see GuideMap.applicable): kept for drawing them. */
    public synchronized void noteApplied(Pos goal, List<Section> sections) {
        applied.put(goal, List.copyOf(sections));
    }

    /** The sections that applied to this goal when it was last planned for, still remembered; empty if none. */
    public synchronized List<Section> applied(Pos goal) {
        List<Section> out = new ArrayList<>(applied.getOrDefault(goal, List.of()));
        out.retainAll(sections);
        return out;
    }

    /**
     * Whether a path (feet positions, a point a tick) stands in two or more blocks of one of the sections: the route
     * leans on that section.
     */
    public static boolean follows(List<double[]> path, List<Section> sections) {
        if (path == null || sections.isEmpty()) return false;
        Set<Pos> on = new HashSet<>();
        for (double[] e : path) on.add(new Pos((int) Math.floor(e[0]), (int) Math.floor(e[1]), (int) Math.floor(e[2])));
        for (Section sec : sections) {
            int n = 0;
            for (Pos q : sec.at()) if (on.contains(q) && ++n >= 2) return true;
        }
        return false;
    }

    /** Whether the sections changed since the last call: then the file needs writing. */
    public synchronized boolean takeChanged() {
        boolean c = changed;
        changed = false;
        return c;
    }

    /** Reads a memory file; a file that isn't there is an empty memory. */
    public static RouteMemory read(Path file) throws IOException {
        RouteMemory m = new RouteMemory();
        if (!Files.exists(file)) return m;
        int line = 0;
        for (String l : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            line++;
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            try {
                String[] t = l.split("\\s+");
                int route = Integer.parseInt(t[2]);
                Pos most = new Pos(Integer.parseInt(t[4]), Integer.parseInt(t[5]), Integer.parseInt(t[6]));
                List<Pos> at = new ArrayList<>();
                for (int k = 7; k + 2 < t.length; k += 3)
                    at.add(new Pos(Integer.parseInt(t[k]), Integer.parseInt(t[k + 1]), Integer.parseInt(t[k + 2])));
                if (at.isEmpty()) continue;
                m.sections.add(new Section(Kind.of(t[0]), Integer.parseInt(t[1]), route, at, most, LocalDate.parse(t[3])));
                m.lastRoute = Math.max(m.lastRoute, route);
            } catch (RuntimeException e) {
                throw new IOException(file + " line " + line + ": " + e.getMessage(), e);
            }
        }
        return m;
    }

    /** Writes the memory file (through a temporary file, so a crash never leaves half of one). */
    public synchronized void write(Path file) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# MinePather route memory: one section per line").append('\n');
        sb.append("# kind number route walked, the block stood on most (x y z), then the positions in walking order").append('\n');
        for (Section s : sections) {
            if (shown.contains(s)) continue;
            sb.append(s.kind().id).append(' ').append(s.number()).append(' ').append(s.route()).append(' ').append(s.walked())
                    .append(' ').append(s.most());
            for (Pos p : s.at()) sb.append(' ').append(p);
            sb.append('\n');
        }
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, sb, StandardCharsets.UTF_8);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
