// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.body.SkinArm;
import ai.resincore.resinvr.core.comfort.ComfortVignette;
import ai.resincore.resinvr.core.comfort.LazyFollow;
import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.ControllerState;
import ai.resincore.resinvr.core.runtime.Hand;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
//#if MC >= 26.1
import ai.resincore.resinvr.core.math.MinecraftAngles;
import net.minecraft.client.renderer.state.level.CameraRenderState;
//#endif

/**
 * Draws a VR frame:
 * <ol>
 *   <li>{@link #beginFrame}: the GUI render target replaces the game's main target, so the HUD and
 *       menus are drawn into it instead of the window.</li>
 *   <li>{@link #renderEyes}: the world is drawn once per eye into the eye targets.</li>
 *   <li>{@link #endFrame}: the GUI is placed as a panel in front of the player, controllers and the
 *       pointer laser are drawn, the eyes go to the runtime, and the window gets a mirror.</li>
 * </ol>
 * Minecraft's own renderer draws the world and the GUI; ResinVR's additions go through {@link GlCompositor}.
 */
public final class StereoRenderer {
    private static final int SLOT_WINDOW = 2;

    private final ResinVrClient client;
    private final GlCompositor gl = new GlCompositor();
    private final RenderTarget[] eyes = new RenderTarget[2];
    private RenderTarget gui;
    private RenderTarget windowTarget;
    private boolean vrFrame;
    private boolean frameOpen;
    private boolean levelRendered;
    private int currentEye = -1;

    // The GUI panel, world-relative (offset from the player's eyes, world axes).
    private Vec3 panelCenter = new Vec3(0, 0, -1.5);
    private Quat panelRotation = Quat.IDENTITY;
    private double panelWidth = 1.4;
    private double panelHeight = 0.8;
    private boolean panelAnchored;
    private final ComfortVignette vignette = new ComfortVignette();
    private final LazyFollow hudHeading = new LazyFollow();
    private long lastFrameNanos;
    private double frameSeconds;
    private Object anchoredScreen;

    StereoRenderer(ResinVrClient client) {
        this.client = client;
    }

    public boolean isVrFrame() { return vrFrame; }

    public int currentEye() { return currentEye; }

    /** True while the first of the two eyes is drawn (vanilla must not consume per-frame data yet). */
    public boolean isFirstOfTwoEyes() { return currentEye == 0; }

    public Vec3 panelCenter() { return panelCenter; }

    public Quat panelRotation() { return panelRotation; }

    public double panelWidth() { return panelWidth; }

    public double panelHeight() { return panelHeight; }

    /** The game window's real render target while a VR frame is open, else the current main target. */
    public RenderTarget windowTarget() {
        return windowTarget != null ? windowTarget : McCompat.mainTarget(Minecraft.getInstance());
    }

    public RenderTarget eyeTarget(int eye) { return eyes[eye]; }

    /** The GUI panel's target during a VR frame, else null. */
    public RenderTarget guiTarget() { return vrFrame ? gui : null; }

    /**
     * Starts drawing a frame: from here on the main target is the GUI panel.
     * From 26.1 on the caller clears the panel (it runs inside vanilla's own clear).
     */
    void beginFrame(boolean shouldRender) {
        frameOpen = true;
        levelRendered = false;
        if (!shouldRender) return;
        Minecraft mc = Minecraft.getInstance();
        windowTarget = McCompat.mainTarget(mc);
        ensureTargets(mc);
        if (gui == null) {
            windowTarget = null;
            return;
        }
        vrFrame = true;
        McCompat.setMainTarget(mc, gui);
        //#if MC < 26.1
        McCompat.clear(gui, 0x00000000);
        McCompat.bindWrite(gui);
        //#endif
    }

    private void ensureTargets(Minecraft mc) {
        VrSession s = client.session();
        int w = s.runtime().eyeWidth();
        int h = s.runtime().eyeHeight();
        for (int i = 0; i < 2; i++) {
            if (eyes[i] == null) {
                eyes[i] = McCompat.newTarget("ResinVR eye " + i, w, h);
            } else if (eyes[i].width != w || eyes[i].height != h) {
                McCompat.resize(eyes[i], w, h);
            }
        }
        int gw = mc.getWindow().getWidth();
        int gh = mc.getWindow().getHeight();
        if (gw <= 0 || gh <= 0) return;
        if (gui == null) {
            gui = McCompat.newTarget("ResinVR GUI", gw, gh);
        } else if (gui.width != gw || gui.height != gh) {
            McCompat.resize(gui, gw, gh);
        }
    }

