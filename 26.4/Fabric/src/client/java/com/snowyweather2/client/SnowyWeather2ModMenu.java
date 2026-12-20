package com.snowyweather2.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Hands the config screen of the mod to Mod Menu, so the settings can be reached from the
 * mods list the same way as on NeoForge. Mod Menu itself is optional: without it the screen
 * is simply never opened from there.
 */
public final class SnowyWeather2ModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ConfigScreen::new;
    }
}
