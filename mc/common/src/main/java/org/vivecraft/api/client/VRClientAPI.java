// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client;

import ai.resincore.resinvr.mc.vivecraft.ClientBridge;
import org.jetbrains.annotations.Nullable;
import org.vivecraft.api.client.data.CloseKeyboardContext;
import org.vivecraft.api.client.data.OpenKeyboardContext;
import org.vivecraft.api.client.event.VivecraftClientRegistrationEvent;
import org.vivecraft.api.data.FBTMode;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.api.data.VRPoseHistory;

import java.util.function.Consumer;

/** Client entry point for the local player. */
public interface VRClientAPI {
    static VRClientAPI instance() { return ClientBridge.INSTANCE; }

    /** Must be called before the game loop starts. */
    void addClientRegistrationHandler(Consumer<VivecraftClientRegistrationEvent> handler) throws IllegalStateException;

    boolean isVRInitialized();

    boolean isVRActive();

    @Nullable VRPose getLatestRoomPose();

    @Nullable VRPose getPostTickRoomPose();

    @Nullable VRPose getPreTickWorldPose();

    @Nullable VRPose getPostTickWorldPose();

    @Nullable VRPose getWorldRenderPose();

    @Nullable VRPoseHistory getHistoricalVRPoses();

    /** Full strength at 160 Hz; {@code duration} in seconds. */
    default void triggerHapticPulse(VRBodyPart bodyPart, float duration) {
        triggerHapticPulse(bodyPart, duration, 160F, 1F, 0F);
    }

    void triggerHapticPulse(VRBodyPart bodyPart, float duration, float frequency, float amplitude, float delay);

    boolean isSeated();

    boolean isLeftHanded();

    FBTMode getFBTMode();

    float getWorldScale();

    boolean openKeyboard(OpenKeyboardContext openKeyboardContext);

    boolean closeKeyboard(CloseKeyboardContext closeKeyboardContext);
}
