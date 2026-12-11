// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.server;

import ai.resincore.resinvr.mc.vivecraft.CommonBridge;
import net.minecraft.server.level.ServerPlayer;
import org.vivecraft.api.data.VRBodyPart;

/** Server entry point. */
public interface VRServerAPI {
    static VRServerAPI instance() { return CommonBridge.INSTANCE; }

    default void sendHapticPulse(ServerPlayer player, VRBodyPart bodyPart, float duration) {
        sendHapticPulse(player, bodyPart, duration, 160F, 1F, 0F);
    }

    void sendHapticPulse(ServerPlayer player, VRBodyPart bodyPart, float duration, float frequency, float amplitude, float delay);
}
