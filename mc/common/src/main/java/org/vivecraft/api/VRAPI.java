// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api;

import ai.resincore.resinvr.mc.vivecraft.CommonBridge;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.api.data.VRPoseHistory;

/** Common (client and server) entry point. Resin VR answers for the local player only. */
public interface VRAPI {
    static VRAPI instance() { return CommonBridge.INSTANCE; }

    boolean isVRPlayer(Player player);

    @Nullable VRPose getVRPose(Player player);

    @Nullable VRPoseHistory getHistoricalVRPoses(Player player);
}
