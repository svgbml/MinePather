package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlanStatusTest {

    /** Each status next to the text the chat and the lab showed before statuses were an enum. */
    @Test
    void textsMatchTheOldStrings() {
        Map<Plan.Status, String> old = new EnumMap<>(Plan.Status.class);
        old.put(Plan.Status.FOUND, "found");
        old.put(Plan.Status.FOUND_NO_STOP, "found (can't stop in the goal block)");
        old.put(Plan.Status.ALREADY_THERE, "already there");
        old.put(Plan.Status.TELEPORTED, "teleported");
        old.put(Plan.Status.EFFECTS_CHANGED, "effects changed");
        old.put(Plan.Status.PARTIAL_EDGE, "partial (edge of the searched area)");
        old.put(Plan.Status.PARTIAL_NEAR_GOAL, "partial (near a goal nothing connects to)");
        old.put(Plan.Status.PARTIAL_HELD_BACK, "partial (held back from a pit: can't make 1 2 3 -> 4 5 6)");
        old.put(Plan.Status.PARTIAL_TIME, "partial (time limit)");
        old.put(Plan.Status.PARTIAL_CLOSEST, "partial (closest reachable)");
        old.put(Plan.Status.NO_ROUTE, "no route: nothing connects to the goal");
        old.put(Plan.Status.NO_ROUTE_ONLY_NEAR, "no route: nothing connects to the goal, only near it");
        old.put(Plan.Status.NO_PROGRESS, "no progress within the time limit");
        old.put(Plan.Status.NO_ROUTE_FOUND, "no route found");
        old.put(Plan.Status.FAILED, "the parts didn't join up");
        old.put(Plan.Status.NOT_JOINED, "can't join the found path here");
        old.put(Plan.Status.LEVER, "partial (to the lever of a door)");
        old.put(Plan.Status.ITEM, "partial (to use an item)");
        for (Plan.Status s : Plan.Status.values()) {
            String detail = s == Plan.Status.PARTIAL_HELD_BACK ? "1 2 3 -> 4 5 6" : null;
            assertEquals(old.get(s), Plan.failed(s, detail, 0, 0).text(), s.name());
        }
    }

    @Test
    void theOldPrefixesMatchTheHelpers() {
        for (Plan.Status s : Plan.Status.values()) {
            assertEquals(s.message.startsWith("no route"), s.noRoute(), s.name());
            assertEquals(s.message.startsWith("no route: nothing connects"), s.nothingConnects(), s.name());
        }
    }
}
