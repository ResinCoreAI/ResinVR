// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

import ai.resincore.resinvr.core.math.MinecraftAngles;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.vivecraft.api.data.VRBodyPartData;

/** One body part of a pose: position, facing and angles in Minecraft's conventions. */
final class BodyPart implements VRBodyPartData {
    private final Vec3 pos;
    private final Vec3 dir;
    private final Quat orientation;
    private final double pitch, yaw, roll;

    private BodyPart(Vec3 pos, Quat orientation) {
        this.pos = pos;
        this.orientation = orientation;
        ai.resincore.resinvr.core.math.Vec3 f = orientation.forward();
        this.dir = new Vec3(f.x, f.y, f.z);
        float yRot = MinecraftAngles.yRot(f);
        float xRot = MinecraftAngles.xRot(f);
        this.yaw = Math.toRadians(yRot);
        this.pitch = Math.toRadians(xRot);
        // What is left after taking out yaw and pitch is a turn around the forward axis.
        Quat rest = MinecraftAngles.orientation(yRot, xRot).conjugate().mul(orientation).normalize();
        this.roll = 2 * Math.atan2(rest.z, rest.w);
    }

    /** A world-relative pose (offset from {@code base}, world axes) placed at {@code base}. */
    static BodyPart at(Vec3 base, Pose pose) {
        return new BodyPart(base.add(pose.position.x, pose.position.y, pose.position.z), pose.orientation);
    }

    /** The same part moved by {@code -offset}. */
    BodyPart minus(Vec3 offset) {
        return new BodyPart(pos.subtract(offset), orientation);
    }

    @Override public Vec3 getPos() { return pos; }

    @Override public Vec3 getDir() { return dir; }

    @Override public double getPitch() { return pitch; }

    @Override public double getYaw() { return yaw; }

    @Override public double getRoll() { return roll; }

    @Override
    public Quaternionfc getRotation() {
        return new Quaternionf((float) orientation.x, (float) orientation.y, (float) orientation.z, (float) orientation.w);
    }

    @Override
    public String toString() { return "BodyPart[" + pos + ", dir " + dir + "]"; }
}
