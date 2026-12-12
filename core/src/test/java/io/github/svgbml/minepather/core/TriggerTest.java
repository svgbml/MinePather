package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.Trigger;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TriggerTest {
    /** Two islands 30 blocks apart; on the first, a wall with three buttons, of which only the middle one teleports. */
    static World islands() {
        World w = new World().fill(-4, -1, -4, 4, -1, 4, "stone").fill(26, 9, -4, 34, 9, 4, "stone")
                .fill(-4, 0, 4, 4, 3, 4, "stone");
        w.set(-3, 1, 3, "stone_button[face=wall,facing=north]").set(-3, 1, 5, "command_block[facing=up]");
        w.set(3, 1, 3, "stone_button[face=wall,facing=north]").set(3, 1, 5, "command_block[facing=up]");
        // the middle button is on the wall, its command block behind the wall powered through the block
        w.set(0, 1, 3, "stone_button[face=wall,facing=north]").set(0, 1, 5, "command_block[facing=east]")
                .set(1, 1, 5, "chain_command_block[facing=east,conditional=true]");
        MapFile.addTriggers(w, List.of(
                new MapFile.Command(-3, 1, 5, "effect give @p minecraft:blindness 3 1"),
                new MapFile.Command(3, 1, 5, "tellraw @p \"Nothing here!\""),
                new MapFile.Command(0, 1, 5, "tellraw @p \"Leave my tomb!\""),
                new MapFile.Command(1, 1, 5, "tp @p 30 10 0")));
        return w;
    }

    @Test
    void readsTheTeleportFromTheButtonThatSetsItOff() {
        World w = islands();
        // the blindness button is a trigger too; the one that only talks isn't
        assertEquals(2, w.triggers.size());
        assertEquals(List.of(new Trigger.Effect("blindness", 2, 60)), w.triggers.get(0).effects());
        Trigger t = w.triggers.get(1);
        assertArrayEquals(new double[]{30.5, 10, 0.5}, new double[]{t.to()[0], t.to()[1], t.to()[2]});
        assertArrayEquals(new int[]{0, 1, 3}, t.button());
        assertTrue(t.contains(0, 0, 1) && t.contains(0, 0, 3) && !t.contains(0, 0, 4));
    }

    @Test
    void skipsTeleportsUnderAConditionOrToRelativeSpots() {
        World w = new World().set(0, 0, 0, "command_block").set(1, 0, 0, "stone_pressure_plate");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, "execute if score @p stage matches 3.. run tp @p 5 5 5")));
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, "tp @p ~ ~1 ~")));
        assertTrue(w.triggers.isEmpty());
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, "execute as @p run tp @s 5 5.25 5")));
        assertEquals(1, w.triggers.size());
        assertEquals(5.25, w.triggers.get(0).to()[1]);
    }

    @Test
    void standingInFrontOfAButtonDoesNothingUntilYouPressIt() {
        World w = islands();
        PlayerSim p = new PlayerSim(w, 0.5, 0, 2.5, 0);
        for (int t = 0; t < 10; t++) p.tick(Inputs.none(0));
        assertEquals(0, p.triggered);
        p.tick(Inputs.none(0).withUse(true));
        assertEquals(1, p.triggered);
        assertEquals(10, p.y, 1e-9);
    }

    @Test
    void pressesTheButtonToReachAnIslandNothingElseJoins() {
        World w = islands();
        Goal goal = new Goal(32, 10, 2);
        PlanSettings s = new PlanSettings();
        PlayerSim p = new PlayerSim(w, 0.5, 0, -3.5, 0);
        int[] b = {-10, -2, -10, 40, 20, 10};
        Plan first = new Planner(w, b, goal, s, 20).plan(p);
        assertEquals("teleported", first.status());
        for (Inputs in : first.inputs()) p.tick(in);
        assertEquals(1, p.triggered);
        assertEquals(30.5, p.x, 1e-9);
        Plan second = new Planner(w, b, goal, s, 20).plan(p);
        assertTrue(second.complete(), second.status());
        for (Inputs in : second.inputs()) p.tick(in);
        assertTrue(goal.reached(p));
    }

    @Test
    void neverPressesABackToTheLobbyButton() {
        // a gap too wide to jump, and on the wall behind you a button that takes you back to a lobby far away
        World w = new World().fill(-4, -1, -4, 4, -1, 4, "stone").fill(-2, -1, -16, 2, -1, -12, "stone")
                .fill(-4, 0, 4, 4, 3, 4, "stone");
        w.set(0, 1, 3, "stone_button[face=wall,facing=north]").set(0, 1, 5, "command_block[facing=up]");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 1, 5, "execute as @p run tp @s 0 3 110")));
        assertEquals(1, w.triggers.size());
        PlayerSim p = new PlayerSim(w, 0.5, 0, 1.5, 180);
        Plan plan = new Planner(w, new int[]{-10, -3, -20, 10, 8, 10}, new Goal(0, 0, -14), new PlanSettings(), 20).plan(p);
        assertFalse(plan.complete());
        assertNotEquals("teleported", plan.status());
        for (Inputs in : plan.inputs()) p.tick(in);
        assertEquals(0, p.triggered);
    }

    @Test
    void readsEffectsInBothCommandStyles() {
        World w = new World().set(0, 0, 0, "command_block[facing=east]").set(1, 0, 0, "chain_command_block[facing=east]")
                .set(2, 0, 0, "chain_command_block[facing=east]").set(3, 0, 0, "chain_command_block[facing=east]")
                .set(0, 1, 0, "stone_pressure_plate");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, "effect give @p minecraft:jump_boost 10 8"),
                new MapFile.Command(1, 0, 0, "/effect @p 1 1000000 6 [hideParticles]"),
                new MapFile.Command(2, 0, 0, "/effect @p 8 0 0"),
                new MapFile.Command(3, 0, 0, "effect clear @p")));
        assertEquals(List.of(new Trigger.Effect("jump_boost", 9, 200), new Trigger.Effect("speed", 7, -1),
                new Trigger.Effect("jump_boost", 0, 0), new Trigger.Effect(null, 0, 0)), w.triggers.get(0).effects());
    }

    @Test
    void steppingOnAJumpBoostPlateOnceGivesTheEffectForItsTime() {
        World w = new World().fill(-5, -1, -5, 5, -1, 5, "stone").set(0, 0, 0, "stone_pressure_plate")
                .set(0, -2, 0, "command_block");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -2, 0, "effect give @p jump_boost 2 2")));
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        for (int t = 0; t < 5; t++) p.tick(Inputs.none(0));
        assertEquals(1, p.triggered); // once, though it stood on the plate all along
        assertEquals(3, p.jumpBoost);
        for (int t = 0; t < 40; t++) p.tick(Inputs.none(0));
        assertEquals(0, p.jumpBoost);
    }

    @Test
    void takesAJumpBoostPlateToClimbAWallTooHighToJump() {
        World w = new World().fill(-6, -1, -6, 6, -1, 6, "stone").fill(-6, 0, 3, 6, 2, 6, "stone")
                .set(-4, 0, -4, "stone_pressure_plate").set(-4, -2, -4, "command_block");
        MapFile.addTriggers(w, List.of(new MapFile.Command(-4, -2, -4, "effect give @p jump_boost 30 2")));
        Goal goal = new Goal(0, 3, 4);
        PlanSettings s = new PlanSettings();
        PlayerSim p = new PlayerSim(w, 2.5, 0, 0.5, 0);
        int[] b = {-8, -2, -8, 8, 8, 8};
        Plan first = new Planner(w, b, goal, s, 20).plan(p);
        assertEquals("effects changed", first.status());
        for (Inputs in : first.inputs()) p.tick(in);
        assertEquals(3, p.jumpBoost);
        Plan second = new Planner(w, b, goal, s, 20).plan(p);
        assertTrue(second.complete(), second.status());
        for (Inputs in : second.inputs()) p.tick(in);
        assertTrue(goal.reached(p));
    }
}
