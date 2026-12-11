// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.body;

import ai.resincore.resinvr.core.math.Vec3;

/**
 * Statistics over a body part's recent positions, one per game tick, newest first. Used for the
 * Vivecraft-compatible pose history: movement, velocity and speed are per tick.
 * {@code maxTicksBack} is clamped to the samples there are; with no older sample, movement and
 * speed are zero and the average position is the newest one.
 */
public final class MotionHistory {
    private MotionHistory() {}

    /** The last sample index used: the older end of the window. */
    private static int oldest(Vec3[] newestFirst, int maxTicksBack) {
        if (maxTicksBack < 0) throw new IllegalArgumentException("maxTicksBack < 0: " + maxTicksBack);
        return Math.min(maxTicksBack, newestFirst.length - 1);
    }

    /** Newest minus oldest position in the window. */
    public static Vec3 netMovement(Vec3[] newestFirst, int maxTicksBack) {
        if (newestFirst.length == 0) return Vec3.ZERO;
        int k = oldest(newestFirst, maxTicksBack);
        return newestFirst[0].sub(newestFirst[k]);
    }

    /** Net movement divided by the ticks it took (blocks per tick). */
    public static Vec3 averageVelocity(Vec3[] newestFirst, int maxTicksBack) {
        if (newestFirst.length == 0) return Vec3.ZERO;
        int k = oldest(newestFirst, maxTicksBack);
        return k == 0 ? Vec3.ZERO : netMovement(newestFirst, k).scale(1.0 / k);
    }

    /** Distance travelled along the path divided by the ticks it took (blocks per tick). */
    public static double averageSpeed(Vec3[] newestFirst, int maxTicksBack) {
        if (newestFirst.length == 0) return 0;
        int k = oldest(newestFirst, maxTicksBack);
        if (k == 0) return 0;
        double path = 0;
        for (int i = 0; i < k; i++) path += newestFirst[i].sub(newestFirst[i + 1]).length();
        return path / k;
    }

    /** Mean of the positions in the window. */
    public static Vec3 averagePosition(Vec3[] newestFirst, int maxTicksBack) {
        if (newestFirst.length == 0) return Vec3.ZERO;
        int k = oldest(newestFirst, maxTicksBack);
        double x = 0, y = 0, z = 0;
        for (int i = 0; i <= k; i++) {
            x += newestFirst[i].x;
            y += newestFirst[i].y;
            z += newestFirst[i].z;
        }
        return new Vec3(x / (k + 1), y / (k + 1), z / (k + 1));
    }
}
