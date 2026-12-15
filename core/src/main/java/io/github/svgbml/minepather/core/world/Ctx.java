package io.github.svgbml.minepather.core.world;

/**
 * What a player-dependent block shape (scaffolding, powder snow) needs to know about the player: where the feet are,
 * whether they sneak (isDescending), how far they have fallen, and whether they wear leather boots (powder snow holds
 * them up: PowderSnowBlock.canEntityWalkOnPowderSnow).
 */
public record Ctx(double bottom, boolean descending, float fallDistance, boolean leatherBoots) {
    public Ctx(double bottom, boolean descending, float fallDistance) {
        this(bottom, descending, fallDistance, false);
    }
}
