// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.body;

import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.Hand;

/**
 * Where an item held in a hand goes.
 *
 * <p>Minecraft places items in a character's hand in the arm's model space: the origin at the
 * shoulder pivot, one unit per 16 skin pixels, +Y down the arm toward the hand, -Z toward the
 * character's front and +X toward the character's left. Each item model's "third person" display
 * settings are made for that space, so tools, blocks and flat items all sit in the fist the way
 * their models expect. {@link #placement} maps that space onto a {@link SkinArm} frame, with the
 * arm's hand end on the arm we draw and the item a little larger than the arm's own scale, so it
 * reads well in a headset.
 */
public final class HeldItem {
    private HeldItem() {}

    /** Items are drawn this much larger than the arm's pixel scale. */
    public static final double ITEM_SIZE = 1.5;

    /** Skin pixels per model unit. */
    private static final double PIXELS_PER_UNIT = 16;
    /** Hand end of the arm below the shoulder pivot, in model units (the arm is 12 pixels from 2 above it). */
    private static final double HAND_END_Y = 10 / 16.0;

    /**
     * Model space to arm space: the character's left becomes -X, down the arm becomes -Z (toward the
     * hand end), and the character's front becomes +Y (the side the arm's front skin faces).
     */
    private static final Quat MODEL_TO_ARM = new Quat(0, Math.sqrt(0.5), -Math.sqrt(0.5), 0);

    /** A model-space to world mapping: {@code world = position + rotation * (scale * model)}. */
    public static final class Placement {
        public final Vec3 position;
        public final Quat rotation;
        public final double scale;

        Placement(Vec3 position, Quat rotation, double scale) {
            this.position = position;
            this.rotation = rotation;
            this.scale = scale;
        }

        public Vec3 apply(Vec3 model) {
            return position.add(rotation.rotate(model.scale(scale)));
        }
    }

    /**
     * Maps the arm model space of {@code hand} onto {@code arm} (a {@link SkinArm#armFrame} pose).
     *
     * @param slim  slim (3-pixel) arms put the hand's center half a pixel further in
     * @param scale world scale: 1 for normal size
     */
    public static Placement placement(Hand hand, boolean slim, Pose arm, double scale) {
        // The hand end's center in model space: the arm box is offset one pixel (half for slim) outward.
        double side = (slim ? 0.5 : 1) / 16.0;
        Vec3 handEnd = new Vec3(hand == Hand.RIGHT ? -side : side, HAND_END_Y, 0);
        double s = SkinArm.PIXEL * PIXELS_PER_UNIT * scale * ITEM_SIZE;
        Quat rotation = arm.orientation.mul(MODEL_TO_ARM).normalize();
        Vec3 handInArm = new Vec3(0, 0, -SkinArm.HAND_AHEAD * scale);
        Vec3 position = arm.position.add(arm.orientation.rotate(handInArm)).sub(rotation.rotate(handEnd.scale(s)));
        return new Placement(position, rotation, s);
    }
}
