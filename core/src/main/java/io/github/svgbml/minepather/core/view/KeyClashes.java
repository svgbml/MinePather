package io.github.svgbml.minepather.core.view;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Which of MinePather's keys share their key with another key binding, so a press does two things. */
public final class KeyClashes {
    /** The key string of an unbound key binding (KeyMapping.saveString()). */
    public static final String UNBOUND = "key.keyboard.unknown";

    /** A key binding: its name as shown, its key (KeyMapping.saveString()) and whether it is one of MinePather's. */
    public record Bind(String name, String key, boolean mine) {}

    /** A key that one of MinePather's bindings shares: the names on it, MinePather's first. */
    public record Clash(String key, List<String> names) {}

    private KeyClashes() {}

    /**
     * The keys where at least one of MinePather's bindings shares the key with any other binding, in the order of
     * MinePather's bindings. Unbound keys never clash, and other bindings on one key among themselves aren't counted.
     */
    public static List<Clash> of(List<Bind> binds) {
        Map<String, List<String>> mine = new LinkedHashMap<>();
        Map<String, List<String>> others = new LinkedHashMap<>();
        for (Bind b : binds) {
            if (b.key() == null || b.key().equals(UNBOUND)) continue;
            (b.mine() ? mine : others).computeIfAbsent(b.key(), k -> new ArrayList<>()).add(b.name());
        }
        List<Clash> out = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : mine.entrySet()) {
            List<String> rest = others.getOrDefault(e.getKey(), Collections.emptyList());
            if (e.getValue().size() + rest.size() < 2) continue;
            List<String> names = new ArrayList<>(e.getValue());
            names.addAll(rest);
            out.add(new Clash(e.getKey(), Collections.unmodifiableList(names)));
        }
        return out;
    }
}
