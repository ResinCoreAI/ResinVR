// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.tracking;

import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;

/**
 * Maps the runtime's tracking space (meters, around the player's real room) onto the game world.
 *
 * <p>The tracking-space point {@code center} is where the player's in-game eyes are. Everything else
 * becomes an offset from the eyes in world axes: lean forward and the view leans forward, crouch and
 * it drops. {@code yaw} turns the whole room, which is what snap and smooth turning change.
 * The Minecraft layer adds these offsets to the player's interpolated eye position.
 */
public final class PlaySpace {
    private double yaw;
    private Vec3 center = Vec3.ZERO;
    private double scale = 1.0;
    private boolean calibrated;

    /** Makes the current head pose the player's eye position, facing {@code worldYaw} (core yaw, radians). */
    public void recenter(Pose head, double worldYaw) {
        center = head.position;
        yaw = worldYaw - head.orientation.yaw();
        calibrated = true;
    }

    public boolean isCalibrated() { return calibrated; }

    public void reset() { calibrated = false; }

    public double yaw() { return yaw; }

    public double scale() { return scale; }

    /** World meters per real meter. Blocks are 1 m, so 1.0 is life size. */
    public void setScale(double scale) { this.scale = Math.max(0.05, Math.min(20, scale)); }

    public Quat rotation() { return Quat.yaw(yaw); }

    /** World-axis offset from the player's eye position to a point in tracking space. */
    public Vec3 offset(Vec3 trackingPoint) {
        return rotation().rotate(trackingPoint.sub(center)).scale(scale);
    }

    public Quat orientation(Quat trackingOrientation) {
        return rotation().mul(trackingOrientation).normalize();
    }

    /** A tracking-space pose as (offset from the player's eyes, world orientation). */
    public Pose toWorldRelative(Pose tracking) {
        return new Pose(offset(tracking.position), orientation(tracking.orientation));
    }

    /**
     * Turns the room by {@code radians} (positive = left) around a tracking-space pivot, normally the head,
     * so the view rotates in place instead of swinging around the room's center.
     */
    public void turn(double radians, Vec3 pivot) {
        Vec3 before = rotation().rotate(pivot.sub(center));
        yaw += radians;
        Vec3 pivotFromCenter = Quat.yaw(-yaw).rotate(before);
        center = pivot.sub(pivotFromCenter);
    }

    /**
     * Moves the eye anchor horizontally to {@code trackingPoint}. Used for room-scale walking: the game moves
     * the player by the matching world offset, then re-anchors so the view does not jump.
     */
    public void moveCenterHorizontally(Vec3 trackingPoint) {
        center = new Vec3(trackingPoint.x, center.y, trackingPoint.z);
    }
}
