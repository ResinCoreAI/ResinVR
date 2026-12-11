// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.data;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionfc;

/**
 * Where a body part is and which way it faces, in Minecraft world coordinates.
 * In Resin VR the angles follow Minecraft's own entity angles, in radians: yaw 0 faces south (+Z) and
 * grows clockwise seen from above, pitch is positive looking down. The rotation turns -Z (forward) into
 * {@link #getDir()}.
 */
public interface VRBodyPartData {
    Vec3 getPos();

    Vec3 getDir();

    double getPitch();

    double getYaw();

    double getRoll();

    Quaternionfc getRotation();
}
