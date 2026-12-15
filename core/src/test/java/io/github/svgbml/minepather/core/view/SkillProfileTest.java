package io.github.svgbml.minepather.core.view;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillProfileTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    @Test
    void ratesPerKind() {
        SkillProfile p = new SkillProfile();
        for (int i = 0; i < 4; i++) p.add("4b", true, TODAY);
        p.add("neo", true, TODAY);
        p.add("neo", false, TODAY);
        p.add("neo", false, TODAY.minusDays(1));
        p.add("3+1", false, TODAY); // under SHOW_MIN tries: not shown
        List<SkillProfile.Rate> r = p.rates(TODAY, 30);
        assertEquals(2, r.size());
        assertEquals(new SkillProfile.Rate("neo", 1, 3), r.get(0)); // lowest share first
        assertEquals(new SkillProfile.Rate("4b", 4, 4), r.get(1));
        assertEquals(1 / 3.0, r.get(0).share(), 1e-9);
    }

    @Test
    void sevenAndThirtyDays() {
        SkillProfile p = new SkillProfile();
        for (int i = 0; i < 3; i++) p.add("hh", i > 0, TODAY.minusDays(10));
        assertEquals(1, p.rates(TODAY, 30).size());
        assertTrue(p.rates(TODAY, 7).isEmpty());
    }

    @Test
    void weakestNeedsFiveTries() {
        SkillProfile p = new SkillProfile();
        for (int i = 0; i < 4; i++) p.add("neo", false, TODAY);
        for (int i = 0; i < 5; i++) p.add("4b", i < 4, TODAY);
        assertEquals("4b", p.weakest(TODAY)); // neo is worse, but has only 4 tries
        p.add("neo", false, TODAY);
        assertEquals("neo", p.weakest(TODAY));
        SkillProfile old = new SkillProfile();
        for (int i = 0; i < 6; i++) old.add("neo", false, TODAY.minusDays(40));
        assertNull(old.weakest(TODAY));
    }

    @Test
    void dropsDaysPast90() {
        SkillProfile p = new SkillProfile();
        p.add("neo", true, TODAY.minusDays(91));
        p.add("neo", true, TODAY.minusDays(89));
        JsonObject o = new JsonObject();
        p.write(o, TODAY);
        JsonObject skills = o.getAsJsonObject("skills");
        assertEquals(1, skills.size());
        assertTrue(skills.has(TODAY.minusDays(89).toString()));
        assertEquals("[1,1]", skills.getAsJsonObject(TODAY.minusDays(89).toString()).get("neo").toString());
    }

    @Test
    void readsTheOldFormat() {
        assertTrue(SkillProfile.read(new JsonObject()).rates(TODAY, 90).isEmpty());
        JsonObject o = JsonParser.parseString("{\"skills\": {\"yesterday\": {\"neo\": [1, 2]}, \"2026-12-14\": "
                + "{\"neo\": [2, 3], \"4b\": \"lots\", \"hh\": [1], \"3+1\": [\"a\", 2]}, \"2026-12-13\": 7}}").getAsJsonObject();
        SkillProfile p = SkillProfile.read(o);
        assertEquals(List.of(new SkillProfile.Rate("neo", 2, 3)), p.rates(TODAY, 30));
        assertTrue(SkillProfile.read(JsonParser.parseString("{\"skills\": [1]}").getAsJsonObject()).rates(TODAY, 30).isEmpty());
    }
}
