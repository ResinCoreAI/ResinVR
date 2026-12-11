// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.body.MotionHistory;
import ai.resincore.resinvr.core.math.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MotionHistoryTest {
    // A hand that moved +1 x per tick for three ticks, then 2 back on z; newest first.
    private static final Vec3[] PATH = {
            new Vec3(3, 0, -2), new Vec3(3, 0, 0), new Vec3(2, 0, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 0)};

    @Test
    void netMovementAndVelocity() {
        assertEquals(new Vec3(3, 0, -2), MotionHistory.netMovement(PATH, 4));
        assertEquals(new Vec3(0.75, 0, -0.5), MotionHistory.averageVelocity(PATH, 4));
        // Clamped to the samples there are.
        assertEquals(new Vec3(3, 0, -2), MotionHistory.netMovement(PATH, 200));
        assertEquals(new Vec3(0, 0, -2), MotionHistory.netMovement(PATH, 1));
    }

    @Test
    void speedFollowsThePath() {
        assertEquals((2 + 1 + 1 + 1) / 4.0, MotionHistory.averageSpeed(PATH, 4), 1e-9);
        assertEquals(2, MotionHistory.averageSpeed(PATH, 1), 1e-9);
    }

    @Test
    void averagePosition() {
        assertEquals(new Vec3(1.8, 0, -0.4), MotionHistory.averagePosition(PATH, 4));
        assertEquals(PATH[0], MotionHistory.averagePosition(PATH, 0));
    }

    @Test
    void noOlderSample() {
        Vec3[] one = {new Vec3(5, 5, 5)};
        assertEquals(Vec3.ZERO, MotionHistory.netMovement(one, 10));
        assertEquals(Vec3.ZERO, MotionHistory.averageVelocity(one, 10));
        assertEquals(0, MotionHistory.averageSpeed(one, 10));
        assertEquals(one[0], MotionHistory.averagePosition(one, 10));
        assertThrows(IllegalArgumentException.class, () -> MotionHistory.netMovement(one, -1));
    }
}
