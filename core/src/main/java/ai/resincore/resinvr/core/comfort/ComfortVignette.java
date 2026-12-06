// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.comfort;

/**
 * Narrows the view while the game moves the player without their body moving (stick walking,
 * smooth turning, falling, riding, knockback). Motion in the edges of the view is what makes the
 * body feel motion it does not have, so darkening the edges during that motion eases motion
 * sickness. Real head movement never closes it, and it opens again soon after the motion stops.
 */
public final class ComfortVignette {
    /** Slower than this (meters per second) is no motion: standing, small drifts. */
    public static final double START_SPEED = 0.5;
    /** At this speed and above the vignette closes all the way (sprinting is 5.6). */
    public static final double FULL_SPEED = 5.0;
    /** Smooth turning at this rate (radians per second) closes it all the way. */
    public static final double FULL_TURN = Math.toRadians(90);
    /** Time constants, seconds: it closes quickly when motion starts and opens a little slower. */
    public static final double CLOSE_TIME = 0.08;
    public static final double OPEN_TIME = 0.3;
    /** Half-angle of the clear middle when fully closed, and when not closed at all (outside the view). */
    public static final double CLOSED_ANGLE = Math.toRadians(24);
    public static final double OPEN_ANGLE = Math.toRadians(62);
    /** Width of the soft edge between clear and black. */
    public static final double FEATHER = Math.toRadians(14);

    private double amount;

    /** How much the vignette should close for this motion, 0..1. */
    public static double target(double speed, double turnRate) {
        double move = clamp01((speed - START_SPEED) / (FULL_SPEED - START_SPEED));
        double turn = clamp01(Math.abs(turnRate) / FULL_TURN);
        return Math.max(move, turn);
    }

    /** Eases the current amount toward {@code target} over {@code seconds}; returns the new amount. */
    public double update(double target, double seconds) {
        target = clamp01(target);
        double time = target > amount ? CLOSE_TIME : OPEN_TIME;
        amount += (target - amount) * (1 - Math.exp(-Math.max(0, seconds) / time));
        if (amount < 1e-3 && target == 0) amount = 0;
        return amount;
    }

    public double amount() { return amount; }

    public void reset() { amount = 0; }

    /**
     * Half-angle of the clear middle of the view, radians.
     *
     * @param strength the player's setting, 0 (never) to 1 (closes to {@link #CLOSED_ANGLE})
     */
    public static double clearAngle(double amount, double strength) {
        double c = clamp01(amount) * clamp01(strength);
        return OPEN_ANGLE + (CLOSED_ANGLE - OPEN_ANGLE) * c;
    }

    /** Whether there is anything to draw: the soft edge reaches into a normal view. */
    public static boolean visible(double amount, double strength) {
        return clearAngle(amount, strength) < OPEN_ANGLE - Math.toRadians(1);
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }
}
