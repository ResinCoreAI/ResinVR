// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.input;

import java.util.EnumSet;
import java.util.Set;

/** Controller input turned into game terms for one update. */
public final class GameInput {
    /** Walk forward (positive) or back, -1..1, relative to where the player faces. */
    public final float forward;
    /** Walk right (positive) or left, -1..1. */
    public final float strafe;
    /** Room turn to apply now, radians, positive = left. */
    public final double turn;
    /** Actions whose control is held down. */
    public final Set<Action> held;
    /** Actions whose control went down since the last update. */
    public final Set<Action> pressed;
    /** Actions whose control went up since the last update. */
    public final Set<Action> released;

    public GameInput(float forward, float strafe, double turn, Set<Action> held, Set<Action> pressed, Set<Action> released) {
        this.forward = forward;
        this.strafe = strafe;
        this.turn = turn;
        this.held = held;
        this.pressed = pressed;
        this.released = released;
    }

    public static GameInput none() {
        return new GameInput(0, 0, 0, EnumSet.noneOf(Action.class), EnumSet.noneOf(Action.class), EnumSet.noneOf(Action.class));
    }

    public boolean hasMovement() { return forward != 0 || strafe != 0; }
}