    /** Draws the world once per eye. Returns false when this frame is not a VR frame. */
    public boolean renderEyes(Runnable renderLevel) {
        if (!vrFrame) return false;
        Minecraft mc = Minecraft.getInstance();
        //#if MC >= 26.1
        CameraRenderState cam = McCompat.cameraState(mc);
        CameraBackup backup = new CameraBackup(cam);
        //#endif
        try {
            for (int i = 0; i < 2; i++) {
                currentEye = i;
                RenderTarget eye = eyes[i];
                McCompat.setMainTarget(mc, eye);
                //#if MC >= 26.1
                // The level renderer clears the target itself; the camera moves to this eye.
                backup.applyEye(cam, client.session(), i, McCompat.depthFar(mc));
                //#else
                McCompat.clear(eye, 0xFF000000);
                McCompat.bindWrite(eye);
                //#endif
                renderLevel.run();
            }
        } finally {
            currentEye = -1;
            //#if MC >= 26.1
            backup.restore(cam);
            //#endif
            McCompat.setMainTarget(mc, gui);
            //#if MC < 26.1
            McCompat.bindWrite(gui);
            //#endif
        }
        levelRendered = true;
        return true;
    }

    /** Runs {@code action} with eye 0 as the main target, for vanilla code that reads the main target (world icons). */
    public void withLeftEyeAsMain(Runnable action) {
        if (!vrFrame) {
            action.run();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        McCompat.setMainTarget(mc, eyes[0]);
        try {
            action.run();
        } finally {
            McCompat.setMainTarget(mc, gui);
            //#if MC < 26.1
            McCompat.bindWrite(gui);
            //#endif
        }
    }

    void endFrame() {
        if (!frameOpen) return;
        frameOpen = false;
        VrSession s = client.session();
        if (!vrFrame) {
            s.endFrame();
            return;
        }
        vrFrame = false;
        Minecraft mc = Minecraft.getInstance();
        McCompat.setMainTarget(mc, windowTarget);

        long now = System.nanoTime();
        frameSeconds = lastFrameNanos == 0 ? 0 : Math.min(0.25, (now - lastFrameNanos) / 1e9);
        lastFrameNanos = now;
        vignette.update(client.motion(), frameSeconds);

        Pose head = s.head();
        updatePanel(mc, head);
        client.pointer().updateMenuPointer(mc);

        float far = Math.max(McCompat.depthFar(mc), 32f);
        boolean draw = gl.usable();
        gl.begin();
        try {
            for (int i = 0; i < 2; i++) {
                RenderTarget eye = eyes[i];
                int fbo = gl.framebuffer(i, McCompat.colorTexture(eye), McCompat.depthTexture(eye));
                gl.target(fbo, eye.width, eye.height);
                if (!levelRendered) gl.clear(0.07f, 0.08f, 0.10f, 1, McCompat.clearDepth());
                if (draw) composeEye(i, far);
                s.submitEye(i, fbo, eye.width, eye.height);
            }
            s.endFrame();
            mirror();
        } finally {
            gl.end();
        }
        //#if MC < 26.1
        McCompat.bindWrite(windowTarget);
        //#endif
        windowTarget = null;
    }

    private void updatePanel(Minecraft mc, Pose head) {
        Object screen = McCompat.screen(mc);
        Object overlay = McCompat.overlay(mc);
        boolean menu = screen != null || mc.level == null || overlay != null;
        double aspect = gui == null ? 9.0 / 16.0 : (double) gui.height / gui.width;
        double headYaw = head.orientation.yaw();
        VrConfig config = client.config();
        if (menu) {
            Object shown = screen != null ? screen : overlay;
            hudHeading.reset();
            if (!panelAnchored || shown != anchoredScreen) {
                // Menus open where the player looks and stay there: a little below the gaze, so
                // the arms can point at them low, and never far up, which strains the neck.
                double pitch = Math.max(Math.toRadians(-35), Math.min(Math.toRadians(15), head.orientation.pitch() - Math.toRadians(5)));
                Quat look = Quat.yaw(headYaw).mul(Quat.pitch(pitch));
                panelCenter = head.position.add(look.rotate(new Vec3(0, 0, -config.menuDistance)));
                panelRotation = look;
                panelAnchored = true;
                anchoredScreen = shown;
            }
            panelWidth = config.menuDistance * 0.95;
        } else {
            // The HUD floats low in front of the body, tilted up. It stays put while the player
            // looks around and swings back in front when they turn (and turns with the room).
            panelAnchored = false;
            anchoredScreen = null;
            double roomYaw = client.session().playSpace().yaw();
            Quat yaw = Quat.yaw(hudHeading.update(headYaw - roomYaw, frameSeconds) + roomYaw);
            panelCenter = head.position.add(yaw.rotate(new Vec3(0, -0.45, -0.9)));
            // Tilt the top away so the panel faces the eyes above it (a negative pitch turns its face up).
            panelRotation = yaw.mul(Quat.pitch(Math.toRadians(-28)));
            panelWidth = 1.2;
        }
        panelHeight = panelWidth * aspect;
    }

    private void composeEye(int i, float far) {
        VrSession s = client.session();
        Pose eye = s.eye(i);
        Quat q = eye.orientation;
        Matrix4f view = new Matrix4f().rotation(new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w).conjugate());
        Matrix4f matrix = McCompat.eyeProjection(s.eyeFov(i), far).mul(view);
        drawPanel(eye.position, matrix);
        drawControllers(s, eye.position, matrix);
        drawVignette(i, far);
    }

