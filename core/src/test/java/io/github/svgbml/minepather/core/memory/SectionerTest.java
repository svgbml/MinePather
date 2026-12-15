package io.github.svgbml.minepather.core.memory;

import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Sectioner.How;
import io.github.svgbml.minepather.core.memory.Sectioner.Step;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Walks built by hand, split into the sections a player would name. */
class SectionerTest {
    static final LocalDate DAY = LocalDate.of(2026, 12, 12);

    /** Flat ground: feet at y 0. Nothing else, so every jump at height is over a gap. */
    static World ground() {
        return new World().fill(-10, -1, -10, 40, -1, 10, "stone");
    }

    /** A walk, built a step at a time; each position is stood on for two ticks. */
    static final class Walk {
        final List<Step> steps = new ArrayList<>();

        Walk to(How how, int x, int y, int z) {
            steps.add(new Step(x, y, z, how));
            steps.add(new Step(x, y, z, How.WALK));
            return this;
        }

        /** Walks along x to x2 (inclusive) at this height and z. */
        Walk walkX(int x1, int x2, int y, int z) {
            for (int x = x1; x <= x2; x++) to(How.WALK, x, y, z);
            return this;
        }
    }

    static List<Kind> kinds(List<Section> s) {
        return s.stream().map(Section::kind).toList();
    }

    static List<String> names(List<Section> s) {
        return s.stream().map(Section::name).toList();
    }

    @Test
    void treeToRoof() {
        Walk w = new Walk().walkX(0, 3, 0, 0)
                // up the tree, round its trunk
                .to(How.JUMP, 4, 1, 0).to(How.JUMP, 5, 2, 0).to(How.JUMP, 5, 3, 1)
                .to(How.JUMP, 4, 4, 1).to(How.JUMP, 4, 5, 0).to(How.JUMP, 5, 6, 0)
                // tree to tree onto the roof
                .to(How.JUMP, 8, 6, 0).to(How.JUMP, 11, 6, 0).to(How.JUMP, 14, 6, 0)
                .walkX(15, 19, 6, 0);
        List<Section> s = new Sectioner(ground()).sections(w.steps, DAY);
        assertEquals(List.of(Kind.GROUND, Kind.UP_CLIMB, Kind.ACROSS_CLIMB, Kind.TOP_PLATFORM), kinds(s), names(s).toString());
        assertEquals(List.of("ground1", "climb1", "climb2", "top platform"), names(s));
        assertEquals(new Section.Pos(5, 6, 0), s.get(1).end());
        assertEquals(DAY, s.get(0).walked());
    }

    @Test
    void ladderIsAnUpClimb() {
        Walk w = new Walk().walkX(0, 4, 0, 0);
        for (int y = 1; y <= 6; y++) w.to(How.CLIMB, 4, y, 0);
        w.walkX(5, 9, 6, 0);
        List<Section> s = new Sectioner(ground()).sections(w.steps, DAY);
        assertEquals(List.of(Kind.GROUND, Kind.UP_CLIMB, Kind.TOP_PLATFORM), kinds(s), names(s).toString());
    }

    @Test
    void swimmingUpIsAnUpClimb() {
        Walk w = new Walk().walkX(0, 2, 0, 0);
        for (int y = 1; y <= 5; y++) w.to(How.SWIM, 3, y, 0);
        w.walkX(4, 8, 5, 0);
        assertEquals(List.of(Kind.GROUND, Kind.UP_CLIMB, Kind.TOP_PLATFORM), kinds(new Sectioner(ground()).sections(w.steps, DAY)));
    }

    @Test
    void aSingleStepUpStaysInThePlatform() {
        Walk w = new Walk().walkX(0, 2, 0, 0)
                .to(How.JUMP, 3, 1, 0).to(How.JUMP, 4, 2, 1).to(How.JUMP, 4, 3, 0).to(How.JUMP, 3, 4, 0)
                .walkX(4, 6, 4, 0)
                .to(How.JUMP, 7, 5, 0) // one step up on the roof
                .walkX(8, 10, 5, 0);
        List<Section> s = new Sectioner(ground()).sections(w.steps, DAY);
        assertEquals(List.of(Kind.GROUND, Kind.UP_CLIMB, Kind.TOP_PLATFORM), kinds(s), names(s).toString());
        assertTrue(s.get(2).at().contains(new Section.Pos(7, 5, 0)));
    }

