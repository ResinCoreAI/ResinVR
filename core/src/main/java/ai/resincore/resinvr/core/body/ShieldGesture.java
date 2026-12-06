// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.body;

import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Vec3;

/**
 * Blocking with a shield by holding it up, with no button: the shield blocks while the hand that
 * holds it is in front of the body, at upper-chest height or above, with the shield's face turned
 * forward. A hand resting in front of the belly, pointing ahead as controllers are often held,
 * does not block.
 *
 * <p>Raising and lowering use different limits (hysteresis), so a shield held near a limit does not
 * flicker between blocking and not blocking. The shield's face is the side the drawn shield shows
 * to the front, which is the way the fist points (grip -Z, see {@link SkinArm#armFrame}).
 *
 * <p>Distances are in meters at world scale 1 and grow with the world scale.
 */
public final class ShieldGesture {
    /** The hand must be at least this far in front of the eyes to start blocking, meters. */
    public static final double RAISE_AHEAD = 0.25;
    /** Blocking stops when the hand comes closer than this. */
    public static final double LOWER_AHEAD = 0.15;
    /** The hand must be at most this far below the eyes to start blocking (about the upper chest). */
    public static final double RAISE_BELOW = 0.40;
    /** Blocking stops when the hand drops lower than this (about the lower ribs). */
    public static final double LOWER_BELOW = 0.55;
    /** Cosine of the largest angle between the shield's face and the front to start blocking (about 66 degrees). */
    public static final double RAISE_FACING = 0.40;
    /** Blocking stops when the face turns further away than this (about 81 degrees). */
    public static final double LOWER_FACING = 0.15;

    private boolean raised;

    /**
     * Updates the gesture for one tick.
     *
     * @param head  the head pose
     * @param grip  the grip pose of the hand holding the shield, in the same space
     * @param scale world scale: 1 for normal size
     * @return whether the shield is held up to block
     */
    public boolean update(Pose head, Pose grip, double scale) {
        Vec3 front = front(head);
        Vec3 rel = grip.position.sub(head.position).scale(1 / scale);
        double ahead = rel.dot(front);
        double below = -rel.y;
        double facing = face(grip).dot(front);
        if (raised) {
            raised = ahead >= LOWER_AHEAD && below <= LOWER_BELOW && facing >= LOWER_FACING;
        } else {
            raised = ahead >= RAISE_AHEAD && below <= RAISE_BELOW && facing >= RAISE_FACING;
        }
        return raised;
    }

    public boolean isRaised() { return raised; }

    /** Forgets the state, as when the shield leaves the hand. */
    public void reset() { raised = false; }

    /** The way the shield's face points for a grip pose. */
    public static Vec3 face(Pose grip) {
        return grip.orientation.forward();
    }

    /**
     * The level direction the player faces. Looking far up or down leaves little of the view
     * direction level, so the top of the head, which then tips forward or back, helps out.
     */
    static Vec3 front(Pose head) {
        Vec3 forward = head.forward();
        Vec3 up = head.up();
        Vec3 level = (forward.y < 0 ? forward.add(up) : forward.sub(up)).horizontal();
        return level.lengthSquared() < 1e-12 ? Vec3.FORWARD : level.normalize();
    }
}
