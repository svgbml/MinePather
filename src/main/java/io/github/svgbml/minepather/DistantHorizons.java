package io.github.svgbml.minepather;

import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Works with Distant Horizons when it is installed. Its far terrain (LODs) is built to be seen from above: seen from
 * below, from a freecam under the ground, every column shows as a long stripe hanging down. So while the freecam is
 * under the ground, DH's drawing is switched off through its API, as an API override that is never saved to its
 * config, and the override is taken away again above the ground or when freecam ends. Reached by reflection
 * (DhApi.Delayed.configs.graphics().renderingEnabled()), so DH needn't be there; any other DH version leaves it be.
 */
final class DistantHorizons {
    private DistantHorizons() {
    }

    private static Object renderingEnabled;
    private static Method setValue, clearValue;
    private static boolean looked, hidden;

    private static void find() {
        if (looked) return;
        if (!FabricLoader.getInstance().isModLoaded("distanthorizons")) {
            looked = true;
            return;
        }
        try {
            Class<?> delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
            Object configs = delayed.getField("configs").get(null);
            if (configs == null) return; // DH isn't set up yet: look again later
            looked = true;
            Object graphics = call(configs, "graphics");
            renderingEnabled = call(graphics, "renderingEnabled");
            setValue = method(renderingEnabled, "setValue", Object.class);
            clearValue = method(renderingEnabled, "clearValue");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            looked = true;
            renderingEnabled = null;
        }
    }

    private static Object call(Object on, String name) throws ReflectiveOperationException {
        return method(on, name).invoke(on);
    }

    private static Method method(Object on, String name, Class<?>... args) throws NoSuchMethodException {
        Method m = on.getClass().getMethod(name, args);
        m.setAccessible(true); // the object's class may be DH's own, not public
        return m;
    }

    /** Hides DH's far terrain (true), or gives it back as DH's own setting has it (false). */
    static void hide(boolean hide) {
        if (hide == hidden) return;
        find();
        if (renderingEnabled == null) return;
        try {
            if (hide) setValue.invoke(renderingEnabled, Boolean.FALSE);
            else clearValue.invoke(renderingEnabled);
            hidden = hide;
        } catch (ReflectiveOperationException | RuntimeException e) {
            renderingEnabled = null;
        }
    }
}
