package io.github.svgbml.minepather.core.plan;

/** How far the planner's checks look along a fall. */
final class Falls {
    private Falls() {}

    /** A fall that hurts nothing (into water, onto slime or a soft block) may be any height the world has. */
    static final double SCAN_DOWN = 384;
    /** Beyond the drop setting, no fall or bounce is counted higher than this. */
    static final double SCAN_UP = 64;
}
