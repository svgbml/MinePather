package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.Trigger;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A station's player spec: a comma list of name=value. */
class PlayerSpecTest {
    private static PlayerSim player() {
        return new PlayerSim(new World(), 0.5, 0, 0.5, 0);
    }

    @Test
    void setsWhatItNames() {
        PlayerSim p = player();
        assertSame(p, PlayerSpec.apply(p, " food=6 "));
        assertEquals(6, p.food);
        assertEquals(20, PlayerSpec.apply(player(), "").food);
    }

    @Test
    void setsEnchantmentsAndEffects() {
        PlayerSim p = PlayerSpec.apply(player(), "depth_strider=3, soul_speed=3,swift_sneak=2,fire_resistance=1200,dolphins_grace=-1");
        assertEquals(3, p.depthStrider);
        assertEquals(3, p.soulSpeed);
        assertEquals(2, p.swiftSneak);
        assertTrue(p.fireResistance);
        assertEquals(1200, p.fireResistanceTicks);
        assertTrue(p.dolphinsGrace);
        assertEquals(-1, p.dolphinsGraceTicks);
        assertFalse(PlayerSpec.apply(player(), "fire_resistance=0").fireResistance);
        PlayerSim armour = PlayerSpec.apply(player(), "feather_falling=4,protection=16");
        assertEquals(4, armour.featherFalling);
        assertEquals(16, armour.protection);
        assertTrue(PlayerSpec.apply(player(), "leather_boots=1").leatherBoots);
        assertFalse(PlayerSpec.apply(player(), "leather_boots=0").leatherBoots);
    }

    @Test
    void setsTheHotbar() {
        PlayerSim p = PlayerSpec.apply(player(), "food=6,hotbar=bread*4|_|potion:jump_boost:1:1800|trident:riptide:3|stick,selected=2");
        assertEquals(Hotbar.Kind.FOOD, p.hotbar.get(0).kind());
        assertEquals(4, p.hotbar.get(0).count());
        assertEquals(5, p.hotbar.get(0).nutrition());
        assertEquals(32, p.hotbar.get(0).useTicks());
        assertNull(p.hotbar.get(1));
        Hotbar.Stack potion = p.hotbar.get(2);
        assertEquals(Hotbar.Kind.POTION, potion.kind());
        assertEquals(new Trigger.Effect("jump_boost", 2, 1800), potion.effect());
        assertEquals(3, p.hotbar.get(3).riptide());
        assertEquals(Hotbar.Kind.OTHER, p.hotbar.get(4).kind());
        assertNull(p.hotbar.get(5));
        assertEquals(2, p.selected);
        assertEquals(2, p.hotbar.slotOf(Hotbar.Kind.POTION));
        assertEquals(-1, p.hotbar.slotOf(Hotbar.Kind.ENDER_PEARL));
        assertEquals(16, Hotbar.parse("dried_kelp").useTicks());
        assertEquals(Hotbar.Kind.WIND_CHARGE, Hotbar.parse("wind_charge*8").kind());
        assertEquals(16, Hotbar.parse("ender_pearl*16").count());
        assertEquals(Hotbar.Kind.WATER_BUCKET, Hotbar.parse("water_bucket").kind());
        assertTrue(PlayerSpec.apply(player(), "").hotbar.isEmpty());
    }

    @Test
    void setsTheRules() {
        assertEquals("1.21.1", PlayerSpec.apply(player(), "mc=1.21.1").rules.version);
        assertEquals("1.20.1", player().rules.version);
    }

    @Test
    void refusesWhatItDoesntKnow() {
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "hotbar=bread*x"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "hotbar=potion:jump_boost"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "hotbar=potion:flying:0:20"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "hotbar=a|b|c|d|e|f|g|h|i|j"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "selected=9"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "mc=latest"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "hunger=6"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "food"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "food=21"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpec.apply(player(), "food=a"));
    }

    @Test
    void stationsApplyIt() {
        JumpCourse c = new JumpCourse().build();
        JumpCourse.Station s = c.stations.stream().filter(t -> t.id.endsWith("hungry-3b")).findFirst().orElseThrow();
        assertEquals("impossible", s.expected);
        assertEquals(6, s.playerAt(c.world, s.start).food);
    }
}
