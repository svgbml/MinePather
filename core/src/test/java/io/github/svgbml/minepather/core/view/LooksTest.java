package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LooksTest {
    @Test
    void widthIsBounded() {
        assertEquals(0.08, Looks.DEFAULT.with("width", "0.08").width(), 1e-9);
        assertEquals(0.32, Looks.DEFAULT.with("width", "0.32").width(), 1e-9);
        assertEquals(0.2, Looks.DEFAULT.with("width", "0.2").width(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("width", "0.07"));
        assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("width", "0.33"));
        assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("width", "NaN"));
    }

    @Test
    void lengthAllIsZero() {
        Looks l = Looks.DEFAULT.with("length", "16");
        assertEquals(16, l.length());
        assertEquals(0, l.with("length", "all").length());
        assertEquals("all", Looks.DEFAULT.get("length"));
        assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("length", "7"));
        assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("length", "257"));
    }

    @Test
    void unknownNameFails() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("colour", "red"));
        assertTrue(e.getMessage().contains("width"), e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.get("colour"));
    }

    @Test
    void badValueFailsWithItsHelp() {
        assertEquals("width: 0.08 to 0.32",
                assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("width", "9")).getMessage());
        assertEquals(Looks.help("dashed"),
                assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("dashed", "yes")).getMessage());
        assertEquals(Looks.help("scheme"),
                assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("scheme", "rainbow")).getMessage());
        assertEquals(Looks.help("tint"),
                assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("tint", "red")).getMessage());
        assertEquals(Looks.help("ghost"),
                assertThrows(IllegalArgumentException.class, () -> Looks.DEFAULT.with("ghost", "sheet")).getMessage());
        for (String n : Looks.NAMES) assertTrue(Looks.help(n).startsWith(n + ": "), n);
    }

    @Test
    void everyValueReadsBack() {
        Looks changed = new Looks(0.24, true, true, true, Palette.Scheme.COLOUR_BLIND, 64, true, false, "gold", true, true,
                false, false, false, false, false, false);
        for (Looks l : new Looks[]{Looks.DEFAULT, changed}) {
            for (String n : Looks.NAMES) assertEquals(l, l.with(n, l.get(n)), n);
            Looks rebuilt = Looks.DEFAULT;
            for (String n : Looks.NAMES) rebuilt = rebuilt.with(n, l.get(n));
            assertEquals(l, rebuilt);
        }
        // every field of changed differs from the default, so the round trip checks them all
        for (String n : Looks.NAMES) assertNotEquals(Looks.DEFAULT.get(n), changed.get(n), n);
    }

    @Test
    void defaultsAreThePlanned() {
        Looks d = Looks.DEFAULT;
        assertEquals(0.16, d.width(), 1e-9);
        assertFalse(d.dashed() || d.arrows() || d.flow() || d.throughWalls() || d.walls());
        assertEquals(Palette.Scheme.DEFAULT, d.scheme());
        assertEquals(0, d.length());
        assertTrue(d.ghostSkin());
        // the breadcrumbs are recorded (for #back) but not drawn unless asked
        assertFalse(d.trail());
        assertEquals("false", d.get("trail"));
        assertTrue(d.beam() && d.lights() && d.glow() && d.labels() && d.trajectory() && d.voids());
        assertEquals("white", d.tint());
        assertEquals(0xFFFFFFFF, d.tintArgb());
        assertEquals(0xFFFFAA00, d.with("tint", "gold").tintArgb());
        assertEquals("0.16", d.get("width"));
        assertEquals("skin", d.get("ghost"));
    }

    @Test
    void booleansIgnoreCase() {
        assertTrue(Looks.DEFAULT.with("dashed", "TRUE").dashed());
        assertFalse(Looks.DEFAULT.with("dashed", "true").with("dashed", "False").dashed());
    }
}
