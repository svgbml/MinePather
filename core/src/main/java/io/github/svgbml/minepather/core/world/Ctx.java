package io.github.svgbml.minepather.core.world;

/** What a player-dependent block shape (scaffolding, powder snow) needs to know about the player. */
public record Ctx(double bottom, boolean descending, float fallDistance) {}
