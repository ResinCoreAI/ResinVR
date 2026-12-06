// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.body.HeldItem;
import ai.resincore.resinvr.core.body.SkinArm;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.Hand;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HeldItemTest {
    private static final double EPS = 1e-9;
    private static final Pose AT_ORIGIN = new Pose(Vec3.ZERO, Quat.IDENTITY);

    private static void assertVec(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, EPS, "x of " + actual);
        assertEquals(expected.y, actual.y, EPS, "y of " + actual);
        assertEquals(expected.z, actual.z, EPS, "z of " + actual);
    }

    @Test
    void armFrameRunsTheForearmAlongGripUpAndFacesTheFrontAlongTheFist() {
        Quat arm = SkinArm.armFrame(AT_ORIGIN).orientation;
        assertVec(new Vec3(0, 1, 0), arm.rotate(new Vec3(0, 0, 1)));   // toward the shoulder
        assertVec(new Vec3(0, 0, -1), arm.rotate(new Vec3(0, 1, 0)));  // front skin
        assertVec(new Vec3(1, 0, 0), arm.rotate(new Vec3(1, 0, 0)));   // character's right
    }

    @Test
    void handEndOfTheModelLandsOnTheDrawnHandEnd() {
        HeldItem.Placement right = HeldItem.placement(Hand.RIGHT, false, AT_ORIGIN, 1);
        assertVec(new Vec3(0, 0, -SkinArm.HAND_AHEAD), right.apply(new Vec3(-1 / 16.0, 10 / 16.0, 0)));
        HeldItem.Placement slimLeft = HeldItem.placement(Hand.LEFT, true, AT_ORIGIN, 1);
        assertVec(new Vec3(0, 0, -SkinArm.HAND_AHEAD), slimLeft.apply(new Vec3(0.5 / 16.0, 10 / 16.0, 0)));
    }

    @Test
    void modelDirectionsFollowTheArm() {
        Quat r = HeldItem.placement(Hand.RIGHT, false, AT_ORIGIN, 1).rotation;
        assertVec(new Vec3(0, 0, -1), r.rotate(new Vec3(0, 1, 0)));  // down the arm: toward the hand end
        assertVec(new Vec3(0, 1, 0), r.rotate(new Vec3(0, 0, -1)));  // character's front: front skin
        assertVec(new Vec3(-1, 0, 0), r.rotate(new Vec3(1, 0, 0)));  // character's left
    }

    @Test
    void scalesWithTheWorld() {
        double one = HeldItem.placement(Hand.RIGHT, false, AT_ORIGIN, 1).scale;
        double two = HeldItem.placement(Hand.RIGHT, false, AT_ORIGIN, 2).scale;
        assertEquals(2 * one, two, EPS);
        assertEquals(SkinArm.PIXEL * 16 * HeldItem.ITEM_SIZE, one, EPS);
    }
}
