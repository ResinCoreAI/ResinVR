// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.body;

import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.Hand;

import java.util.ArrayList;
import java.util.List;

/**
 * A first-person forearm and hand, shaped and textured like the player's own skin, held at a
 * controller's grip.
 *
 * <p>The texture follows Minecraft's 64x64 player skin layout: each arm is a box 4 pixels wide
 * (3 for slim skins), 4 deep and 12 long, unwrapped as top, bottom, then right side, front, left
 * side and back. A second, slightly larger box carries the sleeve layer.
 *
 * <p>Shapes are built in an arm frame (see {@link #armFrame}): the arm points along -Z, so the hand
 * end sits at the fist and the shoulder end runs back along +Z toward the elbow. The skin's front
 * faces +Y, as when an arm hanging at the side is raised to point forward.
 */
public final class SkinArm {
    private SkinArm() {}

    /** Meters per skin pixel: a wide arm is 10 cm thick and 30 cm long. */
    public static final double PIXEL = 0.025;
    /** How far the hand end of the arm sits in front of the grip point, meters. */
    public static final double HAND_AHEAD = 0.04;
    /** Sleeve boxes are this many pixels larger on every side, like Minecraft's outer layer. */
    public static final double SLEEVE_GROW = 0.25;

    private static final int LENGTH = 12;
    private static final int DEPTH = 4;
    private static final double TEXTURE_SIZE = 64;

    /** One face: four corners in image order (top-left, top-right, bottom-right, bottom-left), UVs in 0..1, v down. */
    public static final class Face {
        public final Vec3[] corners;
        public final float[] u;
        public final float[] v;
        /** Brightness for simple lighting from above, 0..1. */
        public final float shade;

        Face(Vec3[] corners, float u0, float v0, float u1, float v1, float shade) {
            this.corners = corners;
            this.u = new float[] {u0, u1, u1, u0};
            this.v = new float[] {v0, v0, v1, v1};
            this.shade = shade;
        }
    }

    /**
     * The arm frame for a controller's grip pose. In OpenXR's grip pose -Z runs through the closed
     * fist from the little finger to the thumb, the way a held tool points, and the forearm leaves
     * the fist toward +Y. So the arm runs back along grip +Y and its front skin faces grip -Z.
     */
    public static Pose armFrame(Pose grip) {
        return new Pose(grip.position, grip.orientation.mul(Quat.pitch(-Math.PI / 2)).normalize());
    }

    /** Skin pixel where an arm's box starts, {@code {u, v}}: base layer or sleeve layer. */
    static int[] origin(Hand hand, boolean sleeve) {
        if (hand == Hand.RIGHT) return sleeve ? new int[] {40, 32} : new int[] {40, 16};
        return sleeve ? new int[] {48, 48} : new int[] {32, 48};
    }

    /** Width in skin pixels: 3 for slim (Alex-style) skins, 4 for wide ones. */
    static int width(boolean slim) {
        return slim ? 3 : 4;
    }

    /**
     * The six faces of one layer of an arm, in the same space as {@code grip}.
     *
     * @param scale world scale: 1 for normal size
     */
    public static List<Face> faces(Hand hand, boolean slim, boolean sleeve, Pose grip, double scale) {
        int w = width(slim);
        int[] o = origin(hand, sleeve);
        double grow = sleeve ? SLEEVE_GROW : 0;
        double px = PIXEL * scale;
        double hx = (w / 2.0 + grow) * px;
        double hy = (DEPTH / 2.0 + grow) * px;
        double zHand = -HAND_AHEAD * scale - grow * px;
        double zShoulder = -HAND_AHEAD * scale + (LENGTH + grow) * px;

        // Corner in arm space: sx = +1 on the character's right, sy = +1 at the front, sz = +1 at the shoulder.
        Corner c = (sx, sy, sz) -> grip.position.add(grip.orientation.rotate(
                new Vec3(sx * hx, sy * hy, sz > 0 ? zShoulder : zHand)));

        int u = o[0];
        int v = o[1];
        int d = DEPTH;
        List<Face> faces = new ArrayList<>(6);
        // Top (shoulder end); its lower image edge meets the front.
        faces.add(face(new Vec3[] {c.at(1, -1, 1), c.at(-1, -1, 1), c.at(-1, 1, 1), c.at(1, 1, 1)},
                u + d, v, u + d + w, v + d, 0.7f));
        // Bottom (hand end).
        faces.add(face(new Vec3[] {c.at(1, 1, -1), c.at(-1, 1, -1), c.at(-1, -1, -1), c.at(1, -1, -1)},
                u + d + w, v, u + d + 2 * w, v + d, 0.7f));
        // Character's right side: back on the image's left, front on its right.
        faces.add(face(new Vec3[] {c.at(1, -1, 1), c.at(1, 1, 1), c.at(1, 1, -1), c.at(1, -1, -1)},
                u, v + d, u + d, v + d + LENGTH, 0.8f));
        // Front (facing up).
        faces.add(face(new Vec3[] {c.at(1, 1, 1), c.at(-1, 1, 1), c.at(-1, 1, -1), c.at(1, 1, -1)},
                u + d, v + d, u + d + w, v + d + LENGTH, 1f));
        // Character's left side.
        faces.add(face(new Vec3[] {c.at(-1, 1, 1), c.at(-1, -1, 1), c.at(-1, -1, -1), c.at(-1, 1, -1)},
                u + d + w, v + d, u + 2 * d + w, v + d + LENGTH, 0.8f));
        // Back (facing down).
        faces.add(face(new Vec3[] {c.at(-1, -1, 1), c.at(1, -1, 1), c.at(1, -1, -1), c.at(-1, -1, -1)},
                u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + LENGTH, 0.55f));
        return faces;
    }

    private interface Corner {
        Vec3 at(int sx, int sy, int sz);
    }

    private static Face face(Vec3[] corners, int u0, int v0, int u1, int v1, float shade) {
        return new Face(corners, (float) (u0 / TEXTURE_SIZE), (float) (v0 / TEXTURE_SIZE),
                (float) (u1 / TEXTURE_SIZE), (float) (v1 / TEXTURE_SIZE), shade);
    }
}
