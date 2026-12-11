// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client.data;

/** What is being drawn. Resin VR draws LEFT, RIGHT and GUI in VR, VANILLA otherwise. */
public enum RenderPass {
    LEFT,
    RIGHT,
    CENTER,
    THIRD,
    GUI,
    SCOPER,
    SCOPEL,
    CAMERA,
    MIRROR,
    VANILLA;

    public static boolean isFirstPerson(RenderPass pass) {
        return pass == LEFT || pass == RIGHT || pass == CENTER || pass == VANILLA;
    }

    public static boolean isThirdPerson(RenderPass pass) {
        return pass == THIRD || pass == CAMERA;
    }

    /** Whether the pass draws the player's own model. */
    public static boolean renderPlayer(RenderPass pass) {
        return pass != GUI && pass != MIRROR && pass != SCOPER && pass != SCOPEL;
    }
}
