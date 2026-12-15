package io.github.svgbml.minepather;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Which entities get Minecraft's glowing outline, seen through walls and only on this client (see GlowingMixin), at
 * any distance: the outline isn't cut off at the entity render distance (see EntityRenderDistanceMixin).
 */
public final class Players {
    private Players() {
    }


    /** Whether e glows: a player shown, or an entity the hunt looks for. */
    public static boolean glows(Entity e) {
        return shown(e) && PathRender.looks.glow() || Finder.entityShown(e);
    }

    /** Whether e is a player to outline: anyone but you, while show players is on. */
    public static boolean shown(Entity e) {
        return false;
    }

}
