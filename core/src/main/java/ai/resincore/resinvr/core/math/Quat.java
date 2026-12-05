// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.math;

/**
 * Immutable unit quaternion (x, y, z, w) describing an orientation.
 * Same layout as OpenXR's XrQuaternionf, so runtime values can be copied as they are.
 */
public final class Quat {
    public static final Quat IDENTITY = new Quat(0, 0, 0, 1);

    public final double x;
    public final double y;
    public final double z;
    public final double w;

    public Quat(double x, double y, double z, double w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
    }

    /** Rotation of {@code radians} around a unit axis, counter-clockwise when looking down the axis. */
    public static Quat axisAngle(Vec3 axis, double radians) {
        Vec3 a = axis.normalize();
        double s = Math.sin(radians / 2);
        return new Quat(a.x * s, a.y * s, a.z * s, Math.cos(radians / 2));
    }

    /** Rotation around +Y. Positive turns to the left (counter-clockwise seen from above). */
    public static Quat yaw(double radians) {
        return new Quat(0, Math.sin(radians / 2), 0, Math.cos(radians / 2));
    }

    /** Rotation around +X. Positive tilts the forward vector up. */
    public static Quat pitch(double radians) {
        return new Quat(Math.sin(radians / 2), 0, 0, Math.cos(radians / 2));
    }

    /** Yaw, then pitch, then roll, each about the body's own axes. */
    public static Quat fromYawPitchRoll(double yaw, double pitch, double roll) {
        return yaw(yaw).mul(pitch(pitch)).mul(axisAngle(Vec3.FORWARD.negate(), roll));
    }

    /**
     * Orientation whose forward (-Z) points along {@code direction} and whose up is as close to
     * {@code up} as possible.
     */
    public static Quat lookAlong(Vec3 direction, Vec3 up) {
        Vec3 back = direction.normalize().negate();
        Vec3 right = up.cross(back).normalize();
        if (right.lengthSquared() < 1e-12) right = Vec3.RIGHT;
        Vec3 realUp = back.cross(right);
        return fromBasis(right, realUp, back);
    }

    /** Quaternion from the three columns of a rotation matrix. */
    public static Quat fromBasis(Vec3 xAxis, Vec3 yAxis, Vec3 zAxis) {
        double m00 = xAxis.x, m10 = xAxis.y, m20 = xAxis.z;
        double m01 = yAxis.x, m11 = yAxis.y, m21 = yAxis.z;
        double m02 = zAxis.x, m12 = zAxis.y, m22 = zAxis.z;
        double trace = m00 + m11 + m22;
        if (trace > 0) {
            double s = Math.sqrt(trace + 1) * 2;
            return new Quat((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, 0.25 * s).normalize();
        } else if (m00 > m11 && m00 > m22) {
            double s = Math.sqrt(1 + m00 - m11 - m22) * 2;
            return new Quat(0.25 * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s).normalize();
        } else if (m11 > m22) {
            double s = Math.sqrt(1 + m11 - m00 - m22) * 2;
            return new Quat((m01 + m10) / s, 0.25 * s, (m12 + m21) / s, (m02 - m20) / s).normalize();
        } else {
            double s = Math.sqrt(1 + m22 - m00 - m11) * 2;
            return new Quat((m02 + m20) / s, (m12 + m21) / s, 0.25 * s, (m10 - m01) / s).normalize();
        }
    }

    /** Hamilton product: applying the result rotates by {@code o} first, then by this. */
    public Quat mul(Quat o) {
        return new Quat(
                w * o.x + x * o.w + y * o.z - z * o.y,
                w * o.y - x * o.z + y * o.w + z * o.x,
                w * o.z + x * o.y - y * o.x + z * o.w,
                w * o.w - x * o.x - y * o.y - z * o.z);
    }

    public Quat conjugate() { return new Quat(-x, -y, -z, w); }

    public Quat normalize() {
        double len = Math.sqrt(x * x + y * y + z * z + w * w);
        if (len < 1e-12) return IDENTITY;
        return new Quat(x / len, y / len, z / len, w / len);
    }

    public Vec3 rotate(Vec3 v) {
        // v' = v + 2w(q x v) + 2 q x (q x v), with q the vector part.
        double tx = 2 * (y * v.z - z * v.y);
        double ty = 2 * (z * v.x - x * v.z);
        double tz = 2 * (x * v.y - y * v.x);
        return new Vec3(
                v.x + w * tx + (y * tz - z * ty),
                v.y + w * ty + (z * tx - x * tz),
                v.z + w * tz + (x * ty - y * tx));
    }

    public Vec3 forward() { return rotate(Vec3.FORWARD); }
    public Vec3 up() { return rotate(Vec3.UP); }
    public Vec3 right() { return rotate(Vec3.RIGHT); }

    /** Heading of the forward vector around +Y, in radians, 0 = -Z, positive = turned left. */
    public double yaw() {
        Vec3 f = forward();
        return Math.atan2(-f.x, -f.z);
    }

    /** Elevation of the forward vector in radians, positive = looking up. */
    public double pitch() {
        Vec3 f = forward();
        return Math.asin(Math.max(-1, Math.min(1, f.y)));
    }

    /** Spherical interpolation along the shortest arc. */
    public Quat slerp(Quat o, double t) {
        double dot = x * o.x + y * o.y + z * o.z + w * o.w;
        double ox = o.x, oy = o.y, oz = o.z, ow = o.w;
        if (dot < 0) {
            dot = -dot;
            ox = -ox; oy = -oy; oz = -oz; ow = -ow;
        }
        if (dot > 0.9995) {
            return new Quat(x + (ox - x) * t, y + (oy - y) * t, z + (oz - z) * t, w + (ow - w) * t).normalize();
        }
        double theta = Math.acos(dot);
        double sin = Math.sin(theta);
        double a = Math.sin((1 - t) * theta) / sin;
        double b = Math.sin(t * theta) / sin;
        return new Quat(a * x + b * ox, a * y + b * oy, a * z + b * oz, a * w + b * ow);
    }

    public boolean isFinite() {
        return !Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(z) && !Double.isNaN(w)
                && !Double.isInfinite(x) && !Double.isInfinite(y) && !Double.isInfinite(z) && !Double.isInfinite(w);
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "Quat(%.4f, %.4f, %.4f, %.4f)", x, y, z, w);
    }
}
