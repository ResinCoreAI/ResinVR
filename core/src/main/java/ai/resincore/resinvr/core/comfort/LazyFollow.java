// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.comfort;

/**
 * A heading that follows the head lazily, for things worn on the body such as the HUD: looking
 * around within {@link #DEADZONE} leaves it where it is, and turning further brings it smoothly in
 * front again. Content locked rigidly to the head is tiring and feels unnatural; this keeps it
 * still like a real object until the player clearly turns.
 */
public final class LazyFollow {
    /** The head may turn this far (radians) before the heading starts to follow. */
    public static final double DEADZONE = Math.toRadians(30);
    /** Once following, it stops when this close (radians) to the head's heading. */
    public static final double SETTLE = Math.toRadians(3);
    /** Time constant of the catch-up, seconds. */
    public static final double FOLLOW_TIME = 0.2;

    private double yaw;
    private boolean started;
    private boolean following;

    /**
     * @param headYaw the head's heading, radians
     * @param seconds time since the last update
     * @return the heading to use
     */
    public double update(double headYaw, double seconds) {
        if (!started) {
            yaw = headYaw;
            started = true;
            return yaw;
        }
        double diff = wrap(headYaw - yaw);
        if (Math.abs(diff) > DEADZONE) following = true;
        if (following) {
            yaw = wrap(yaw + diff * (1 - Math.exp(-Math.max(0, seconds) / FOLLOW_TIME)));
            if (Math.abs(wrap(headYaw - yaw)) < SETTLE) following = false;
        }
        return yaw;
    }

    /** Starts over at the next update's heading. */
    public void reset() {
        started = false;
        following = false;
    }

    /** An angle in -pi..pi. */
    static double wrap(double a) {
        a = a % (2 * Math.PI);
        if (a > Math.PI) a -= 2 * Math.PI;
        if (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }
}