    /** How far the comfort vignette is closed right now, 0..1. */
    public double vignetteAmount() { return vignette.amount(); }

    /**
     * The comfort vignette: black around a clear middle, with a soft edge, drawn in the eye's own
     * frame so it stays centered on the view whatever the head does.
     */
    private void drawVignette(int i, float far) {
        double strength = client.config().comfortVignette;
        double amount = vignette.amount();
        if (!ComfortVignette.visible(amount, strength)) return;
        double clear = ComfortVignette.clearAngle(amount, strength);
        double edge = Math.min(Math.toRadians(80), clear + ComfortVignette.FEATHER);
        double r0 = Math.tan(clear);
        double r1 = Math.tan(edge);
        double r2 = 12; // past the edge of any lens
        int segments = 48;
        for (int k = 0; k < segments; k++) {
            double a0 = 2 * Math.PI * k / segments;
            double a1 = 2 * Math.PI * (k + 1) / segments;
            ring(a0, a1, r0, r1, 0x00000000, 0xFF000000);
            ring(a0, a1, r1, r2, 0xFF000000, 0xFF000000);
        }
        gl.draw(McCompat.eyeProjection(client.session().eyeFov(i), far), 0, false, 0);
    }

    /** One piece of a ring on the plane one meter in front of the eye, between two radii. */
    private void ring(double a0, double a1, double inner, double outer, int innerColor, int outerColor) {
        double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
        gl.vertex(inner * c0, inner * s0, -1, 0, 0, innerColor);
        gl.vertex(outer * c0, outer * s0, -1, 0, 0, outerColor);
        gl.vertex(outer * c1, outer * s1, -1, 0, 0, outerColor);
        gl.vertex(inner * c0, inner * s0, -1, 0, 0, innerColor);
        gl.vertex(outer * c1, outer * s1, -1, 0, 0, outerColor);
        gl.vertex(inner * c1, inner * s1, -1, 0, 0, innerColor);
    }

