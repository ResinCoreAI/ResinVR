// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.comfort.ComfortVignette;
import ai.resincore.resinvr.core.comfort.LazyFollow;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComfortTest {
    private static final double EPS = 1e-9;

    @Test
    void standingStillOrDriftingLeavesTheViewOpen() {
        assertEquals(0, ComfortVignette.target(0, 0), EPS);
        assertEquals(0, ComfortVignette.target(0.4, 0), EPS);
        assertFalse(ComfortVignette.visible(0, 1));
    }

    @Test
    void walkingClosesMostOfTheWayAndSprintingAllTheWay() {
        double walk = ComfortVignette.target(4.3, 0);
        assertTrue(walk > 0.7 && walk < 1, "walk " + walk);
        assertEquals(1, ComfortVignette.target(5.6, 0), EPS);
        assertEquals(1, ComfortVignette.target(0, Math.toRadians(120)), EPS);
        assertEquals(0.5, ComfortVignette.target(0, Math.toRadians(-45)), EPS);
    }

    @Test
    void closesQuicklyAndOpensMoreSlowly() {
        ComfortVignette v = new ComfortVignette();
        double closed = v.update(1, 0.1);
        assertTrue(closed > 0.7, "closed " + closed);
        ComfortVignette w = new ComfortVignette();
        w.update(1, 10);
        double opened = w.update(0, 0.1);
        assertTrue(opened > 0.6, "opened " + opened);
        for (int i = 0; i < 100; i++) w.update(0, 0.1);
        assertEquals(0, w.amount(), EPS);
    }

    @Test
    void strengthScalesHowFarItCloses() {
        assertEquals(ComfortVignette.OPEN_ANGLE, ComfortVignette.clearAngle(1, 0), EPS);
        assertEquals(ComfortVignette.CLOSED_ANGLE, ComfortVignette.clearAngle(1, 1), EPS);
        double half = ComfortVignette.clearAngle(1, 0.5);
        assertEquals((ComfortVignette.OPEN_ANGLE + ComfortVignette.CLOSED_ANGLE) / 2, half, EPS);
        assertFalse(ComfortVignette.visible(1, 0));
        assertTrue(ComfortVignette.visible(1, 0.5));
    }

    @Test
    void lookingAroundLeavesTheHudWhereItIs() {
        LazyFollow f = new LazyFollow();
        assertEquals(0, f.update(0, 0.016), EPS);
        assertEquals(0, f.update(Math.toRadians(25), 1), EPS);
        assertEquals(0, f.update(Math.toRadians(-25), 1), EPS);
    }

    @Test
    void turningFurtherBringsItBackInFront() {
        LazyFollow f = new LazyFollow();
        f.update(0, 0.016);
        double target = Math.toRadians(60);
        double first = f.update(target, 0.05);
        assertTrue(first > 0 && first < target, "first " + first);
        for (int i = 0; i < 60; i++) f.update(target, 0.05);
        assertEquals(target, f.update(target, 0.05), LazyFollow.SETTLE);
        // Settled: small looks around the new heading leave it alone again.
        double settled = f.update(target, 0.05);
        assertEquals(settled, f.update(target + Math.toRadians(20), 1), EPS);
    }

    @Test
    void followsTheShortWayAcrossTheBackOfTheCircle() {
        LazyFollow f = new LazyFollow();
        f.update(Math.toRadians(170), 0.016);
        double next = f.update(Math.toRadians(-150), 0.05);
        // From 170 toward -150 (= 210) is +40 degrees, so it moves up past 170, not down.
        assertTrue(next > Math.toRadians(170) || next < Math.toRadians(-150), "next " + Math.toDegrees(next));
    }
}
