// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.core.input.Action;
import ai.resincore.resinvr.core.input.GameInput;
import ai.resincore.resinvr.core.input.InputMapper;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.runtime.ControllerState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputMapperTest {
    private static ControllerState pad(float trigger, float sx, float sy, boolean a) {
        return new ControllerState(true, Pose.IDENTITY, Pose.IDENTITY, trigger, 0, sx, sy, a, false, false, false);
    }

    @Test
    void snapTurnFiresOncePerFlick() {
        InputMapper m = new InputMapper(new VrConfig());
        ControllerState idle = pad(0, 0, 0, false);
        GameInput first = m.map(idle, pad(0, 1, 0, false), 0.016);
        GameInput held = m.map(idle, pad(0, 1, 0, false), 0.016);
        m.map(idle, pad(0, 0, 0, false), 0.016);
        GameInput again = m.map(idle, pad(0, -1, 0, false), 0.016);
        assertEquals(-Math.toRadians(30), first.turn, 1e-9, "right flick turns right (negative)");
        assertEquals(0, held.turn, 1e-9);
        assertEquals(Math.toRadians(30), again.turn, 1e-9);
    }

    @Test
    void triggerUsesHysteresisAndEdges() {
        InputMapper m = new InputMapper(new VrConfig());
        ControllerState idle = pad(0, 0, 0, false);
        GameInput press = m.map(idle, pad(0.7f, 0, 0, false), 0.016);
        GameInput half = m.map(idle, pad(0.5f, 0, 0, false), 0.016);
        GameInput release = m.map(idle, pad(0.3f, 0, 0, false), 0.016);
        assertTrue(press.pressed.contains(Action.ATTACK));
        assertTrue(half.held.contains(Action.ATTACK));
        assertFalse(half.pressed.contains(Action.ATTACK));
        assertTrue(release.released.contains(Action.ATTACK));
    }

    @Test
    void leftStickWalksWithDeadzone() {
        InputMapper m = new InputMapper(new VrConfig());
        GameInput small = m.map(pad(0, 0.1f, 0.1f, false), pad(0, 0, 0, false), 0.016);
        GameInput full = m.map(pad(0, 0, 1, false), pad(0, 0, 0, false), 0.016);
        assertFalse(small.hasMovement());
        assertEquals(1, full.forward, 1e-6);
    }
}
