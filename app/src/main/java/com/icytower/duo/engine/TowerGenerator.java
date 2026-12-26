package com.icytower.duo.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic Icy Tower v1.3/1.4 floor generator.
 * Both players in a room share the exact same seed so every floor, gap, and milestone is identical.
 */
public final class TowerGenerator {
    public static final int TOTAL_SEGMENTS = 28;
    public static final float SEGMENT_WIDTH = 16f;
    public static final float SHAFT_WIDTH = TOTAL_SEGMENTS * SEGMENT_WIDTH; // 448f
    public static final float FLOOR_SPACING = 75f;
    public static final float PLATFORM_HEIGHT = 18f;

    private final long seed;
    private long rngState;
    private final List<FloorPlatform> floors = new ArrayList<>(256);
    private int lastSegmentStart = -1;

    public TowerGenerator(long seed) {
        this.seed = seed;
        this.rngState = (seed == 0L) ? 0x9E3779B97F4A7C15L : seed;
        ensureUpTo(30);
    }

    public long getSeed() {
        return seed;
    }

    /**
     * XorShift64* deterministic PRNG (identical output across all JVM/Android versions).
     */
    private long nextLong() {
        long x = rngState;
        x ^= (x >>> 12);
        x ^= (x << 25);
        x ^= (x >>> 27);
        rngState = x;
        return x * 2685821657736338717L;
    }

    private int nextInt(int bound) {
        if (bound <= 1) return 0;
        long r = nextLong() & Long.MAX_VALUE;
        return (int) (r % bound);
    }

    public FloorPlatform getFloor(int index) {
        if (index < 0) index = 0;
        if (index >= floors.size()) {
            ensureUpTo(index + 40);
        }
        return floors.get(index);
    }

    public void ensureUpTo(int maxIndex) {
        while (floors.size() <= maxIndex) {
            floors.add(generateFloor(floors.size()));
        }
    }

    private FloorPlatform generateFloor(int index) {
        float y = index * FLOOR_SPACING;

        if (index == 0) {
            lastSegmentStart = 0;
            return new FloorPlatform(0, 0f, SHAFT_WIDTH, y, TOTAL_SEGMENTS, true, false);
        }

        // Exact Icy Tower 1.3/1.4 full-width milestone floors:
        // every 50 up to 1000, every 500 up to 2000, and 10000.
        boolean isMilestoneFull = (index <= 1000 && index % 50 == 0)
                || (index <= 2000 && index % 500 == 0)
                || (index == 10000);

        if (isMilestoneFull) {
            lastSegmentStart = 0;
            return new FloorPlatform(index, 0f, SHAFT_WIDTH, y, TOTAL_SEGMENTS, true, true);
        }

        // Exact Icy Tower 1.3/1.4 floor segment length formula:
        int segments;
        if (index < 241) {
            int maxSeg = Math.max(5, 14 - (index / 30));
            segments = 5 + nextInt(maxSeg - 5 + 1);
        } else if (index <= 1000) {
            segments = 5;
        } else if (index <= 1500) {
            segments = 4;
        } else if (index <= 2000) {
            segments = 3;
        } else if (index <= 10000) {
            segments = 2;
        } else {
            segments = 1;
        }

        int maxStartSeg = TOTAL_SEGMENTS - segments;
        int startSeg = nextInt(maxStartSeg + 1);

        // Avoid awkward zero-offset stacking directly above previous platform
        if (lastSegmentStart >= 0 && Math.abs(startSeg - lastSegmentStart) <= 1 && maxStartSeg >= 4) {
            startSeg = (startSeg + 4 + nextInt(Math.max(1, maxStartSeg - 4))) % (maxStartSeg + 1);
        }
        lastSegmentStart = startSeg;

        boolean milestoneTag = (index % 10 == 0);
        return new FloorPlatform(
                index,
                startSeg * SEGMENT_WIDTH,
                segments * SEGMENT_WIDTH,
                y,
                segments,
                false,
                milestoneTag
        );
    }
}
