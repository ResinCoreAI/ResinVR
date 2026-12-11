// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.data;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Up to 200 ticks of poses, newest first. Speeds are in blocks per tick. With
 * {@code playerPositionRelative} the player's own movement is taken out.
 * Arguments outside 0..200 throw {@link IllegalArgumentException}.
 */
public interface VRPoseHistory {
    int ticksOfHistory();

    List<VRPose> getAllHistoricalData();

    default @Nullable VRPose getHistoricalData(int ticksBack) throws IllegalArgumentException {
        return getHistoricalData(ticksBack, false);
    }

    @Nullable VRPose getHistoricalData(int ticksBack, boolean playerPositionRelative) throws IllegalArgumentException;

    default @Nullable Vec3 netMovement(VRBodyPart bodyPart, int maxTicksBack) throws IllegalArgumentException {
        return netMovement(bodyPart, maxTicksBack, false);
    }

    @Nullable Vec3 netMovement(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) throws IllegalArgumentException;

    default @Nullable Vec3 averageVelocity(VRBodyPart bodyPart, int maxTicksBack) throws IllegalArgumentException {
        return averageVelocity(bodyPart, maxTicksBack, false);
    }

    @Nullable Vec3 averageVelocity(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) throws IllegalArgumentException;

    default double averageSpeed(VRBodyPart bodyPart, int maxTicksBack) throws IllegalArgumentException {
        return averageSpeed(bodyPart, maxTicksBack, false);
    }

    double averageSpeed(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) throws IllegalArgumentException;

    default @Nullable Vec3 averagePosition(VRBodyPart bodyPart, int maxTicksBack) throws IllegalArgumentException {
        return averagePosition(bodyPart, maxTicksBack, false);
    }

    @Nullable Vec3 averagePosition(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) throws IllegalArgumentException;
}
