// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.math;

/** A position plus an orientation: where a tracked device is and which way it faces. */
public final class Pose {
    public static final Pose IDENTITY = new Pose(Vec3.ZERO, Quat.IDENTITY);

    public final Vec3 position;
    public final Quat orientation;

    public Pose(Vec3 position, Quat orientation) {
        this.position = position;
        this.orientation = orientation;
    }

    /** Transform a point given in this pose's local frame into the parent frame. */
    public Vec3 transformPoint(Vec3 local) {
        return position.add(orientation.rotate(local));
    }

    /** The pose {@code child} (given in this pose's frame) expressed in the parent frame. */
    public Pose compose(Pose child) {
        return new Pose(transformPoint(child.position), orientation.mul(child.orientation).normalize());
    }

    public Pose inverse() {
        Quat inv = orientation.conjugate();
        return new Pose(inv.rotate(position.negate()), inv);
    }

    public Vec3 forward() { return orientation.forward(); }
    public Vec3 up() { return orientation.up(); }
    public Vec3 right() { return orientation.right(); }

    public boolean isFinite() { return position.isFinite() && orientation.isFinite(); }

    @Override
    public String toString() { return "Pose[" + position + ", " + orientation + "]"; }
}
