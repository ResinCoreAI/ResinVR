// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.math;

/**
 * Field of view of one eye as four angles in radians, measured from the view direction.
 * Left and down are negative, right and up positive. Headset lenses are usually asymmetric,
 * so a single vertical FOV and aspect ratio are not enough.
 */
public final class Fov {
    public final double angleLeft;
    public final double angleRight;
    public final double angleUp;
    public final double angleDown;

    public Fov(double angleLeft, double angleRight, double angleUp, double angleDown) {
        this.angleLeft = angleLeft;
        this.angleRight = angleRight;
        this.angleUp = angleUp;
        this.angleDown = angleDown;
    }

    /** A symmetric FOV from a vertical angle (radians) and a width/height ratio. */
    public static Fov symmetric(double verticalFov, double aspect) {
        double tanV = Math.tan(verticalFov / 2);
        double h = Math.atan(tanV * aspect);
        double v = verticalFov / 2;
        return new Fov(-h, h, v, -v);
    }

    public double tanLeft() { return Math.tan(angleLeft); }
    public double tanRight() { return Math.tan(angleRight); }
    public double tanUp() { return Math.tan(angleUp); }
    public double tanDown() { return Math.tan(angleDown); }

    /** Width / height of the image plane. */
    public double aspect() {
        return (tanRight() - tanLeft()) / (tanUp() - tanDown());
    }

    /**
     * OpenGL projection matrix (clip z from -1 to 1), column-major as OpenGL and JOML expect.
     * Equivalent to glFrustum(near*tanL, near*tanR, near*tanD, near*tanU, near, far).
     */
    public float[] projection(float near, float far) {
        double l = tanLeft(), r = tanRight(), u = tanUp(), d = tanDown();
        double w = r - l;
        double h = u - d;
        float[] m = new float[16];
        m[0] = (float) (2 / w);
        m[5] = (float) (2 / h);
        m[8] = (float) ((r + l) / w);
        m[9] = (float) ((u + d) / h);
        m[10] = -(far + near) / (far - near);
        m[11] = -1;
        m[14] = -(2 * far * near) / (far - near);
        return m;
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "Fov(L%.1f R%.1f U%.1f D%.1f deg)",
                Math.toDegrees(angleLeft), Math.toDegrees(angleRight), Math.toDegrees(angleUp), Math.toDegrees(angleDown));
    }
}
