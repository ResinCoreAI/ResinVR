// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.body.ShieldGesture;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShieldGestureTest {
    private static final Vec3 EYES = new Vec3(0, 1.6, 0);
    private static final Pose LEVEL_HEAD = new Pose(EYES, Quat.IDENTITY);
    /** A grip whose fist, and so the shield's face, points straight ahead (-Z). */
    private static final Quat FACING_FRONT = Quat.IDENTITY;

    /** A grip {@code ahead} meters in front of the eyes and {@code below} meters below them, looking down -Z. */
    private static Pose hand(double ahead, double below, Quat orientation) {
        return new Pose(EYES.add(-0.15, -below, -ahead), orientation);
    }

    @Test
    void shieldHeldUpInFrontBlocks() {
        assertTrue(new ShieldGesture().update(LEVEL_HEAD, hand(0.35, 0.30, FACING_FRONT), 1));
    }

    @Test
    void shieldAtTheHipDoesNotBlock() {
        assertFalse(new ShieldGesture().update(LEVEL_HEAD, hand(0.25, 0.80, FACING_FRONT), 1));
    }

    @Test
    void handRestingInFrontOfTheBellyDoesNotBlock() {
        assertFalse(new ShieldGesture().update(LEVEL_HEAD, hand(0.30, 0.50, Quat.pitch(Math.toRadians(30))), 1));
    }

    @Test
    void shieldCloseToTheBodyDoesNotBlock() {
        assertFalse(new ShieldGesture().update(LEVEL_HEAD, hand(0.05, 0.30, FACING_FRONT), 1));
    }

    @Test
    void shieldFacingUpOrSidewaysDoesNotBlock() {
        assertFalse(new ShieldGesture().update(LEVEL_HEAD, hand(0.35, 0.30, Quat.pitch(Math.PI / 2)), 1));
        assertFalse(new ShieldGesture().update(LEVEL_HEAD, hand(0.35, 0.30, Quat.yaw(Math.PI / 2)), 1));
    }

    @Test
    void slightlyTiltedShieldStillBlocks() {
        // Fist pointing 40 degrees up, as a controller is often held.
        assertTrue(new ShieldGesture().update(LEVEL_HEAD, hand(0.35, 0.30, Quat.pitch(Math.toRadians(40))), 1));
    }

    @Test
    void lowerLimitsAreLooserThanRaiseLimits() {
        ShieldGesture held = new ShieldGesture();
        assertTrue(held.update(LEVEL_HEAD, hand(0.35, 0.30, FACING_FRONT), 1));
        // Between the two limits: a raised shield stays up, a lowered one stays down.
        assertTrue(held.update(LEVEL_HEAD, hand(0.20, 0.48, FACING_FRONT), 1));
        assertFalse(new ShieldGesture().update(LEVEL_HEAD, hand(0.20, 0.48, FACING_FRONT), 1));
        // Past the lower limit it drops.
        assertFalse(held.update(LEVEL_HEAD, hand(0.20, 0.60, FACING_FRONT), 1));
        assertFalse(held.isRaised());
    }

    @Test
    void frontFollowsTheHeadWhenLookingDownOrTurned() {
        Pose lookingDown = new Pose(EYES, Quat.pitch(Math.toRadians(-70)));
        assertTrue(new ShieldGesture().update(lookingDown, hand(0.35, 0.30, FACING_FRONT), 1));

        Quat turned = Quat.yaw(Math.PI / 2);
        Pose turnedHead = new Pose(EYES, turned);
        Vec3 front = turned.forward();
        Pose inFront = new Pose(EYES.add(front.scale(0.35)).add(0, -0.3, 0), turned);
        assertTrue(new ShieldGesture().update(turnedHead, inFront, 1));
        // The same grip turned back to the old front now faces sideways.
        assertFalse(new ShieldGesture().update(turnedHead, new Pose(inFront.position, FACING_FRONT), 1));
    }

    @Test
    void distancesGrowWithWorldScale() {
        assertFalse(new ShieldGesture().update(LEVEL_HEAD, hand(0.30, 0.30, FACING_FRONT), 2));
        assertTrue(new ShieldGesture().update(LEVEL_HEAD, hand(0.60, 0.60, FACING_FRONT), 2));
    }
}