    @Test
    void hoppingAlongTheGroundIsWalking() {
        // sprint-jumping is the fastest way along a floor: no climb
        Walk w = new Walk().walkX(0, 1, 0, 0).to(How.JUMP, 5, 0, 0).to(How.JUMP, 9, 0, 0).walkX(10, 11, 0, 0);
        assertEquals(List.of(Kind.GROUND), kinds(new Sectioner(ground()).sections(w.steps, DAY)));
    }

    @Test
    void overAWallGivesTwoGrounds() {
        Walk w = new Walk().walkX(0, 3, 0, 0)
                .to(How.JUMP, 4, 1, 0).to(How.JUMP, 5, 2, 0).to(How.JUMP, 6, 3, 0)
                .walkX(7, 7, 3, 0)
                .walkX(9, 13, 0, 0); // dropped off the far side
        List<Section> s = new Sectioner(ground()).sections(w.steps, DAY);
        assertEquals(List.of("ground1", "climb1", "ground2"), names(s));
        assertEquals(Kind.UP_CLIMB, s.get(1).kind());
    }

    @Test
    void climbsAndPlatformsAreNumberedInWalkingOrder() {
        Walk w = new Walk().walkX(0, 2, 0, 0)
                .to(How.JUMP, 3, 1, 0).to(How.JUMP, 4, 2, 1).to(How.JUMP, 4, 3, 0)
                .walkX(5, 9, 3, 0) // a wide treetop
                .to(How.JUMP, 10, 4, 0).to(How.JUMP, 11, 5, 1).to(How.JUMP, 11, 6, 0)
                .walkX(12, 16, 6, 0);
        List<Section> s = new Sectioner(ground()).sections(w.steps, DAY);
        assertEquals(List.of("ground1", "climb1", "platform1", "climb2", "top platform"), names(s));
    }

    @Test
    void theMostStoodOnBlockIsKept() {
        Walk w = new Walk().walkX(0, 3, 0, 0);
        for (int k = 0; k < 10; k++) w.steps.add(new Step(2, 0, 0, How.WALK));
        assertEquals(new Section.Pos(2, 0, 0), new Sectioner(ground()).sections(w.steps, DAY).get(0).most());
    }

    @Test
    void aTeleportCutsTheWalkIntoTwoRoutes() {
        Walk w = new Walk().walkX(0, 3, 0, 0)
                .to(How.JUMP, 4, 1, 0).to(How.JUMP, 5, 2, 0).to(How.JUMP, 5, 3, 1)
                .walkX(6, 10, 3, 1);
        w.to(How.TELEPORT, 30, 0, 0).walkX(31, 35, 0, 0);
        List<List<Step>> routes = Sectioner.routes(w.steps);
        assertEquals(2, routes.size());
        Sectioner s = new Sectioner(ground());
        assertEquals(List.of(Kind.GROUND, Kind.UP_CLIMB, Kind.TOP_PLATFORM), kinds(s.sections(routes.get(0), DAY)));
        assertEquals(List.of(Kind.GROUND), kinds(s.sections(routes.get(1), DAY)));
        assertEquals(new Section.Pos(30, 0, 0), s.sections(routes.get(1), DAY).get(0).start());
    }

    @Test
    void aJumpOverADitchIsGround() {
        // a 3-wide ditch in the floor, jumped once
        World w = ground().fill(4, -1, -1, 6, -1, 1, "air");
        Walk walk = new Walk().walkX(0, 3, 0, 0).to(How.JUMP, 7, 0, 0).walkX(8, 12, 0, 0);
        assertEquals(List.of(Kind.GROUND), kinds(new Sectioner(w).sections(walk.steps, DAY)));
    }

