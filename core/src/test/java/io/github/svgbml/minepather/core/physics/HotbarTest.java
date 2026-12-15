package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.Trigger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The stacks the client builds from what the game's hotbar holds (MinePather+ PlayerState). */
class HotbarTest {
    @Test
    void foodWithNoSideEffectIsFood() {
        Hotbar.Stack s = Hotbar.food("bread", 3, 32, 5);
        assertEquals(new Hotbar.Stack(Hotbar.Kind.FOOD, "bread", 3, 32, 5, null, 0), s);
        // the game's numbers win over the table's: a server or a mod may change them
        assertEquals(16, Hotbar.food("dried_kelp", 1, 16, 1).useTicks());
        assertEquals(7, Hotbar.food("cooked_beef", 1, 32, 7).nutrition());
    }

    @Test
    void foodWithASideEffectIsNeverEaten() {
        for (String id : new String[]{"rotten_flesh", "chicken", "spider_eye", "pufferfish", "poisonous_potato",
                "golden_apple", "enchanted_golden_apple", "suspicious_stew", "chorus_fruit", "honey_bottle", "modded_pie"})
            assertEquals(Hotbar.Kind.OTHER, Hotbar.food(id, 1, 32, 4).kind(), id);
        assertEquals(Hotbar.Kind.OTHER, Hotbar.food("bread", 1, 32, 0).kind(), "no nutrition");
        assertEquals(Hotbar.Kind.OTHER, Hotbar.food("bread", 1, 0, 5).kind(), "no use ticks");
    }

    @Test
    void onlyJumpBoostAndSpeedPotionsAreDrunk() {
        Trigger.Effect leap = new Trigger.Effect("jump_boost", 2, 1800);
        assertEquals(new Hotbar.Stack(Hotbar.Kind.POTION, "potion", 1, 32, 0, leap, 0), Hotbar.potion(1, 32, leap));
        assertEquals(Hotbar.Kind.POTION, Hotbar.potion(2, 32, new Trigger.Effect("speed", 1, 3600)).kind());
        for (String e : new String[]{"slowness", "slow_falling", "fire_resistance", "levitation"})
            assertEquals(Hotbar.Kind.OTHER, Hotbar.potion(1, 32, new Trigger.Effect(e, 1, 1800)).kind(), e);
        Hotbar.Stack none = Hotbar.potion(1, 32, null);
        assertEquals(Hotbar.Kind.OTHER, none.kind());
        assertNull(none.effect());
    }
}
