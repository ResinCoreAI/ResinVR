// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

import ai.resincore.resinvr.core.math.Pose;

/** Everything a runtime predicts for the frame that is about to be drawn. */
public final class FrameInfo {
    /** False when the runtime wants no image this frame (headset off, app hidden). Still call endFrame. */
    public final boolean shouldRender;
    public final Pose head;
    public final EyeView[] eyes;
    public final ControllerState left;
    public final ControllerState right;

    public FrameInfo(boolean shouldRender, Pose head, EyeView[] eyes, ControllerState left, ControllerState right) {
        this.shouldRender = shouldRender;
        this.head = head;
        this.eyes = eyes;
        this.left = left;
        this.right = right;
    }

    public ControllerState controller(Hand hand) {
        return hand == Hand.LEFT ? left : right;
    }
}