    @Test
    void aShortTurnInAClimbDoesNotSplitIt() {
        // up a tree, two jumps across to a ladder, up the ladder: one climb
        Walk w = new Walk().walkX(0, 2, 0, 0)
                .to(How.JUMP, 3, 1, 0).to(How.JUMP, 3, 2, 1).to(How.JUMP, 3, 3, 0).to(How.JUMP, 4, 4, 0)
                .to(How.JUMP, 7, 4, 0).to(How.JUMP, 10, 4, 0);
        for (int y = 5; y <= 9; y++) w.to(How.CLIMB, 10, y, 0);
        w.walkX(11, 15, 9, 0);
        List<Section> s = new Sectioner(ground()).sections(w.steps, DAY);
        assertEquals(List.of(Kind.GROUND, Kind.UP_CLIMB, Kind.TOP_PLATFORM), kinds(s), names(s).toString());
    }

    /** Stopped halfway across: the section it was in (climb2) and everything after are dropped. */
    @Test
    void aStoppedWalkDropsTheSectionItWasIn() {
        Walk w = new Walk().walkX(0, 3, 0, 0)
                .to(How.JUMP, 4, 1, 0).to(How.JUMP, 5, 2, 0).to(How.JUMP, 5, 3, 1)
                .to(How.JUMP, 4, 4, 1).to(How.JUMP, 4, 5, 0).to(How.JUMP, 5, 6, 0)
                .to(How.JUMP, 8, 6, 0).to(How.JUMP, 11, 6, 0).to(How.JUMP, 14, 6, 0); // stopped across, in climb2
        assertEquals(List.of("ground1", "climb1", "climb2"), names(new Sectioner(ground()).sections(w.steps, DAY)));
        List<List<Section>> kept = new Sectioner(ground()).stoppedRoutes(w.steps, DAY);
        assertEquals(1, kept.size());
        assertEquals(List.of("ground1", "climb1"), names(kept.get(0)));
    }

    /** Stopped on the roof: the top platform is the section it was in, so it isn't kept. */
    @Test
    void aStoppedWalkHasNoTopPlatform() {
        Walk w = new Walk().walkX(0, 3, 0, 0)
                .to(How.JUMP, 4, 1, 0).to(How.JUMP, 5, 2, 0).to(How.JUMP, 5, 3, 1)
                .to(How.JUMP, 4, 4, 1).to(How.JUMP, 4, 5, 0).to(How.JUMP, 5, 6, 0)
                .to(How.JUMP, 8, 6, 0).to(How.JUMP, 11, 6, 0).to(How.JUMP, 14, 6, 0)
                .walkX(15, 19, 6, 0);                              // stopped on the roof
        List<Section> kept = new Sectioner(ground()).stoppedRoutes(w.steps, DAY).get(0);
        assertEquals(List.of(Kind.GROUND, Kind.UP_CLIMB, Kind.ACROSS_CLIMB), kinds(kept));
    }

    /** A teleport ended the first route, so it is kept whole; the route after it loses its last section. */
    @Test
    void aStoppedWalkKeepsTheRoutesBeforeATeleport() {
        Walk w = new Walk().walkX(0, 3, 0, 0).to(How.JUMP, 4, 1, 0).to(How.JUMP, 5, 2, 0).walkX(6, 10, 2, 0)
                .to(How.TELEPORT, 30, 0, 0).walkX(31, 34, 0, 0);
        List<List<Section>> kept = new Sectioner(ground()).stoppedRoutes(w.steps, DAY);
        assertEquals(1, kept.size(), "the route after the teleport had one section, the one stopped in");
        assertEquals(new Sectioner(ground()).sections(Sectioner.routes(w.steps).get(0), DAY), kept.get(0));
    }

    /** Stopped while still in the first section: nothing is kept. */
    @Test
    void aStoppedWalkInItsFirstSectionKeepsNothing() {
        Walk w = new Walk().walkX(0, 6, 0, 0);
        assertEquals(List.of(), new Sectioner(ground()).stoppedRoutes(w.steps, DAY));
    }

    /** Stopped before the first step: nothing is kept, and nothing fails. */
    @Test
    void aStoppedWalkWithNoStepsKeepsNothing() {
        assertEquals(List.of(), new Sectioner(ground()).stoppedRoutes(List.of(), DAY));
    }
}
