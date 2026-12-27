package io.github.svgbml.minepather.core.lab;

import java.util.Random;

/**
 * Java's own random numbers, by the algorithm java.util.Random documents. TeaVM's Random draws others, and a seed must
 * give the course #generate gives for it.
 */
final class JavaRandom extends Random {
    private long state;

    JavaRandom(long seed) {
        state = (seed ^ 0x5DEECE66DL) & (1L << 48) - 1;
    }

    private int bits(int n) {
        state = state * 0x5DEECE66DL + 0xBL & (1L << 48) - 1;
        return (int) (state >>> 48 - n);
    }

    @Override
    public int nextInt(int bound) {
        if (bound <= 0) throw new IllegalArgumentException("bound must be positive");
        int r = bits(31), m = bound - 1;
        if ((bound & m) == 0) return (int) (bound * (long) r >> 31);
        for (int u = r; u - (r = u % bound) + m < 0; u = bits(31)) ;
        return r;
    }
}
