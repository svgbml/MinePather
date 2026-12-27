package io.github.svgbml.minepather.core.lab;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JavaRandomTest {
    @Test
    void drawsWhatJavaDraws() {
        for (long seed : new long[]{0, 1, 42, -7, Integer.MAX_VALUE, Long.MIN_VALUE}) {
            Random java = new Random(seed), ours = new JavaRandom(seed);
            for (int i = 0; i < 2000; i++) {
                int bound = 1 + i % 40;
                assertEquals(java.nextInt(bound), ours.nextInt(bound), "seed " + seed + ", draw " + i);
            }
            assertEquals(java.nextInt(Integer.MAX_VALUE - 5), ours.nextInt(Integer.MAX_VALUE - 5));
        }
    }
}
