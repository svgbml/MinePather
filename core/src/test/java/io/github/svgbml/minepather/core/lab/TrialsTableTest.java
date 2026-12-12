package io.github.svgbml.minepather.core.lab;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrialsTableTest {
    @Test
    void controlsGetATableOfTheirOwnAndStayOutOfTheSuccessRate() {
        List<String> t = Trials.table(List.of(new Trials.Row("01-walk", 100, 100),
                new Trials.Row("02-gap", 100, 50), Trials.Row.control("07-5b", 100, 0), Trials.Row.control("38-too-high", 100, 3)));
        String all = String.join("\n", t);
        assertTrue(all.contains("| **total** | 200 | 150 | 75% |"), all);
        assertTrue(all.indexOf("| 07-5b | 100 | 0 | fails, as it should |") > all.indexOf("**total**"), all);
        // a control that gets made is a bug in the physics or the planner
        assertTrue(all.contains("| 38-too-high | 100 | 3 | MADE 3 times: a bug |"), all);
    }

    @Test
    void noControlTableWithoutControls() {
        String all = String.join("\n", Trials.table(List.of(new Trials.Row("01-walk", 10, 10), new Trials.Row("02-gap", 10, 5))));
        assertFalse(all.contains("control"), all);
        assertTrue(all.contains("| **total** | 20 | 15 | 75% |"), all);
    }
}