    private void drawPanel(Vec3 eyeOffset, Matrix4f matrix) {
        if (gui == null) return;
        Vec3 c = panelCenter.sub(eyeOffset);
        double hw = panelWidth / 2;
        double hh = panelHeight / 2;
        Vec3 tl = c.add(panelRotation.rotate(new Vec3(-hw, hh, 0)));
        Vec3 tr = c.add(panelRotation.rotate(new Vec3(hw, hh, 0)));
        Vec3 br = c.add(panelRotation.rotate(new Vec3(hw, -hh, 0)));
        Vec3 bl = c.add(panelRotation.rotate(new Vec3(-hw, -hh, 0)));
        // Framebuffer textures are stored bottom-up: the top of the GUI is v = 1.
        int white = 0xFFFFFFFF;
        gl.vertex(tl.x, tl.y, tl.z, 0, 1, white);
        gl.vertex(bl.x, bl.y, bl.z, 0, 0, white);
        gl.vertex(br.x, br.y, br.z, 1, 0, white);
        gl.vertex(tl.x, tl.y, tl.z, 0, 1, white);
        gl.vertex(br.x, br.y, br.z, 1, 0, white);
        gl.vertex(tr.x, tr.y, tr.z, 1, 1, white);
        // The GUI was drawn over transparent black, so its colors are already multiplied by alpha.
        gl.draw(matrix, McCompat.colorTexture(gui), true, 0);
    }

    private void drawControllers(VrSession s, Vec3 eyeOffset, Matrix4f matrix) {
        McCompat.Skin skin = client.config().hands == VrConfig.Hands.ARMS ? McCompat.playerSkin(Minecraft.getInstance()) : null;
        for (Hand hand : Hand.values()) {
            ControllerState c = s.controller(hand);
            if (!c.active) continue;
            Pose grip = s.grip(hand);
            Pose local = new Pose(grip.position.sub(eyeOffset), grip.orientation);
            if (skin != null) {
                // Base layer first, then the slightly larger sleeve layer around it.
                Pose armFrame = SkinArm.armFrame(local);
                arm(SkinArm.faces(hand, skin.slim(), false, armFrame, 1));
                arm(SkinArm.faces(hand, skin.slim(), true, armFrame, 1));
            } else {
                int color = hand == Hand.LEFT ? 0xFF3D7BD9 : 0xFFE0802A;
                cube(local.position, local.orientation, 0.025, 0.02, 0.07, color);
            }
        }
        if (skin != null) gl.drawPixelated(matrix, skin.texture(), McCompat.depthFunc());
        ControllerPointer p = client.pointer();
        if (p.hasLaser()) {
            ribbon(p.laserStart().sub(eyeOffset), p.laserEnd().sub(eyeOffset), 0.0025, 0xC0FFD9A0);
            cube(p.laserEnd().sub(eyeOffset), Quat.IDENTITY, 0.012, 0.012, 0.012, 0xFFFFFFFF);
        }
        gl.draw(matrix, 0, false, McCompat.depthFunc());
    }

    private void arm(java.util.List<SkinArm.Face> faces) {
        for (SkinArm.Face f : faces) {
            int color = shadeColor(0xFFFFFFFF, f.shade);
            for (int k : new int[] {0, 1, 2, 0, 2, 3}) {
                Vec3 p = f.corners[k];
                gl.vertex(p.x, p.y, p.z, f.u[k], f.v[k], color);
            }
        }
    }

    private void cube(Vec3 center, Quat rot, double hx, double hy, double hz, int argb) {
        double[][] v = new double[8][];
        int n = 0;
        for (int x = -1; x <= 1; x += 2)
            for (int y = -1; y <= 1; y += 2)
                for (int z = -1; z <= 1; z += 2)
                    v[n++] = xyz(center.add(rot.rotate(new Vec3(x * hx, y * hy, z * hz))));
        // Corner index = (x>0)*4 + (y>0)*2 + (z>0)
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        float[] shade = {0.7f, 0.7f, 0.55f, 1f, 0.85f, 0.85f};
        for (int f = 0; f < 6; f++) {
            int[] k = faces[f];
            gl.quad(v[k[0]], v[k[1]], v[k[2]], v[k[3]], shadeColor(argb, shade[f]));
        }
    }

    /** A flat strip from a to e that faces the eye (the eye is at the origin). */
    private void ribbon(Vec3 a, Vec3 e, double halfWidth, int argb) {
        Vec3 dir = e.sub(a);
        Vec3 toEye = a.add(e).scale(-0.5);
        Vec3 side = dir.cross(toEye).normalize().scale(halfWidth);
        gl.quad(xyz(a.add(side)), xyz(a.sub(side)), xyz(e.sub(side)), xyz(e.add(side)), argb);
    }

