package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.svgbml.minepather.core.plan.PortalLegs.Link;
import io.github.svgbml.minepather.core.plan.PortalLegs.Portal;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.svgbml.minepather.core.plan.PortalLegs.NETHER;
import static io.github.svgbml.minepather.core.plan.PortalLegs.OVERWORLD;
import static org.junit.jupiter.api.Assertions.*;

/** Portals remembered per world, and which ones lead to which. */
class KnownPortalsTest {
    private static final Portal A = new Portal(OVERWORLD, 812, 63, -1590), B = new Portal(NETHER, 101, 70, -199),
            C = new Portal(OVERWORLD, -5, 70, 9);

    @Test
    void roundTrip() {
        KnownPortals k = KnownPortals.read(new JsonObject());
        k.saw("world:a", C);
        k.link("world:a", A, B);
        k.saw("server:b", B);
        JsonObject o = new JsonObject();
        k.write(o);
        String text = o.toString();
        assertTrue(text.contains("\"portals\""), text);
        KnownPortals r = KnownPortals.read(JsonParser.parseString(text).getAsJsonObject());
        assertEquals(List.of(C, A, B), r.seen("world:a"));
        assertEquals(List.of(new Link(A, B), new Link(B, A)), r.links("world:a"));
        assertEquals(List.of(B), r.seen("server:b"));
        assertEquals(List.of(), r.links("server:b"));
        assertEquals(List.of(), r.seen("world:none"));
        JsonObject again = new JsonObject();
        r.write(again);
        assertEquals(text, again.toString());
    }

    @Test
    void readsTheOldFormat() {
        assertEquals(List.of(), KnownPortals.read(new JsonObject()).seen("world:a"));
        String text = "{\"portals\": {\"world:list\": [1, 2],"
                + " \"world:a\": {\"seen\": [[\"minecraft:overworld\", 812, 63, -1590], [\"minecraft:the_nether\", 101, 70], 5,"
                + " [\"minecraft:overworld\", -5, 70, 9]],"
                + " \"links\": [[\"minecraft:overworld\", 812, 63, -1590, \"minecraft:the_nether\", 101, 70],"
                + " [\"minecraft:overworld\", 812, 63, -1590, \"minecraft:the_nether\", 101, 70, -199]]}}}";
        KnownPortals k = KnownPortals.read(JsonParser.parseString(text).getAsJsonObject());
        assertEquals(List.of(), k.seen("world:list"));
        assertEquals(List.of(A, C, B), k.seen("world:a"));
        assertEquals(List.of(new Link(A, B), new Link(B, A)), k.links("world:a"));
        KnownPortals bad = KnownPortals.read(JsonParser.parseString("{\"portals\": 3}").getAsJsonObject());
        assertEquals(List.of(), bad.seen("world:a"));
    }

    @Test
    void keepsOneCopyOfAPortal() {
        KnownPortals k = KnownPortals.read(new JsonObject());
        k.saw("world:a", A);
        k.saw("world:a", new Portal(OVERWORLD, 813, 64, -1592)); // the same frame, seen from elsewhere
        k.saw("world:a", new Portal(NETHER, 812, 63, -1590)); // another dimension: another portal
        k.saw("world:a", new Portal(OVERWORLD, 815, 63, -1590)); // 3 off: another portal
        assertEquals(List.of(A, new Portal(NETHER, 812, 63, -1590), new Portal(OVERWORLD, 815, 63, -1590)), k.seen("world:a"));
    }

    @Test
    void linksGoBothWays() {
        KnownPortals k = KnownPortals.read(new JsonObject());
        k.link("world:a", A, B);
        k.link("world:a", new Portal(NETHER, 100, 70, -198), new Portal(OVERWORLD, 811, 63, -1590)); // the same pair back
        assertEquals(List.of(A, B), k.seen("world:a"));
        assertEquals(List.of(new Link(A, B), new Link(B, A)), k.links("world:a"));
        k.link("world:a", C, B);
        assertEquals(List.of(new Link(A, B), new Link(B, A), new Link(C, B), new Link(B, C)), k.links("world:a"));
    }

    @Test
    void capsAWorld() {
        KnownPortals k = KnownPortals.read(new JsonObject());
        k.link("world:a", new Portal(OVERWORLD, 0, 64, 0), new Portal(NETHER, 0, 64, 0));
        for (int i = 1; i < KnownPortals.MAX; i++) k.saw("world:a", new Portal(OVERWORLD, 10 * i, 64, 0));
        List<Portal> seen = k.seen("world:a");
        assertEquals(KnownPortals.MAX, seen.size());
        // the oldest went first, and its link with it
        assertFalse(seen.contains(new Portal(OVERWORLD, 0, 64, 0)));
        assertTrue(seen.contains(new Portal(NETHER, 0, 64, 0)));
        assertEquals(new Portal(OVERWORLD, 10 * (KnownPortals.MAX - 1), 64, 0), seen.get(seen.size() - 1));
        assertEquals(List.of(), k.links("world:a"));
        k.saw("server:b", A);
        assertEquals(List.of(A), k.seen("server:b"));
    }
}
