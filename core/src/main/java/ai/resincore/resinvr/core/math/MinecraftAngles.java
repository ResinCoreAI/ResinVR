// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.math;

/**
 * Converts between the core's orientation convention and Minecraft's entity angles.
 * Minecraft's angles have meant the same thing since the earliest versions:
 * yRot (yaw) 0 faces +Z (south) and grows clockwise seen from above, xRot (pitch) is positive looking down.
 * Both are in degrees.
 */
public final class MinecraftAngles {
    private MinecraftAngles() {}

    /** Minecraft yaw (degrees) of a world-space direction. */
    public static float yRot(Vec3 forward) {
        return (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
    }

    /** Minecraft pitch (degrees) of a world-space direction. */
    public static float xRot(Vec3 forward) {
        double len = forward.length();
        if (len < 1e-9) return 0;
        return (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, -forward.y / len))));
    }

    /** Core yaw (radians, 0 = -Z, positive = left) that faces the same way as a Minecraft yRot. */
    public static double coreYaw(float yRotDegrees) {
        return Math.PI - Math.toRadians(yRotDegrees);
    }

    /** Orientation that looks the same way as Minecraft's yRot/xRot (no roll). */
    public static Quat orientation(float yRotDegrees, float xRotDegrees) {
        return Quat.yaw(coreYaw(yRotDegrees)).mul(Quat.pitch(-Math.toRadians(xRotDegrees)));
    }
}
