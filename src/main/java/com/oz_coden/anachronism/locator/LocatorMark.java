package com.oz_coden.anachronism.locator;

/**
 * A locator marker containing only RGB24 color, absolute Minecraft yaw
 * in whole degrees (south 0, west 90), and relative elevation.
 */
public record LocatorMark(int color, int bearing, int elevation) {
    public static final int MAX_MARKS = 32;

    public LocatorMark {
        if ((color & 0xFF000000) != 0) {
            throw new IllegalArgumentException("Locator color must be RGB24");
        }
        if (bearing < -180 || bearing > 179) {
            throw new IllegalArgumentException("Locator bearing must be in [-180, 179]");
        }
        if (elevation < -1 || elevation > 1) {
            throw new IllegalArgumentException("Locator elevation must be -1, 0 or 1");
        }
    }
}
