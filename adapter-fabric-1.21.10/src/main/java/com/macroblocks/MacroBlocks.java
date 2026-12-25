package com.macroblocks;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared mod identifier and logger constants for the pure client-side MacroBlocks mod.
 */
public final class MacroBlocks {
    public static final String MOD_ID = "macroblocks";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private MacroBlocks() {
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
