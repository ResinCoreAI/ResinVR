// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

import ai.resincore.resinvr.core.math.Fov;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;

/**
 * Desktop preview: a simulated headset for PCs without one. The mouse turns the simulated head,
 * the head bobs slightly so tracking is visible, and both eyes are drawn side by side in the
 * game window. It runs the same render path as a real headset; only the hand-off differs.
 */
public final class PreviewRuntime implements VrRuntime {
    private static final double IPD = 0.064;
    private static final double STANDING_EYE_HEIGHT = 1.65;
    // Real lenses are wider towards the nose side being hidden; mirror that so the asymmetric math is exercised.
    private static final Fov LEFT_FOV = new Fov(Math.toRadians(-52), Math.toRadians(44), Math.toRadians(48), Math.toRadians(-52));
    private static final Fov RIGHT_FOV = new Fov(Math.toRadians(-44), Math.toRadians(52), Math.toRadians(48), Math.toRadians(-52));

    private final String reason;
    private final long startNanos = System.nanoTime();
    private double yaw;
    private double pitch;
    private boolean running;

    /** @param reason why there is no real headset; shown next to the preview */
    public PreviewRuntime(String reason) {
        this.reason = reason;
    }

    @Override public String id() { return "preview"; }

    @Override public String displayName() { return "Desktop preview (" + reason + ")"; }

    @Override public boolean isHeadset() { return false; }

    @Override public void start() { running = true; }

    @Override public int eyeWidth() { return 864; }

    @Override public int eyeHeight() { return 960; }

    @Override
    public void addLook(double yawRadians, double pitchRadians) {
        yaw += yawRadians;
        pitch = Math.max(Math.toRadians(-89), Math.min(Math.toRadians(89), pitch + pitchRadians));
    }

    @Override
    public FrameInfo beginFrame() {
        double t = (System.nanoTime() - startNanos) / 1e9;
        // A slow sway of a centimetre or two, so head tracking visibly moves the view.
        Vec3 headPos = new Vec3(0.015 * Math.sin(t * 0.7), STANDING_EYE_HEIGHT + 0.01 * Math.sin(t * 1.3), 0);
        Quat headRot = Quat.yaw(yaw).mul(Quat.pitch(pitch));
        Pose head = new Pose(headPos, headRot);

        EyeView[] eyes = {
                new EyeView(new Pose(head.transformPoint(new Vec3(-IPD / 2, 0, 0)), headRot), LEFT_FOV),
                new EyeView(new Pose(head.transformPoint(new Vec3(IPD / 2, 0, 0)), headRot), RIGHT_FOV),
        };

        // Simulated hands hang in front of the body and point at what the head looks at, 3 m away.
        Quat body = Quat.yaw(yaw);
        Vec3 target = head.transformPoint(new Vec3(0, 0, -3));
        ControllerState left = hand(headPos, body, new Vec3(-0.22, -0.42, -0.30), target);
        ControllerState right = hand(headPos, body, new Vec3(0.22, -0.42, -0.30), target);
        return new FrameInfo(running, head, eyes, left, right);
    }

    private static ControllerState hand(Vec3 headPos, Quat body, Vec3 offset, Vec3 target) {
        Vec3 pos = headPos.add(body.rotate(offset));
        Quat rot = Quat.lookAlong(target.sub(pos), Vec3.UP);
        Pose aim = new Pose(pos, rot);
        // A held controller's grip axis stands up from the pointing direction, so the forearm
        // (which leaves the fist along grip +Y) points where the controller aims.
        Pose grip = new Pose(pos, rot.mul(Quat.pitch(Math.PI / 2)).normalize());
        return new ControllerState(true, aim, grip, 0, 0, 0, 0, false, false, false, false);
    }

    @Override public void submitEye(int eye, int framebuffer, int width, int height) {}

    @Override public void endFrame() {}

    @Override public boolean exitRequested() { return false; }

    @Override public void stop() { running = false; }
}
