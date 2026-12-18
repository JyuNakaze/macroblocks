package com.macroblocks.core.runtime;

/**
 * Weighted gas costs per operation inside the 20Hz scheduler.
 */
public final class GasCosts {
    public static final int LIGHTWEIGHT = 1;
    public static final int INVENTORY_SCAN = 5;
    public static final int DEEP_INVENTORY_SCAN = 10;
    public static final int RAYCAST = 10;
    public static final int WORLD_SCAN = 50;

    private GasCosts() {
    }
}
