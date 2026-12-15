package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;

import java.util.Locale;

/**
 * What a course station's player has besides where they stand: a comma list of {@code name=value}, such as
 * {@code food=6}. An empty spec changes nothing.
 * <ul>
 *     <li>{@code food=N}: food points, 0 to 20 (6 or less: no sprinting)</li>
 *     <li>{@code depth_strider=N}, {@code soul_speed=N}, {@code swift_sneak=N}: enchantment levels, 0 to 10</li>
 *     <li>{@code feather_falling=N}: on the boots, 0 to 10; {@code protection=N}: summed over the armour, 0 to 40</li>
 *     <li>{@code fire_resistance=T}, {@code dolphins_grace=T}: the effect for T ticks, -1 for good</li>
 *     <li>{@code leather_boots=1}: leather boots on the feet (0: none)</li>
 *     <li>{@code hotbar=<stack>|<stack>|...}: the hotbar from slot 0 up, {@code _} for an empty slot, each stack as
 *     {@link Hotbar#parse} reads it (such as {@code bread*4} or {@code potion:jump_boost:1:1800})</li>
 *     <li>{@code selected=N}: the hotbar slot in hand, 0 to 8</li>
 *     <li>{@code mc=<version>}: that Minecraft version's movement ({@link MoveRules}), such as {@code mc=1.21.1}</li>
 * </ul>
 */
public final class PlayerSpec {
    private PlayerSpec() {}

    /** Sets what {@code spec} says on {@code p}; returns p. A name it doesn't know, or a bad value, throws. */
    public static PlayerSim apply(PlayerSim p, String spec) {
        if (spec == null || spec.isBlank()) return p;
        for (String part : spec.split(",")) {
            String item = part.trim();
            if (item.isEmpty()) continue;
            int eq = item.indexOf('=');
            String name = (eq < 0 ? item : item.substring(0, eq)).trim().toLowerCase(Locale.ROOT);
            String value = eq < 0 ? null : item.substring(eq + 1).trim();
            switch (name) {
                case "food" -> p.food = number(name, value, 0, 20);
                case "depth_strider" -> p.depthStrider = number(name, value, 0, 10);
                case "soul_speed" -> p.soulSpeed = number(name, value, 0, 10);
                case "swift_sneak" -> p.swiftSneak = number(name, value, 0, 10);
                case "feather_falling" -> p.featherFalling = number(name, value, 0, 10);
                case "protection" -> p.protection = number(name, value, 0, 40);
                case "leather_boots" -> p.leatherBoots = number(name, value, 0, 1) != 0;
                case "fire_resistance" -> {
                    p.fireResistanceTicks = number(name, value, -1, 1_000_000);
                    p.fireResistance = p.fireResistanceTicks != 0;
                }
                case "dolphins_grace" -> {
                    p.dolphinsGraceTicks = number(name, value, -1, 1_000_000);
                    p.dolphinsGrace = p.dolphinsGraceTicks != 0;
                }
                case "hotbar" -> p.hotbar = hotbar(value);
                case "selected" -> p.selected = number(name, value, 0, Hotbar.SLOTS - 1);
                case "mc" -> {
                    if (value == null || !value.matches("1\\.\\d+(\\.\\d+)?"))
                        throw new IllegalArgumentException("player spec: mc=" + value + " is not a version such as 1.21.1");
                    p.rules = MoveRules.of(value);
                }
                default -> throw new IllegalArgumentException("player spec: unknown " + name);
            }
        }
        return p;
    }

    /** The hotbar {@code spec} gives (its {@code hotbar=}), or the empty one; no player needed. */
    public static Hotbar hotbarOf(String spec) {
        if (spec == null) return Hotbar.EMPTY;
        Hotbar h = Hotbar.EMPTY;
        for (String part : spec.split(",")) {
            String item = part.trim();
            int eq = item.indexOf('=');
            if (eq > 0 && item.substring(0, eq).trim().equalsIgnoreCase("hotbar")) h = hotbar(item.substring(eq + 1).trim());
        }
        return h;
    }

    /** A hotbar spec: stacks from slot 0 up, separated by {@code |}, {@code _} for an empty slot. */
    static Hotbar hotbar(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("player spec: hotbar needs a value");
        String[] parts = value.split("\\|", -1);
        if (parts.length > Hotbar.SLOTS) throw new IllegalArgumentException("player spec: a hotbar has " + Hotbar.SLOTS + " slots");
        Hotbar.Stack[] stacks = new Hotbar.Stack[parts.length];
        for (int i = 0; i < parts.length; i++) stacks[i] = parts[i].trim().equals("_") ? null : Hotbar.parse(parts[i]);
        return Hotbar.of(stacks);
    }

    private static int number(String name, String value, int lo, int hi) {
        if (value == null) throw new IllegalArgumentException("player spec: " + name + " needs a value");
        int v;
        try {
            v = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("player spec: " + name + "=" + value + " is not a number");
        }
        if (v < lo || v > hi) throw new IllegalArgumentException("player spec: " + name + " must be " + lo + " to " + hi);
        return v;
    }
}
