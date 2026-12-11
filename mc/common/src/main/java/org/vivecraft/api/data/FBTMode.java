// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.data;

/** Which body parts are tracked. Resin VR tracks the head and both hands. */
public enum FBTMode {
    ARMS_ONLY,
    ARMS_LEGS,
    WITH_JOINTS;

    public boolean bodyPartAvailable(VRBodyPart bodyPart) {
        if (bodyPart == null) return false;
        switch (bodyPart) {
            case HEAD:
            case MAIN_HAND:
            case OFF_HAND:
                return true;
            case WAIST:
            case LEFT_FOOT:
            case RIGHT_FOOT:
                return this != ARMS_ONLY;
            default:
                return this == WITH_JOINTS;
        }
    }
}
