// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.math.Fov;
import ai.resincore.resinvr.core.math.MinecraftAngles;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.tracking.PlaySpace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MathTest {
    private static final double EPS = 1e-6;

    private static void near(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, EPS, "x of " + actual);
        assertEquals(expected.y, actual.y, EPS, "y of " + actual);
        assertEquals(expected.z, actual.z, EPS, "z of " + actual);
    }

    @Test
    void yawTurnsLeft() {
        // 90 degrees to the left of -Z is -X.
        near(new Vec3(-1, 0, 0), Quat.yaw(Math.PI / 2).forward());
        assertEquals(Math.PI / 2, Quat.yaw(Math.PI / 2).yaw(), EPS);
    }

    @Test
    void pitchLooksUp() {
        near(new Vec3(0, 1, 0), Quat.pitch(Math.PI / 2).forward());
        assertEquals(0.3, Quat.yaw(1.0).mul(Quat.pitch(0.3)).pitch(), EPS);
    }

    @Test
    void lookAlongFacesTheDirection() {
        Vec3 dir = new Vec3(1, -0.5, 2).normalize();
        Quat q = Quat.lookAlong(dir, Vec3.UP);
        near(dir, q.forward());
        assertEquals(0, q.right().y, EPS, "no roll");
    }

    @Test
    void poseInverseUndoesCompose() {
        Pose a = new Pose(new Vec3(1, 2, 3), Quat.fromYawPitchRoll(0.4, -0.2, 0.1));
        Pose b = new Pose(new Vec3(-0.5, 0.1, 0.7), Quat.fromYawPitchRoll(-1.0, 0.3, 0));
        Pose back = a.inverse().compose(a.compose(b));
        near(b.position, back.position);
        near(b.forward(), back.forward());
    }

    @Test
    void minecraftAnglesMatchTheGame() {
        // yRot 0 faces south (+Z), yRot 90 faces west (-X), xRot 90 looks down.
        near(new Vec3(0, 0, 1), MinecraftAngles.orientation(0, 0).forward());
        near(new Vec3(-1, 0, 0), MinecraftAngles.orientation(90, 0).forward());
        near(new Vec3(0, -1, 0), MinecraftAngles.orientation(0, 90).forward());
        assertEquals(37f, MinecraftAngles.yRot(MinecraftAngles.orientation(37, 0).forward()), 1e-3);
        assertEquals(-20f, MinecraftAngles.xRot(MinecraftAngles.orientation(37, -20).forward()), 1e-3);
    }

    @Test
    void symmetricProjectionMatchesPerspective() {
        float[] m = Fov.symmetric(Math.toRadians(90), 1).projection(0.05f, 100f);
        assertEquals(1, m[0], 1e-6);
        assertEquals(1, m[5], 1e-6);
        assertEquals(0, m[8], 1e-6);
        assertEquals(-1, m[11], 1e-6);
    }

    @Test
    void asymmetricProjectionShiftsCenter() {
        // Wider on the left: the image center moves right in clip space, which is a negative m[8].
        Fov fov = new Fov(Math.toRadians(-50), Math.toRadians(40), Math.toRadians(45), Math.toRadians(-45));
        float[] m = fov.projection(0.05f, 100f);
        assertEquals((Math.tan(Math.toRadians(40)) + Math.tan(Math.toRadians(-50)))
                / (Math.tan(Math.toRadians(40)) - Math.tan(Math.toRadians(-50))), m[8], 1e-6);
    }

    @Test
    void recenterPutsHeadAtEyesFacingPlayer() {
        PlaySpace space = new PlaySpace();
        Pose head = new Pose(new Vec3(0.3, 1.7, -0.2), Quat.yaw(0.8));
        space.recenter(head, MinecraftAngles.coreYaw(90)); // player faces west
        Pose rel = space.toWorldRelative(head);
        near(Vec3.ZERO, rel.position);
        near(new Vec3(-1, 0, 0), rel.forward());
    }

    @Test
    void turningKeepsHeadInPlace() {
        PlaySpace space = new PlaySpace();
        Pose head = new Pose(new Vec3(0.3, 1.7, -0.2), Quat.IDENTITY);
        space.recenter(new Pose(Vec3.ZERO, Quat.IDENTITY), 0);
        Vec3 before = space.offset(head.position);
        space.turn(Math.toRadians(30), head.position);
        near(before, space.offset(head.position));
        assertEquals(Math.toRadians(30), space.orientation(head.orientation).yaw(), EPS);
    }
}
