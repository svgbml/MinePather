package io.github.svgbml.minepather;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * Works with the Freecam mod (net.xolt.freecam) when it is installed: look at a spot with the free camera and press a
 * MinePather key, and the spot the camera looks at is used, not the one in front of the player. The mod swaps the
 * player's movement keys for a dummy while it is on, so a route that walks switches it off before it starts.
 * Reached by reflection (its public static isEnabled and toggle), so the mod needn't be there.
 */
final class FreecamMod {
    private FreecamMod() {
    }

    private static java.lang.reflect.Method isEnabled, toggle;
    private static boolean looked;

    private static void find() {
        if (looked) return;
        looked = true;
        if (!FabricLoader.getInstance().isModLoaded("freecam")) return;
        try {
            Class<?> c = Class.forName("net.xolt.freecam.Freecam");
            isEnabled = c.getMethod("isEnabled");
            toggle = c.getMethod("toggle");
        } catch (ReflectiveOperationException | LinkageError e) {
            isEnabled = toggle = null; // another version of the mod: the camera entity still works (see eye)
        }
    }

    /** Whether the Freecam mod's camera is on. */
    static boolean on() {
        find();
        if (isEnabled == null) return false;
        try {
            return (boolean) isEnabled.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Switches the Freecam mod's camera off (back to the player), if it is on. */
    static void off() {
        if (!on()) return;
        try {
            toggle.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // leave it: the route then can't move the player, and the driver says it got nowhere
        }
    }

    /**
     * What looks at the block to pick: the camera's entity (a free camera, or a spectated entity) when it isn't the
     * player, else the player.
     */
    static Entity eye(Minecraft mc) {
        Entity cam = mc.getCameraEntity();
        return cam != null ? cam : mc.player;
    }
}
