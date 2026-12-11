// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.data;

import net.minecraft.world.InteractionHand;

/** A tracked body part. MAIN_HAND is the hand the player points with. */
public enum VRBodyPart {
    MAIN_HAND,
    OFF_HAND,
    RIGHT_FOOT,
    LEFT_FOOT,
    WAIST,
    RIGHT_KNEE,
    LEFT_KNEE,
    RIGHT_ELBOW,
    LEFT_ELBOW,
    HEAD;

    /** The same part on the other side; itself when there is none. */
    public VRBodyPart opposite() {
        switch (this) {
            case MAIN_HAND: return OFF_HAND;
            case OFF_HAND: return MAIN_HAND;
            case RIGHT_FOOT: return LEFT_FOOT;
            case LEFT_FOOT: return RIGHT_FOOT;
            case RIGHT_KNEE: return LEFT_KNEE;
            case LEFT_KNEE: return RIGHT_KNEE;
            case RIGHT_ELBOW: return LEFT_ELBOW;
            case LEFT_ELBOW: return RIGHT_ELBOW;
            default: return this;
        }
    }

    public static VRBodyPart fromInteractionHand(InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND ? OFF_HAND : MAIN_HAND;
    }

    public boolean availableInMode(FBTMode fbtMode) {
        return fbtMode != null && fbtMode.bodyPartAvailable(this);
    }

    public boolean isFoot() { return this == RIGHT_FOOT || this == LEFT_FOOT; }

    public boolean isHand() { return this == MAIN_HAND || this == OFF_HAND; }
}
