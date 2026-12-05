// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.core.math.Fov;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.ControllerState;
import ai.resincore.resinvr.core.runtime.Hand;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
//#if MC >= 1.21.2
import com.mojang.blaze3d.ProjectionType;
import net.minecraft.client.renderer.CoreShaders;
//#else
import com.mojang.blaze3d.vertex.VertexSorting;
//#endif
import net.minecraft.client.Minecraft;
//#if MC < 1.21.2
import net.minecraft.client.renderer.GameRenderer;
//#endif
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Draws a VR frame:
 * <ol>
 *   <li>{@link #beginFrame}: the GUI render target replaces the game's main target, so the HUD and
 *       menus are drawn into it instead of the window.</li>
 *   <li>{@link #renderEyes}: the world is drawn once per eye into the eye targets.</li>
 *   <li>{@link #endFrame}: the GUI is placed as a panel in front of the player, controllers and the
 *       pointer laser are drawn, the eyes go to the runtime, and the window gets a mirror.</li>
 * </ol>
 */
public final class StereoRenderer {
    private final ResinVrClient client;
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
    private Object anchoredScreen;

    StereoRenderer(ResinVrClient client) {
        this.client = client;
    }

    public boolean isVrFrame() { return vrFrame; }

    public int currentEye() { return currentEye; }

    public Vec3 panelCenter() { return panelCenter; }

    public Quat panelRotation() { return panelRotation; }

    public double panelWidth() { return panelWidth; }

    public double panelHeight() { return panelHeight; }

    /** The game window's real render target while a VR frame is open, else the current main target. */
    public RenderTarget windowTarget() {
        return windowTarget != null ? windowTarget : Minecraft.getInstance().getMainRenderTarget();
    }

    public RenderTarget eyeTarget(int eye) { return eyes[eye]; }

    void beginFrame(boolean shouldRender) {
        frameOpen = true;
        levelRendered = false;
        if (!shouldRender) return;
        Minecraft mc = Minecraft.getInstance();
        windowTarget = mc.getMainRenderTarget();
        ensureTargets(mc);
        if (gui == null) return;
        vrFrame = true;
        ResinVrClient.setMainTarget(gui);
        gui.setClearColor(0, 0, 0, 0);
        clear(gui);
        gui.bindWrite(true);
    }

    private void ensureTargets(Minecraft mc) {
        VrSession s = client.session();
        int w = s.runtime().eyeWidth();
        int h = s.runtime().eyeHeight();
        for (int i = 0; i < 2; i++) {
            if (eyes[i] == null) {
                eyes[i] = newTarget(w, h);
            } else if (eyes[i].width != w || eyes[i].height != h) {
                resize(eyes[i], w, h);
            }
        }
        int gw = mc.getWindow().getWidth();
        int gh = mc.getWindow().getHeight();
        if (gw <= 0 || gh <= 0) return;
        if (gui == null) {
            gui = newTarget(gw, gh);
        } else if (gui.width != gw || gui.height != gh) {
            resize(gui, gw, gh);
        }
    }

    /** Draws the world once per eye. Returns false when this frame is not a VR frame. */
    public boolean renderEyes(Runnable renderLevel) {
        if (!vrFrame) return false;
        try {
            for (int i = 0; i < 2; i++) {
                currentEye = i;
                RenderTarget eye = eyes[i];
                ResinVrClient.setMainTarget(eye);
                eye.setClearColor(0, 0, 0, 1);
                clear(eye);
                eye.bindWrite(true);
                renderLevel.run();
            }
        } finally {
            currentEye = -1;
            ResinVrClient.setMainTarget(gui);
            gui.bindWrite(true);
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
        ResinVrClient.setMainTarget(eyes[0]);
        try {
            action.run();
        } finally {
            ResinVrClient.setMainTarget(gui);
            gui.bindWrite(true);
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
        ResinVrClient.setMainTarget(windowTarget);

        Pose head = s.head();
        updatePanel(mc, head);
        client.pointer().updateMenuPointer(mc);

        float far = Math.max(mc.gameRenderer.getDepthFar(), 32f);
        for (int i = 0; i < 2; i++) {
            RenderTarget eye = eyes[i];
            if (!levelRendered) {
                eye.setClearColor(0.07f, 0.08f, 0.10f, 1);
                clear(eye);
            }
            eye.bindWrite(true);
            composeEye(mc, i, far);
            s.submitEye(i, eye.frameBufferId, eye.width, eye.height);
        }
        s.endFrame();

        mirror(mc);
        windowTarget.bindWrite(true);
        windowTarget = null;
    }

    private void updatePanel(Minecraft mc, Pose head) {
        boolean menu = mc.screen != null || mc.level == null || mc.getOverlay() != null;
        double aspect = gui == null ? 9.0 / 16.0 : (double) gui.height / gui.width;
        double headYaw = head.orientation.yaw();
        VrConfig config = client.config();
        if (menu) {
            Object screen = mc.screen != null ? mc.screen : mc.getOverlay();
            if (!panelAnchored || screen != anchoredScreen) {
                // Menus open where the player looks (pitch limited to 30 degrees) and stay there.
                double pitch = Math.max(Math.toRadians(-30), Math.min(Math.toRadians(30), head.orientation.pitch()));
                Quat look = Quat.yaw(headYaw).mul(Quat.pitch(pitch));
                panelCenter = head.position.add(look.rotate(new Vec3(0, 0, -config.menuDistance)));
                panelRotation = look;
                panelAnchored = true;
                anchoredScreen = screen;
            }
            panelWidth = config.menuDistance * 0.95;
        } else {
            // The HUD floats low in front of the body, tilted up, and turns with the head's heading.
            panelAnchored = false;
            anchoredScreen = null;
            Quat yaw = Quat.yaw(headYaw);
            panelCenter = head.position.add(yaw.rotate(new Vec3(0, -0.45, -0.9)));
            // Tilt the top away so the panel faces the eyes above it (a negative pitch turns its face up).
            panelRotation = yaw.mul(Quat.pitch(Math.toRadians(-28)));
            panelWidth = 1.2;
        }
        panelHeight = panelWidth * aspect;
    }

    static Matrix4f projection(Fov f, float far) {
        float near = 0.05f;
        return new Matrix4f().setFrustum(
                (float) (near * f.tanLeft()), (float) (near * f.tanRight()),
                (float) (near * f.tanDown()), (float) (near * f.tanUp()), near, far);
    }

    private void composeEye(Minecraft mc, int i, float far) {
        VrSession s = client.session();
        Pose eye = s.eye(i);
        Quat q = eye.orientation;
        Matrix4f view = new Matrix4f().rotation(new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w).conjugate());

        RenderSystem.backupProjectionMatrix();
        //#if MC >= 1.21.2
        RenderSystem.setProjectionMatrix(projection(s.eyeFov(i), far), ProjectionType.PERSPECTIVE);
        //#else
        RenderSystem.setProjectionMatrix(projection(s.eyeFov(i), far), VertexSorting.DISTANCE_TO_ORIGIN);
        //#endif
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.set(view);
        applyModelView();
        try {
            drawPanel(eye.position);
            drawControllers(s, eye.position);
        } finally {
            modelView.popMatrix();
            applyModelView();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    private void drawPanel(Vec3 eyeOffset) {
        if (gui == null) return;
        Vec3 c = panelCenter.sub(eyeOffset);
        double hw = panelWidth / 2;
        double hh = panelHeight / 2;
        Vec3 tl = c.add(panelRotation.rotate(new Vec3(-hw, hh, 0)));
        Vec3 tr = c.add(panelRotation.rotate(new Vec3(hw, hh, 0)));
        Vec3 br = c.add(panelRotation.rotate(new Vec3(hw, -hh, 0)));
        Vec3 bl = c.add(panelRotation.rotate(new Vec3(-hw, -hh, 0)));

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        // The GUI was drawn over transparent black, so its colors are already multiplied by alpha.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        //#if MC >= 1.21.2
        RenderSystem.setShader(CoreShaders.POSITION_TEX);
        //#else
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        //#endif
        RenderSystem.setShaderTexture(0, gui.getColorTextureId());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // Framebuffer textures are stored bottom-up: the top of the GUI is v = 1.
        b.addVertex((float) tl.x, (float) tl.y, (float) tl.z).setUv(0, 1);
        b.addVertex((float) bl.x, (float) bl.y, (float) bl.z).setUv(0, 0);
        b.addVertex((float) br.x, (float) br.y, (float) br.z).setUv(1, 0);
        b.addVertex((float) tr.x, (float) tr.y, (float) tr.z).setUv(1, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
    }

    private void drawControllers(VrSession s, Vec3 eyeOffset) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        //#if MC >= 1.21.2
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);
        //#else
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        //#endif
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;
        for (Hand hand : Hand.values()) {
            ControllerState c = s.controller(hand);
            if (!c.active) continue;
            any = true;
            Pose grip = s.grip(hand);
            int color = hand == Hand.LEFT ? 0xFF3D7BD9 : 0xFFE0802A;
            cube(b, grip.position.sub(eyeOffset), grip.orientation, 0.025, 0.02, 0.07, color);
        }
        ControllerPointer p = client.pointer();
        if (p.hasLaser()) {
            any = true;
            ribbon(b, p.laserStart().sub(eyeOffset), p.laserEnd().sub(eyeOffset), 0.0025, 0xC0FFD9A0);
            cube(b, p.laserEnd().sub(eyeOffset), Quat.IDENTITY, 0.012, 0.012, 0.012, 0xFFFFFFFF);
        }
        MeshData mesh = b.build();
        if (any && mesh != null) BufferUploader.drawWithShader(mesh);
        else if (mesh != null) mesh.close();
    }

    private static void cube(BufferBuilder b, Vec3 center, Quat rot, double hx, double hy, double hz, int argb) {
        Vec3[] v = new Vec3[8];
        int n = 0;
        for (int x = -1; x <= 1; x += 2)
            for (int y = -1; y <= 1; y += 2)
                for (int z = -1; z <= 1; z += 2)
                    v[n++] = center.add(rot.rotate(new Vec3(x * hx, y * hy, z * hz)));
        // Corner index = (x>0)*4 + (y>0)*2 + (z>0)
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        float[] shade = {0.7f, 0.7f, 0.55f, 1f, 0.85f, 0.85f};
        for (int f = 0; f < 6; f++) {
            int c = shadeColor(argb, shade[f]);
            for (int k : faces[f]) vertex(b, v[k], c);
        }
    }

    /** A flat strip from a to b that faces the eye (the eye is at the origin). */
    private static void ribbon(BufferBuilder b, Vec3 a, Vec3 e, double halfWidth, int argb) {
        Vec3 dir = e.sub(a);
        Vec3 toEye = a.add(e).scale(-0.5);
        Vec3 side = dir.cross(toEye).normalize().scale(halfWidth);
        vertex(b, a.add(side), argb);
        vertex(b, a.sub(side), argb);
        vertex(b, e.sub(side), argb);
        vertex(b, e.add(side), argb);
    }

    private static int shadeColor(int argb, float s) {
        int r = (int) (((argb >> 16) & 0xFF) * s);
        int g = (int) (((argb >> 8) & 0xFF) * s);
        int bl = (int) ((argb & 0xFF) * s);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | bl;
    }

    private static void vertex(BufferBuilder b, Vec3 p, int argb) {
        b.addVertex((float) p.x, (float) p.y, (float) p.z)
                .setColor((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF);
    }

    /** Copies the eyes into the game window: both side by side in the preview, one eye on a headset. */
    private void mirror(Minecraft mc) {
        RenderTarget win = windowTarget;
        win.setClearColor(0, 0, 0, 1);
        clear(win);
        VrConfig.Mirror mode = client.session().isHeadset() ? client.config().mirror : VrConfig.Mirror.SIDE_BY_SIDE;
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, win.frameBufferId);
        if (mode == VrConfig.Mirror.SIDE_BY_SIDE) {
            blitFit(eyes[0], 0, 0, win.width / 2, win.height);
            blitFit(eyes[1], win.width / 2, 0, win.width - win.width / 2, win.height);
        } else {
            blitFit(eyes[mode == VrConfig.Mirror.RIGHT_EYE ? 1 : 0], 0, 0, win.width, win.height);
        }
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
    }

    /** Blits a whole target into a box of the draw framebuffer, keeping its aspect ratio. */
    private static void blitFit(RenderTarget src, int x, int y, int w, int h) {
        double scale = Math.min((double) w / src.width, (double) h / src.height);
        int dw = (int) Math.round(src.width * scale);
        int dh = (int) Math.round(src.height * scale);
        int dx = x + (w - dw) / 2;
        int dy = y + (h - dh) / 2;
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, src.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, src.width, src.height, dx, dy, dx + dw, dy + dh, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
    }

    // ---------------------------------------------------------------- version differences

    private static RenderTarget newTarget(int w, int h) {
        //#if MC >= 1.21.2
        return new TextureTarget(w, h, true);
        //#else
        return new TextureTarget(w, h, true, Minecraft.ON_OSX);
        //#endif
    }

    private static void resize(RenderTarget t, int w, int h) {
        //#if MC >= 1.21.2
        t.resize(w, h);
        //#else
        t.resize(w, h, Minecraft.ON_OSX);
        //#endif
    }

    private static void clear(RenderTarget t) {
        //#if MC >= 1.21.2
        t.clear();
        //#else
        t.clear(Minecraft.ON_OSX);
        //#endif
    }

    private static void applyModelView() {
        //#if MC < 1.21.2
        RenderSystem.applyModelViewMatrix();
        //#endif
    }

    void destroyTargets() {
        vrFrame = false;
        frameOpen = false;
        currentEye = -1;
        if (windowTarget != null) {
            ResinVrClient.setMainTarget(windowTarget);
            windowTarget = null;
        }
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
}
