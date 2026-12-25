package com.macroblocks.client.modmenu;

import com.macroblocks.client.ui.LifecycleSettingsScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Optional Mod Menu integration exposing the MacroBlocks settings and keybinding screen.
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return LifecycleSettingsScreen::new;
    }
}
