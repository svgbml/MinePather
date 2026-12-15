package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static io.github.svgbml.minepather.core.view.Palette.Scheme.COLOUR_BLIND;
import static io.github.svgbml.minepather.core.view.Palette.Scheme.DEFAULT;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaletteTest {
    private static float[] rgb(int hex) {
        return new float[]{(hex >> 16 & 255) / 255f, (hex >> 8 & 255) / 255f, (hex & 255) / 255f};
    }

    @Test
    void defaultIsYellowToRed() {
        // the colours PathRender drew before the schemes
        assertArrayEquals(new float[]{0.33f, 0.85f, 1f}, Palette.walk(DEFAULT), 1e-6f);
        assertArrayEquals(new float[]{1f, 0.9f, 0.2f}, Palette.jump(DEFAULT, 0), 1e-6f);
        assertArrayEquals(new float[]{1f, 0.2f, 0.2f}, Palette.jump(DEFAULT, 1), 1e-6f);
        assertArrayEquals(new float[]{1f, 0.55f, 0.2f}, Palette.jump(DEFAULT, 0.5), 1e-6f);
        assertArrayEquals(new float[]{0.33f, 1f, 0.4f}, Palette.goal(DEFAULT), 1e-6f);
        assertArrayEquals(new float[]{1f, 0.85f, 0.25f}, Palette.checkpoint(DEFAULT), 1e-6f);
        assertArrayEquals(Palette.goal(DEFAULT), Palette.good(DEFAULT), 1e-6f);
        assertArrayEquals(Palette.jump(DEFAULT, 1), Palette.bad(DEFAULT), 1e-6f);
        // out of range is clamped
        assertArrayEquals(Palette.jump(DEFAULT, 1), Palette.jump(DEFAULT, 3), 1e-6f);
    }

    @Test
    void colourBlindIsOkabeItoBlueToOrange() {
        assertArrayEquals(rgb(0x0072B2), Palette.jump(COLOUR_BLIND, 0), 1e-6f);
        assertArrayEquals(rgb(0xE69F00), Palette.jump(COLOUR_BLIND, 1), 1e-6f);
        assertArrayEquals(rgb(0x009E73), Palette.goal(COLOUR_BLIND), 1e-6f);
        assertArrayEquals(rgb(0xF0E442), Palette.checkpoint(COLOUR_BLIND), 1e-6f);
        assertArrayEquals(rgb(0x56B4E9), Palette.good(COLOUR_BLIND), 1e-6f);
        assertArrayEquals(rgb(0xD55E00), Palette.bad(COLOUR_BLIND), 1e-6f);
        assertArrayEquals(new float[]{0.85f, 0.85f, 0.85f}, Palette.walk(COLOUR_BLIND), 1e-6f);
    }

    @Test
    void walkingStandsApartFromEveryJump() {
        for (Palette.Scheme s : Palette.Scheme.values()) {
            float[] w = Palette.walk(s);
            for (int k = 0; k <= 10; k++) {
                float[] j = Palette.jump(s, k / 10.0);
                double d = Math.sqrt(Math.pow(w[0] - j[0], 2) + Math.pow(w[1] - j[1], 2) + Math.pow(w[2] - j[2], 2));
                assertTrue(d >= 0.3, s + " at " + k / 10.0 + ": " + d);
            }
        }
    }

    @Test
    void schemeReadsBothSpellings() {
        assertEquals(DEFAULT, Palette.scheme("default"));
        assertEquals(COLOUR_BLIND, Palette.scheme("colour-blind"));
        assertEquals(COLOUR_BLIND, Palette.scheme("color-blind"));
        assertEquals(COLOUR_BLIND, Palette.scheme("colourblind"));
        assertEquals(COLOUR_BLIND, Palette.scheme("Colour-Blind"));
        assertNull(Palette.scheme("rainbow"));
        assertEquals("colour-blind", Palette.name(COLOUR_BLIND));
        assertEquals("default", Palette.name(DEFAULT));
    }

    @Test
    void argbSetsTheAlphaByte() {
        assertEquals(0xFFFF3333, Palette.argb(new float[]{1f, 0.2f, 0.2f}));
        assertEquals(0xFF000000, Palette.argb(new float[]{0, 0, 0}));
    }
}
