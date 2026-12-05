// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

import ai.resincore.resinvr.core.math.Pose;

/**
 * One controller as the runtime reports it, in tracking (stage) space.
 * Buttons follow the common layout of current controllers: a trigger, a grip, a thumbstick,
 * two face buttons (A/B on the right, X/Y on the left) and a menu button.
 */
public final class ControllerState {
    public static final ControllerState INACTIVE = new ControllerState(false, Pose.IDENTITY, Pose.IDENTITY,
            0, 0, 0, 0, false, false, false, false);

    /** False when the controller is off, out of view or not bound. */
    public final boolean active;
    /** Pointing pose: origin at the tip, -Z along the pointing ray. */
    public final Pose aim;
    /** Holding pose: origin in the palm, -Z along the closed fist. */
    public final Pose grip;
    public final float trigger;
    public final float squeeze;
    public final float stickX;
    public final float stickY;
    public final boolean primary;
    public final boolean secondary;
    public final boolean stickClick;
    public final boolean menu;

    public ControllerState(boolean active, Pose aim, Pose grip, float trigger, float squeeze,
                           float stickX, float stickY, boolean primary, boolean secondary,
                           boolean stickClick, boolean menu) {
        this.active = active;
        this.aim = aim;
        this.grip = grip;
        this.trigger = trigger;
        this.squeeze = squeeze;
        this.stickX = stickX;
        this.stickY = stickY;
        this.primary = primary;
        this.secondary = secondary;
        this.stickClick = stickClick;
        this.menu = menu;
    }
}
