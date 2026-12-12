package io.github.svgbml.minepather.core.physics;

/**
 * Where player movement differs between Minecraft versions. {@link PlayerSim} is the 1.20.1 code; these switches
 * give the other versions' behaviour. Each was found by comparing the game's own code of every supported version with
 * 1.20.1. The mod sets {@link #current} once, for the version it runs in; the lab uses 1.20.1, or the version in the system property minepather.mc.
 */
public final class MoveRules {
    /** The rules every new {@link PlayerSim} takes. */
    public static volatile MoveRules current = of(System.getProperty("minepather.mc", "1.20.1"));

    public final String version;
    /** 1.20+: friction, speed and jump factor come from the block you stand on, not the one under your centre. */
    final boolean supportingBlock;
    /** Before 1.19.4: air acceleration uses the sprint state of the tick before. */
    final boolean airSpeedLags;
    /** 1.18.2 to 1.19.2: sprinting air acceleration is 0.02F + 0.006F (elsewhere 0.025999999F). */
    final float sprintAirSpeed;
    /** Before 1.18: any wall contact stops a sprint, not only a head-on one. */
    final boolean anyHitStopsSprint;
    /** Before 1.18: after hitting walls on both axes the x velocity is kept. */
    final boolean oldWallStop;
    /** Before 1.18: fall distance is summed in double. */
    final boolean fallInDouble;
    /** Before 1.19: sneaking holds you at the edge also while you rise. */
    final boolean backOffRising;
    /** Before 1.19.4: blocks you are inside (cobweb, honey...) count only past 0.001 of overlap. */
    final double insideInset;
    /** 1.17 to 1.19.4: jump boost is added to the jump in double. */
    final boolean jumpBoostDouble;
    /** 1.20.5+: the sneak edge test looks only under the feet, and the sprint-jump boost is in double. */
    final boolean feetProbe, sprintBoostDouble;
    /** 1.20.5+: under water means water above the eyes, without the 0.111 offset. */
    final boolean eyeNoOffset;
    /** 1.21+: step-up tries the heights of the blocks around you, lowest first, from where you land. */
    final boolean newStepUp;
    /** 1.21.2 to 1.21.4: crouching, using an item or blindness stop a sprint at once. */
    final boolean slowStopsSprint;
    /** 1.21.2 to 1.21.4: the client counts no fall distance, so the sneak edge test sees none. */
    final boolean clientNoFall;
    /** 1.21.2+: slime takes all fall damage away, sneaking or not. */
    final boolean slimeNoDamage;
    /** 1.21.2+: blocks act on you (slime, honey, cobweb...) after the whole move, gravity and drag included. */
    final boolean effectsAfterTravel;
    /** 1.21.2+: slow falling's gravity looks at the velocity after the move. */
    final boolean gravityAfterMove;
    /** 1.21.2+: a move shorter than 1e-7 still happens when nothing blocked it. */
    final boolean tinyMoves;
    /** 1.21.5+: fall distance counts the landing tick and damage rounds down (floor(fd + 1e-6 - 3)). */
    final boolean newFallDamage;
    /** 1.21.5+: horizontal speed under 0.003 stops both x and z together. */
    final boolean jointCutoff;
    /** 1.21.5+: the keys become a normalized vector, scaled, then mapped to a square (diagonals change a little). */
    final boolean newInput;
    /** 1.21.5+: the sneak edge probe is 1e-7 narrower and 1e-7 deep instead of 1e-5. */
    final boolean probeInset;
    /** 1.21.11+: sine and cosine take a double angle. */
    final boolean sinDouble;

    private MoveRules(String version) {
        this.version = version;
        int v = number(version);
        supportingBlock = v >= 2000;
        airSpeedLags = v < 1904;
        sprintAirSpeed = v >= 1800 && v < 1904 ? 0.02F + 0.006F : 0.025999999F;
        anyHitStopsSprint = v < 1800;
        oldWallStop = v < 1800;
        fallInDouble = v < 1800;
        backOffRising = v < 1900;
        insideInset = v < 1904 ? 0.001 : 1.0E-7;
        jumpBoostDouble = v >= 1700 && v < 2000;
        feetProbe = v >= 2005;
        sprintBoostDouble = v >= 2005;
        eyeNoOffset = v >= 2005;
        newStepUp = v >= 2100;
        slowStopsSprint = v >= 2102 && v < 2105;
        clientNoFall = v >= 2102 && v < 2105;
        slimeNoDamage = v >= 2102;
        effectsAfterTravel = v >= 2102;
        gravityAfterMove = v >= 2102;
        tinyMoves = v >= 2102;
        newFallDamage = v >= 2105;
        jointCutoff = v >= 2105;
        newInput = v >= 2105;
        probeInset = v >= 2105;
        sinDouble = v >= 2111;
    }

    /** The rules of a Minecraft version such as "1.21.4"; versions past the newest known one get its rules. */
    public static MoveRules of(String version) {
        return new MoveRules(version);
    }

    /** "1.21.4" -> 2104, "1.16.5" -> 1605, "1.20" -> 2000. */
    static int number(String version) {
        String[] p = version.split("[^0-9]+");
        int i = p.length > 0 && p[0].isEmpty() ? 1 : 0;
        if (p.length <= i || !p[i].equals("1")) return 9999; // 26.x and later: the newest rules
        int minor = p.length > i + 1 ? Integer.parseInt(p[i + 1]) : 20;
        int patch = p.length > i + 2 ? Integer.parseInt(p[i + 2]) : 0;
        return minor * 100 + patch;
    }

    @Override
    public String toString() {
        return "movement of " + version;
    }
}
