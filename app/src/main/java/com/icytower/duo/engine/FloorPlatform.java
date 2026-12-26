package com.icytower.duo.engine;

/**
 * Immutable platform geometry for a single floor in the tower.
 */
public final class FloorPlatform {
    public final int index;
    public final float x;
    public final float width;
    public final float y;
    public final int segments;
    public final boolean fullWidth;
    public final boolean milestone;

    public FloorPlatform(int index, float x, float width, float y,
                         int segments, boolean fullWidth, boolean milestone) {
        this.index = index;
        this.x = x;
        this.width = width;
        this.y = y;
        this.segments = segments;
        this.fullWidth = fullWidth;
        this.milestone = milestone;
    }
}
