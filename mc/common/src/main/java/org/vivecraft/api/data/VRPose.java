// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.data;

import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;

/** The tracked body parts of a player at one moment. */
public interface VRPose {
    /** Null when the part is not tracked in {@link #getFBTMode()}. */
    @Nullable VRBodyPartData getBodyPartData(VRBodyPart vrBodyPart);

    FBTMode getFBTMode();

    boolean isSeated();

    boolean isLeftHanded();

    default VRBodyPartData getHead() { return getBodyPartData(VRBodyPart.HEAD); }

    default VRBodyPartData getHand(InteractionHand hand) { return getBodyPartData(VRBodyPart.fromInteractionHand(hand)); }

    default VRBodyPartData getMainHand() { return getBodyPartData(VRBodyPart.MAIN_HAND); }

    default VRBodyPartData getOffHand() { return getBodyPartData(VRBodyPart.OFF_HAND); }
}
