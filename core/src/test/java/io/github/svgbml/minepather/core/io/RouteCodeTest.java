package io.github.svgbml.minepather.core.io;

import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;
import io.github.svgbml.minepather.core.plan.Goal;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.DeflaterOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteCodeTest {
    private static final String OVERWORLD = "minecraft:overworld";

    private static List<Pos> line(int x, int y, int z, int dx, int dy, int dz, int n) {
        List<Pos> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new Pos(x + i * dx, y + i * dy, z + i * dz));
        return out;
    }

    /** One section of every kind, with negative coordinates, most inside and (once) outside the positions. */
    private static List<Section> sections() {
        LocalDate d = LocalDate.of(2026, 12, 3);
        List<Pos> ground = line(-120, 64, -3000, 1, 0, -1, 12);
        List<Pos> up = line(-5, -40, 7, 0, 1, 0, 9);
        List<Pos> across = List.of(new Pos(3, 70, 3), new Pos(4, 71, 3), new Pos(6, 71, 2), new Pos(9, 73, -1));
        List<Pos> platform = line(30000, 200, -30000, -1, 0, 0, 5);
        List<Pos> top = List.of(new Pos(0, 0, 0));
        return List.of(
                new Section(Kind.GROUND, 1, 7, ground, ground.get(5), d, List.of()),
                new Section(Kind.UP_CLIMB, 1, 7, up, up.get(8), d.minusDays(400), List.of()),
                new Section(Kind.ACROSS_CLIMB, 2, 9, across, new Pos(5, 71, 3), d, List.of()),
                new Section(Kind.PLATFORM, 1, 9, platform, platform.get(0), LocalDate.of(1969, 7, 20), List.of()),
                new Section(Kind.TOP_PLATFORM, 0, 9, top, top.get(0), d, List.of()));
    }

    private static Section asDecoded(Section s) {
        return new Section(s.kind(), s.number(), 0, s.at(), s.most(), s.walked());
    }

    @Test
    void roundTrip() {
        List<Goal> legs = List.of(new Goal.Block(-10, -60, 2000), new Goal.Block(5, 64, -5), new Goal.Area(-3, 4, 10, -20));
        List<Section> secs = sections();
        // blocks are left out of the code: walking the route fills them in
        List<Section> withBlocks = new ArrayList<>(secs);
        withBlocks.set(4, secs.get(4).withBlocks(List.of("stone/air")));
        String code = RouteCode.encode(legs, withBlocks, OVERWORLD);
        assertTrue(code.startsWith("mp1:"), code);
        assertTrue(code.matches("mp1:[A-Za-z0-9_-]+"), code);
        RouteCode.Decoded d = RouteCode.decode("  " + code + "\n");
        assertEquals(legs, d.legs());
        assertEquals(secs.stream().map(RouteCodeTest::asDecoded).toList(), d.sections());
        assertEquals(OVERWORLD, d.dimension());
        for (Goal last : List.of(new Goal.Height(-12), new Goal.Surface(), new Goal.Block(1, 2, 3), new Goal.Area(1, 1, 1, 1))) {
            RouteCode.Decoded e = RouteCode.decode(RouteCode.encode(List.of(new Goal.Block(0, 0, 0), last), List.of(), "minecraft:the_nether"));
            assertEquals(List.of(new Goal.Block(0, 0, 0), last), e.legs());
            assertEquals(List.of(), e.sections());
            assertEquals("minecraft:the_nether", e.dimension());
        }
        assertEquals("mymod:moon", RouteCode.decode(RouteCode.encode(List.of(new Goal.Surface()), List.of(), "mymod:moon")).dimension());
    }

    @Test
    void rejectsGarbage() {
        String valid = RouteCode.encode(List.of(new Goal.Block(5, 64, -5), new Goal.Block(100, 70, 200)), sections(), OVERWORLD);
        int mid = valid.length() / 2;
        String changed = valid.substring(0, mid) + (valid.charAt(mid) == 'A' ? 'B' : 'A') + valid.substring(mid + 1);
        String plain = "mp1:" + Base64.getUrlEncoder().withoutPadding().encodeToString("hello, this is not a route".getBytes(StandardCharsets.UTF_8));
        for (String bad : List.of("", "hello", "mp1:", "mp1:@@@", plain, valid.substring(0, mid), changed, "mp:abc", "mpx:abc")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(bad), bad);
            assertTrue(e.getMessage() != null && !e.getMessage().isEmpty());
        }
    }

    @Test
    void rejectsANewerCode() {
        String code = RouteCode.encode(List.of(new Goal.Block(5, 64, -5)), List.of(), OVERWORLD);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> RouteCode.decode("mp2:" + code.substring(4)));
        assertTrue(e.getMessage().contains("newer MinePather"), e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> RouteCode.decode("mp13:" + code.substring(4)));
    }

    @Test
    void aRouteWithoutSectionsFitsInChat() {
        String code = RouteCode.encode(List.of(new Goal.Block(1250, 70, -2200), new Goal.Block(-4021, 81, 3100),
                new Goal.Block(4100, 120, 3600), new Goal.Block(-12345, -50, 23456)), List.of(), OVERWORLD);
        assertTrue(code.length() < 100, code.length() + ": " + code);
        // "#import " and the code fit in a chat line (256 characters)
        assertTrue(("#import " + code).length() <= 256);
    }

    @Test
    void deltasKeepItShort() {
        List<Goal> legs = List.of(new Goal.Block(1250, 70, -2200));
        String without = RouteCode.encode(legs, List.of(), OVERWORLD);
        List<Pos> straight = line(1200, 70, -2200, 1, 0, 0, 50);
        String with = RouteCode.encode(legs, List.of(new Section(Kind.GROUND, 1, 3, straight, straight.get(20),
                LocalDate.of(2026, 12, 3))), OVERWORLD);
        assertTrue(with.length() - without.length() < 150, (with.length() - without.length()) + " characters more");
    }

    @Test
    void capsTheUnpackedSize() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DeflaterOutputStream z = new DeflaterOutputStream(bytes)) {
            z.write(new byte[RouteCode.MAX_BYTES + 1]);
        }
        String big = "mp1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(big));
        assertTrue(e.getMessage().contains("too big"), e.getMessage());
        // the counts are capped too, before anything is made of them
        List<Goal> many = new ArrayList<>();
        for (int i = 0; i <= RouteCode.MAX_LEGS; i++) many.add(new Goal.Block(i, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(RouteCode.encode(many, List.of(), OVERWORLD)));
        List<Section> lots = new ArrayList<>();
        for (int i = 0; i <= RouteCode.MAX_SECTIONS; i++)
            lots.add(new Section(Kind.GROUND, 1, 1, List.of(new Pos(i, 0, 0)), new Pos(i, 0, 0), LocalDate.of(2026, 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(RouteCode.encode(many.subList(0, 1), lots, OVERWORLD)));
        List<Section> long_ = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            List<Pos> at = line(0, i, 0, 1, 0, 0, RouteCode.MAX_POSITIONS / 3 + 1);
            long_.add(new Section(Kind.GROUND, 1, 1, at, at.get(0), LocalDate.of(2026, 1, 1)));
        }
        assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(RouteCode.encode(many.subList(0, 1), long_, OVERWORLD)));
    }

    @Test
    void aCheckpointMustBeABlock() {
        String code = RouteCode.encode(List.of(new Goal.Height(70), new Goal.Block(1, 2, 3)), List.of(), OVERWORLD);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(code));
        assertTrue(e.getMessage().contains("checkpoint"), e.getMessage());
        // a goal kind that isn't shared (the planner's own) doesn't decode
        String near = RouteCode.encode(List.of(new Goal.Near(1, 2, 3, 4.5)), List.of(), OVERWORLD);
        assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(near));
        assertThrows(IllegalArgumentException.class, () -> RouteCode.decode(RouteCode.encode(List.of(), List.of(), OVERWORLD)));
    }
}
