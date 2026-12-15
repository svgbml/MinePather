package io.github.svgbml.minepather;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu's config button for MinePather: it opens Settings, and Done goes back to the mod list.
 * Fabric loads this class only when Mod Menu is installed ("modmenu" entrypoint in fabric.mod.json).
 * Every Mod Menu from 1.16 (1.16.23) on has this API under com.terraformersmc.modmenu.api, so there is no version switch.
 */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new Screens.Settings(parent);
    }
}
