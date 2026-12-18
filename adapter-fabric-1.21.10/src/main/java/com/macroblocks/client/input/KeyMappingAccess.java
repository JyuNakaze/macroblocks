package com.macroblocks.client.input;

/**
 * Duck interface mixed into Minecraft KeyMapping to expose real key state and queue virtual clicks.
 */
public interface KeyMappingAccess {
    boolean macroblocks$isRealDown();

    void macroblocks$queueVirtualClick();
}
