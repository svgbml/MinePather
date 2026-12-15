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
        Goal.Block goal = new Goal.Block(32, 10, 2);
        PlanSettings s = new PlanSettings();
        PlayerSim p = new PlayerSim(w, 0.5, 0, -3.5, 0);
        int[] b = {-10, -2, -10, 40, 20, 10};
        Plan first = new Planner(w, b, goal, s, 20).plan(p);
        assertEquals(Plan.Status.TELEPORTED, first.status());
        for (Inputs in : first.inputs()) p.tick(in);
        assertEquals(1, p.triggered);
        assertEquals(30.5, p.x, 1e-9);
        Plan second = new Planner(w, b, goal, s, 20).plan(p);
        assertTrue(second.complete(), second.text());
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
        Plan plan = new Planner(w, new int[]{-10, -3, -20, 10, 8, 10}, new Goal.Block(0, 0, -14), new PlanSettings(), 20).plan(p);
        assertFalse(plan.complete());
        assertNotEquals(Plan.Status.TELEPORTED, plan.status());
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
        Goal.Block goal = new Goal.Block(0, 3, 4);
        PlanSettings s = new PlanSettings();
        PlayerSim p = new PlayerSim(w, 2.5, 0, 0.5, 0);
        int[] b = {-8, -2, -8, 8, 8, 8};
        Plan first = new Planner(w, b, goal, s, 20).plan(p);
        assertEquals(Plan.Status.EFFECTS_CHANGED, first.status());
        for (Inputs in : first.inputs()) p.tick(in);
        assertEquals(3, p.jumpBoost);
        Plan second = new Planner(w, b, goal, s, 20).plan(p);
        assertTrue(second.complete(), second.text());
        for (Inputs in : second.inputs()) p.tick(in);
        assertTrue(goal.reached(p));
    }

    /** The effects one command gives through a plate, or null when it makes no trigger. */
    static List<Trigger.Effect> effectsOf(String command) {
        World w = new World().set(0, 0, 0, "command_block").set(1, 0, 0, "stone_pressure_plate");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, command)));
        return w.triggers.isEmpty() ? null : w.triggers.get(0).effects();
    }

    @Test
    void onlyJumpBoostAndLevitationWrapRoundOver127() {
        // the client gets amplifiers as a byte and works out jump boost and levitation itself; speed and slowness come
        // from the server's attribute, with the whole amplifier
        assertEquals(List.of(new Trigger.Effect("jump_boost", 0, 200)), effectsOf("effect give @p jump_boost 10 255"));
        assertEquals(List.of(new Trigger.Effect("levitation", -1, 200)), effectsOf("effect give @p levitation 10 254"));
        assertEquals(List.of(new Trigger.Effect("slowness", 256, 200)), effectsOf("effect give @p slowness 10 255"));
        assertEquals(List.of(new Trigger.Effect("speed", 201, 200)), effectsOf("effect give @p speed 10 200"));
        assertNull(effectsOf("effect give @p speed 10 256")); // the game refuses it
    }

    @Test
    void slownessOverTheTopFreezesYou() {
        World w = new World().fill(-5, -1, -5, 5, -1, 20, "stone").set(0, 0, 0, "stone_pressure_plate")
                .set(0, -2, 0, "command_block");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -2, 0, "effect give @p slowness 100 255")));
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.tick(Inputs.none(0));
        assertEquals(256, p.slowness);
        for (int t = 0; t < 20; t++) p.tick(Inputs.sprint(0));
        assertEquals(0.5, p.z, 1e-9);
    }

    @Test
    void skipsCommandsTheGameWouldRefuseOrCannotBeJudged() {
        assertNull(effectsOf("effect give @p speed 99999999999 1"));
        assertNull(effectsOf("effect give @p speed 10 99999999999"));
        World w = new World().set(0, 0, 0, "command_block").set(1, 0, 0, "stone_pressure_plate");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, "tp @p 99999999999 5 5")));
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, "execute as @a[team=red] run tp @s 5 5 5")));
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 0, 0, "execute as @p[tag=done] run effect give @s speed 5 1")));
        assertTrue(w.triggers.isEmpty());
    }

    @Test
    void readsTheOldClearForm() {
        assertEquals(List.of(new Trigger.Effect(null, 0, 0)), effectsOf("/effect @p clear"));
        assertNull(effectsOf("effect @p clear 5"));
    }

    /** A plate at (0, 0, 0) with nothing under it, wired to give speed; a floor far below. */
    static World floatingPlate() {
        World w = new World().fill(-5, -6, -5, 5, -6, 5, "stone").set(0, 0, 0, "stone_pressure_plate")
                .set(1, -1, 0, "command_block");
        MapFile.addTriggers(w, List.of(new MapFile.Command(1, -1, 0, "effect give @p speed 10 1")));
        assertEquals(1, w.triggers.size());
        return w;
    }

    @Test
    void aBodyPassingThroughThePlatesEdgeInTheAirSetsItOff() {
        PlayerSim p = new PlayerSim(floatingPlate(), -0.2, 2, 0.5, 0); // overlaps the touch box by 0.0375
        boolean airborne = false;
        for (int t = 0; t < 60 && p.triggered == 0; t++) {
            p.tick(Inputs.none(0));
            airborne = !p.onGround;
        }
        assertEquals(1, p.triggered);
        assertTrue(airborne);
        assertEquals(2, p.speedEffect);
    }

    @Test
    void passingBesideThePlatesTouchBoxDoesNot() {
        PlayerSim p = new PlayerSim(floatingPlate(), -0.25, 2, 0.5, 0); // in the plate's block, short of its touch box
        for (int t = 0; t < 60; t++) p.tick(Inputs.none(0));
        assertTrue(p.onGround);
        assertEquals(0, p.triggered);
    }

    @Test
    void pressingAButtonDoesNotSlowYouLikeAnItem() {
        // in front of the blindness button (its box: x -5..-1, z 0..3), walking away from it
        World w = islands();
        PlayerSim walk = new PlayerSim(w, -2.5, 0, 1.5, 180), press = walk.copy();
        walk.tick(Inputs.walk(180));
        press.tick(Inputs.walk(180).withUse(true));
        assertEquals(1, press.triggered);
        assertEquals(walk.z, press.z, 1e-12);
        // away from any button the use key is an item in use, and slows you
        PlayerSim free = new PlayerSim(w, -2.5, 0, -2.5, 180), item = free.copy();
        free.tick(Inputs.walk(180));
        item.tick(Inputs.walk(180).withUse(true));
        assertEquals(0, item.triggered);
        assertTrue(Math.abs(item.z + 2.5) < Math.abs(free.z + 2.5));
    }

    @Test
    void readsLevitationAndSlowFallingInBothCommandStyles() {
        assertEquals(List.of(new Trigger.Effect("levitation", 2, 100)), effectsOf("effect @p 25 5 1"));
        assertEquals(List.of(new Trigger.Effect("slow_falling", 1, 200)), effectsOf("effect give @a minecraft:slow_falling 10"));
    }

    /** Fire Resistance is id 12 in the pre-1.13 command; given, a plate puts it on the player for its time. */
    @Test
    void readsFireResistanceAndDolphinsGrace() {
        assertEquals(List.of(new Trigger.Effect("fire_resistance", 1, 600)), effectsOf("effect @p 12 30 0"));
        assertEquals(List.of(new Trigger.Effect("dolphins_grace", 1, 200)), effectsOf("effect give @p minecraft:dolphins_grace 10"));
    }

    @Test
    void levitationLiftsYouAtItsOwnPaceThenYouFallBack() {
        World w = new World().fill(-2, -1, -2, 2, -1, 2, "stone").set(0, 0, 0, "stone_pressure_plate")
                .set(0, -2, 0, "command_block");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -2, 0, "effect give @p levitation 2 0")));
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.tick(Inputs.none(0));
        assertEquals(1, p.levitation);
        // drift off the plate on the way up: landing on it again would set it off again, as in the game
        for (int t = 0; t < 30; t++) p.tick(t < 8 ? Inputs.walk(0) : Inputs.none(0));
        assertTrue(p.z > 1.2, "z " + p.z);
        // LivingEntity.travel: each tick vy goes a fifth of the way to 0.05 a level, then the air drag: it settles
        // where vy = (0.8 vy + 0.01) * 0.98
        assertEquals(0.0098 / (1 - 0.8 * 0.98), p.vy, 1e-3);
        assertFalse(p.onGround);
        assertEquals(0, p.fallDistance);
        int k = 0;
        while ((p.levitation != 0 || !p.onGround) && k++ < 200) p.tick(Inputs.none(0));
        assertTrue(p.onGround && p.levitation == 0);
        assertEquals(0, p.y, 1e-9);
    }

    @Test
    void aButtonWhoseCommandPicksPlayersNearItsCommandBlockOnlyWorksFromThere() {
        // the button at (0, 1, 0) on a wall at z = 1, its command block behind the wall: tp @p[distance=..2.6]
        World w = new World().fill(-3, -1, -4, 3, -1, 0, "stone").fill(-3, 0, 1, 3, 2, 1, "stone")
                .set(0, 1, 0, "stone_button[face=wall,facing=north]").set(0, 1, 2, "command_block[facing=up]");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, 1, 2, "tp @p[distance=..2.6] 30 10 0")));
        assertEquals(1, w.triggers.size());
        PlayerSim far = new PlayerSim(w, 0.5, 0, -1.5, 0); // in reach of the button, 4.3 from the command block
        far.tick(Inputs.none(0).withUse(true));
        assertEquals(0, far.triggered);
        PlayerSim near = new PlayerSim(w, 0.5, 0, 0.6, 0); // 2.4 from it
        near.tick(Inputs.none(0).withUse(true));
        assertEquals(1, near.triggered);
        assertEquals(10, near.y, 1e-9);
    }

    @Test
    void aRepeatingCommandBlockPickingPlayersInABoxTeleportsYouAsYouWalkIn() {
        World w = new World().fill(-2, -1, -2, 2, -1, 10, "stone").set(0, -3, 0, "repeating_command_block[facing=up]");
        String cmd = "execute as @a[x=0,y=0,z=5,dx=0,dy=1,dz=0] run tp @s 30 10 0";
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -3, 0, cmd)));
        assertTrue(w.triggers.isEmpty()); // waits for redstone: not followed
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -3, 0, cmd, true)));
        assertEquals(1, w.triggers.size());
        assertTrue(w.triggers.get(0).area());
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        double before = 0;
        for (int k = 0; p.triggered == 0 && k < 60; k++) {
            before = p.z;
            p.tick(Inputs.walk(0));
        }
        assertEquals(1, p.triggered);
        assertEquals(10, p.y, 1e-9);
        // the body (0.3 either side of the feet) touched the box z 5..6 on that tick
        assertTrue(before < 4.7, "z " + before);
    }

    @Test
    void anAreaOverTheWholeMapOrAnyFilterButWhereIsLeftOut() {
        World w = new World().set(0, -3, 0, "repeating_command_block[facing=up]");
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -3, 0, "tp @a[distance=..1000] 5 5 5", true)));
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -3, 0, "tp @a 5 5 5", true)));
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -3, 0, "tp @a[distance=..3,gamemode=adventure] 5 5 5", true)));
        MapFile.addTriggers(w, List.of(new MapFile.Command(0, -3, 0, "execute unless entity @p[distance=..3] run tp @a 5 5 5", true)));
        assertTrue(w.triggers.isEmpty());
    }
}
