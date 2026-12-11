// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.input;

import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.core.runtime.ControllerState;

import java.util.EnumSet;
import java.util.Set;

/**
 * Default control scheme:
 * <ul>
 *   <li>left stick: walk, left stick click: sprint</li>
 *   <li>right stick left/right: turn (snap or smooth), up/down: previous/next hotbar slot</li>
 *   <li>right trigger: attack / break, left trigger or right grip: use / place</li>
 *   <li>A: jump, B: sneak, X: inventory, Y: recenter, menu: pause</li>
 * </ul>
 * Analog inputs use hysteresis so a half-pressed trigger does not flicker.
 */
public final class InputMapper {
    private static final float PRESS = 0.6f;
    private static final float RELEASE = 0.4f;
    private static final float FLICK = 0.75f;
    private static final float FLICK_RESET = 0.35f;

    private final VrConfig config;
    private final EnumSet<Action> held = EnumSet.noneOf(Action.class);
    private boolean rightTrigger;
    private boolean leftTrigger;
    private boolean rightGrip;
    private boolean turnLatched;
    private boolean hotbarLatched;

    public InputMapper(VrConfig config) {
        this.config = config;
    }

    /** @param seconds time since the last call, for smooth turning */
    /** Whether a controller's own use control (left trigger, right grip) is down after the last {@link #map}. */
    public boolean useHeld(ai.resincore.resinvr.core.runtime.Hand hand) {
        return hand == ai.resincore.resinvr.core.runtime.Hand.LEFT ? leftTrigger : rightGrip;
    }

    public GameInput map(ControllerState left, ControllerState right, double seconds) {
        EnumSet<Action> now = EnumSet.noneOf(Action.class);
        EnumSet<Action> pressed = EnumSet.noneOf(Action.class);
        float forward = 0;
        float strafe = 0;
        double turn = 0;

        if (left.active) {
            float dz = config.deadzone;
            float x = deadzone(left.stickX, dz);
            float y = deadzone(left.stickY, dz);
            forward = y;
            strafe = x;
            leftTrigger = hysteresis(leftTrigger, left.trigger);
            if (leftTrigger) now.add(Action.USE);
            if (left.stickClick) now.add(Action.SPRINT);
            if (left.primary) now.add(Action.INVENTORY);
            if (left.secondary) now.add(Action.RECENTER);
            if (left.menu) now.add(Action.PAUSE);
        } else {
            leftTrigger = false;
        }

        if (right.active) {
            rightTrigger = hysteresis(rightTrigger, right.trigger);
            rightGrip = hysteresis(rightGrip, right.squeeze);
            if (rightTrigger) now.add(Action.ATTACK);
            if (rightGrip) now.add(Action.USE);
            if (right.primary) now.add(Action.JUMP);
            if (right.secondary) now.add(Action.SNEAK);
            if (right.menu) now.add(Action.PAUSE);

            float tx = right.stickX;
            if (config.smoothTurn) {
                float x = deadzone(tx, config.deadzone);
                turn = -x * Math.toRadians(config.smoothTurnDegreesPerSecond) * seconds;
            } else if (!turnLatched && Math.abs(tx) > FLICK) {
                turnLatched = true;
                turn = -Math.signum(tx) * Math.toRadians(config.snapTurnDegrees);
            } else if (turnLatched && Math.abs(tx) < FLICK_RESET) {
                turnLatched = false;
            }

            float ty = right.stickY;
            if (!hotbarLatched && Math.abs(ty) > FLICK && Math.abs(ty) > Math.abs(tx)) {
                hotbarLatched = true;
                pressed.add(ty > 0 ? Action.HOTBAR_PREVIOUS : Action.HOTBAR_NEXT);
            } else if (hotbarLatched && Math.abs(ty) < FLICK_RESET) {
                hotbarLatched = false;
            }
        } else {
            rightTrigger = false;
            rightGrip = false;
            turnLatched = false;
            hotbarLatched = false;
        }

        EnumSet<Action> released = EnumSet.noneOf(Action.class);
        for (Action a : now) if (!held.contains(a)) pressed.add(a);
        for (Action a : held) if (!now.contains(a)) released.add(a);
        held.clear();
        held.addAll(now);
        Set<Action> heldCopy = EnumSet.copyOf(now);
        return new GameInput(clamp(forward), clamp(strafe), turn, heldCopy, pressed, released);
    }

    /** Forget held buttons, for example when VR stops, so nothing stays pressed. */
    public Set<Action> releaseAll() {
        EnumSet<Action> released = EnumSet.copyOf(held);
        held.clear();
        rightTrigger = leftTrigger = rightGrip = turnLatched = hotbarLatched = false;
        return released;
    }

    private static boolean hysteresis(boolean was, float value) {
        return was ? value > RELEASE : value > PRESS;
    }

    static float deadzone(float v, float dz) {
        float a = Math.abs(v);
        if (a <= dz) return 0;
        return Math.signum(v) * Math.min(1, (a - dz) / (1 - dz));
    }

    private static float clamp(float v) {
        return Math.max(-1, Math.min(1, v));
    }
}
