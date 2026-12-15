package io.github.svgbml.minepather.core.lab;

import java.util.List;

/**
 * The parkour school's lessons (#school): one jump course station each, easiest first in the order of
 * {@code docs/PARKOUR_JUMPS.md}, with the name {@link JumpCheck} gives the jump and what to press.
 */
public final class Lessons {
    private Lessons() {
    }

    /** A lesson: its station's name, the kind of jump ({@link io.github.svgbml.minepather.core.plan.JumpKind}), what to do. */
    public record Lesson(String station, String kind, String text) {
    }

    public static final List<Lesson> ALL = List.of(
            new Lesson("walk-1", "walk", "Walk and jump over the gap: hold W and press space near the edge. A one-block gap needs no sprint."),
            new Lesson("2b", "2b", "Sprint and jump near the edge: hold W and sprint, then press space before the block ends."),
            new Lesson("step-up", "1+1", "Walk into the block and jump as you reach it: a full block up always takes a jump."),
            new Lesson("3b", "3b", "Sprint and jump at the very edge: hold W and sprint, press space on the last bit of the block."),
            new Lesson("2+1", "2+1", "Sprint and jump near the edge; the landing is a block higher, so jump a little earlier than for a flat 2b."),
            new Lesson("4-1", "4-1", "Sprint and jump at the edge: the landing is a block lower, and the extra fall time carries you the fourth block."),
            new Lesson("3x1", "3x1", "Face the landing's corner, then sprint and jump at the edge: a diagonal can cut the corner."),
            new Lesson("2x2", "2x2", "Face the landing block diagonally and sprint jump from the corner of the run-up."),
            new Lesson("slab", "2+0.5", "Sprint and jump onto the slab: half a block up plays like a slightly shorter flat jump."),
            new Lesson("trapdoor", "3+0.1875", "Sprint and jump at the edge onto the closed trapdoor: it is only a little higher than the floor."),
            new Lesson("3+0.5", "3+0.5", "Sprint and jump at the very edge onto the slab: half a block up takes most of a 3b's length."),
            new Lesson("stairs", "3+1", "Sprint and jump at the edge onto the stair: land on its low half or its step, a block up."),
            new Lesson("ladder", "ladder", "Walk into the ladder and hold W, or hold space, to climb; let go at the top and step off."),
            new Lesson("ladder-jump", "ladder", "Sprint jump into the ladder across the gap, then hold W or space to climb to the top."),
            new Lesson("pane", "2b", "Sprint and jump onto the glass pane: its top is thin, so land in its middle."),
            new Lesson("wall", "2+0.5", "Sprint and jump onto the wall post: it is half a block higher than a block, and narrow."),
            new Lesson("chain", "11b", "Three 3b jumps in a row: keep sprint and W held, and press space at each edge without stopping."),
            new Lesson("4b", "4b", "Sprint with the whole run-up and jump on the last tick at the edge: a 4b has almost no room to spare."),
            new Lesson("3+1", "3+1", "Sprint and jump at the very edge: a block up and three across is close to the longest jump up."),
            new Lesson("hh", "headhitter", "Under a ceiling two blocks up, sprint to the edge and jump right at it: the hit cuts the jump short."),
            new Lesson("tdhh", "headhitter", "Under the trapdoor ceiling each jump is only two ticks: sprint to the edge and jump on the last tick."),
            new Lesson("neo-1", "neo", "Sprint jump at an angle away from the wall, then strafe toward the landing and turn round the wall's end in the air."),
            new Lesson("neo-2", "neo", "As the neo, round a wall two blocks wide: jump out wider and turn later."),
            new Lesson("neup", "neo", "A neo whose landing is a block higher: jump from the very edge and turn round the wall early."),
            new Lesson("hh-momentum", "headhitter", "Under the ceiling, press jump every few ticks while sprinting: each hop adds speed for the long jump at the end."),
            new Lesson("5-2", "5-2", "Sprint with the whole run-up and jump at the very edge: the landing two blocks down gives the time for five."));

    /** The first lesson of that kind, or null. */
    public static Lesson forKind(String kind) {
        for (Lesson l : ALL) if (l.kind().equals(kind)) return l;
        return null;
    }

    /** The lesson's station as a build. */
    public static Build build(Lesson l) {
        return JumpCourse.station(l.station());
    }
}