    private static double[] xyz(Vec3 v) {
        return new double[]{v.x, v.y, v.z};
    }

    private static int shadeColor(int argb, float s) {
        int r = (int) (((argb >> 16) & 0xFF) * s);
        int g = (int) (((argb >> 8) & 0xFF) * s);
        int bl = (int) ((argb & 0xFF) * s);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | bl;
    }

    /** Copies the eyes into the game window: both side by side in the preview, one eye on a headset. */
    private void mirror() {
        RenderTarget win = windowTarget;
        int fbo = gl.framebuffer(SLOT_WINDOW, McCompat.colorTexture(win), 0);
        gl.target(fbo, win.width, win.height);
        gl.clear(0, 0, 0, 1, McCompat.clearDepth());
        VrConfig.Mirror mode = client.session().isHeadset() ? client.config().mirror : VrConfig.Mirror.SIDE_BY_SIDE;
        if (mode == VrConfig.Mirror.SIDE_BY_SIDE) {
            blitEye(0, 0, win.width / 2, win.height);
            blitEye(1, win.width / 2, win.width - win.width / 2, win.height);
        } else {
            blitEye(mode == VrConfig.Mirror.RIGHT_EYE ? 1 : 0, 0, win.width, win.height);
        }
    }

    private void blitEye(int i, int x, int w, int h) {
        RenderTarget eye = eyes[i];
        int fbo = gl.framebuffer(i, McCompat.colorTexture(eye), McCompat.depthTexture(eye));
        gl.blitFit(fbo, eye.width, eye.height, x, 0, w, h);
    }

    void destroyTargets() {
        vrFrame = false;
        frameOpen = false;
        currentEye = -1;
        Minecraft mc = Minecraft.getInstance();
        if (windowTarget != null) {
            McCompat.setMainTarget(mc, windowTarget);
            windowTarget = null;
        }
        gl.destroy();
        for (int i = 0; i < 2; i++) {
            if (eyes[i] != null) {
                eyes[i].destroyBuffers();
                eyes[i] = null;
            }
        }
        if (gui != null) {
            gui.destroyBuffers();
            gui = null;
        }
    }

    //#if MC >= 26.1
    /**
     * The extracted camera, kept while it is moved to each eye in turn. From 26.1 on the camera is set up
     * once per frame before drawing (at the head), and the level renderer reads it from this state.
     */
    private static final class CameraBackup {
        private final net.minecraft.world.phys.Vec3 pos;
        private final Quaternionf orientation;
        private final Matrix4f view;
        private final Matrix4f projection;
        private final float xRot;
        private final float yRot;

        CameraBackup(CameraRenderState cam) {
            pos = cam.pos;
            orientation = new Quaternionf(cam.orientation);
            view = new Matrix4f(cam.viewRotationMatrix);
            projection = new Matrix4f(cam.projectionMatrix);
            xRot = cam.xRot;
            yRot = cam.yRot;
        }

        /** The camera was set up at the head; moves it to the eye. */
        void applyEye(CameraRenderState cam, VrSession s, int eye, float far) {
            Pose e = s.eye(eye);
            Vec3 offset = e.position.sub(s.head().position);
            cam.pos = pos.add(offset.x, offset.y, offset.z);
            Quat q = e.orientation;
            cam.orientation.set((float) q.x, (float) q.y, (float) q.z, (float) q.w);
            cam.viewRotationMatrix.rotation(new Quaternionf(cam.orientation).conjugate());
            cam.projectionMatrix.set(McCompat.eyeProjection(s.eyeFov(eye), far));
            Vec3 f = e.forward();
            cam.xRot = MinecraftAngles.xRot(f);
            cam.yRot = MinecraftAngles.yRot(f);
        }

        void restore(CameraRenderState cam) {
            cam.pos = pos;
            cam.orientation.set(orientation);
            cam.viewRotationMatrix.set(view);
            cam.projectionMatrix.set(projection);
            cam.xRot = xRot;
            cam.yRot = yRot;
        }
    }
    //#endif
}
