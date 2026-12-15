package io.github.svgbml.minepather.core.physics;

/** The player's body, in blocks: the numbers the planner's checks share with the physics. */
public final class Body {
    private Body() {}

    /** Width (and depth) of the standing body. */
    public static final double WIDTH = 0.6;
    /** Half the width: a centre this far past a block's edge no longer stands on it. */
    public static final double HALF = 0.3;
    /** Height of the standing body. */
    public static final double HEIGHT = 1.8;
    /** Height of the swimming (and crawling) body: Pose.SWIMMING. */
    public static final double SWIM_HEIGHT = 0.6;
    /** Height of the sneaking body (1.14+): the room a sneaking head needs. */
    public static final double SNEAK_HEIGHT = 1.5;
    /**
     * The top of the standing body less a hair: the highest y the body fills, so the blocks a standing body touches
     * run from floor(feet) to floor(feet + CROUCH_EYE), and a block that starts exactly at 1.8 up is not among them.
     */
    public static final double CROUCH_EYE = 1.79;
    /** The highest step walked up without a jump (also how far up a landing may be and still count as level). */
    public static final double STEP = 0.6;
}
