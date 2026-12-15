package com.haisen.mod;

import java.util.logging.Logger;

/**
 * Haisen Mod entrypoint spanning Minecraft 1.21.11 through 26.4.
 * Note: Minecraft 26.1+ moved to unobfuscated names and Java 25 while 1.21.11
 * used obfuscated names/mappings, so full Fabric Loom builds should target
 * your exact Minecraft & Fabric API version.
 */
public final class HaisenMod {

    public static final String MOD_ID = "haisen";
    public static final String MOD_NAME = "Haisen Mod";
    public static final String SUPPORTED_RANGE = "1.21.11 - 26.4";
    private static final Logger LOGGER = Logger.getLogger("HaisenMod");

    public void onInitialize() {
        LOGGER.info(MOD_NAME + " initialized (" + SUPPORTED_RANGE + ").");
    }
}
