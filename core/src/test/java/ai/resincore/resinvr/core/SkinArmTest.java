// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.body.SkinArm;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.Hand;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkinArmTest {
    private static final double EPS = 1e-9;
    private static final Pose AT_ORIGIN = new Pose(Vec3.ZERO, Quat.IDENTITY);

    @Test
    void wideRightArmUsesTheRightArmPixels() {
        List<SkinArm.Face> faces = SkinArm.faces(Hand.RIGHT, false, false, AT_ORIGIN, 1);
        assertEquals(6, faces.size());
        SkinArm.Face front = faces.get(3);
        // Right arm box starts at (40, 16); the front is (44, 20) to (48, 32).
        assertEquals(44 / 64f, front.u[0], EPS);
        assertEquals(20 / 64f, front.v[0], EPS);
        assertEquals(48 / 64f, front.u[1], EPS);
        assertEquals(32 / 64f, front.v[2], EPS);
    }

    @Test
    void slimLeftSleeveIsNarrowerAndUsesTheSleevePixels() {
        SkinArm.Face front = SkinArm.faces(Hand.LEFT, true, true, AT_ORIGIN, 1).get(3);
        // Left sleeve box starts at (48, 48); a slim front is 3 pixels wide.
        assertEquals(52 / 64f, front.u[0], EPS);
        assertEquals(55 / 64f, front.u[1], EPS);
    }

    @Test
    void armRunsBackFromTheFistWithTheFrontUp() {
        List<SkinArm.Face> faces = SkinArm.faces(Hand.RIGHT, false, false, AT_ORIGIN, 1);
        double minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (SkinArm.Face f : faces)
            for (Vec3 c : f.corners) {
                minZ = Math.min(minZ, c.z);
                maxZ = Math.max(maxZ, c.z);
            }
        assertEquals(-SkinArm.HAND_AHEAD, minZ, EPS);
        assertEquals(-SkinArm.HAND_AHEAD + 12 * SkinArm.PIXEL, maxZ, EPS);
        for (Vec3 c : faces.get(3).corners) assertTrue(c.y > 0, "front face is on top: " + c);
        for (Vec3 c : faces.get(2).corners) assertTrue(c.x > 0, "right side is on the right: " + c);
    }

    @Test
    void followsTheGripPose() {
        // Turned 90 degrees left: the arm now runs along +X behind a fist pointing at -X.
        Pose grip = new Pose(new Vec3(1, 2, 3), Quat.yaw(Math.PI / 2));
        for (Vec3 c : SkinArm.faces(Hand.LEFT, false, false, grip, 1).get(1).corners) {
            assertEquals(1 - SkinArm.HAND_AHEAD, c.x, 1e-6, "hand end of " + c);
        }
    }

    @Test
    void sleeveIsLargerThanTheArm() {
        Vec3 arm = SkinArm.faces(Hand.RIGHT, false, false, AT_ORIGIN, 1).get(2).corners[0];
        Vec3 sleeve = SkinArm.faces(Hand.RIGHT, false, true, AT_ORIGIN, 1).get(2).corners[0];
        assertTrue(sleeve.x > arm.x);
    }
}
