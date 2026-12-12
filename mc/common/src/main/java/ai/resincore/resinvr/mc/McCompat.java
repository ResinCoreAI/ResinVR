// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.math.Fov;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
//#if MC >= 1.21.9
import net.minecraft.client.input.MouseButtonInfo;
//#endif
//#if MC >= 1.21.5
import com.mojang.blaze3d.systems.RenderSystem;
//#endif
//#if MC >= 26.4
import ai.resincore.resinvr.mc.mixin.GlTextureAccessor;
//#elif MC >= 1.21.5
import com.mojang.renderpearl.backend.opengl.GlTexture;
//#endif
//#if MC >= 26.2
import ai.resincore.resinvr.mc.mixin.GameRendererAccessor;
import com.mojang.renderpearl.api.GpuFormat;
import org.joml.Vector4f;
//#else
import ai.resincore.resinvr.mc.mixin.MinecraftAccessor;
//#endif
import ai.resincore.resinvr.mc.mixin.MouseHandlerInvoker;

/**
 * Every Minecraft call whose name or shape changed between the supported versions, in one place.
 * The rest of the shared code calls these instead of Minecraft directly.
 */
public final class McCompat {
    private McCompat() {}

    public static final float NEAR = 0.05f;

    public static Screen screen(Minecraft mc) {
        //#if MC >= 26.2
        return mc.gui.screen();
        //#else
        return mc.screen;
        //#endif
    }

    public static void setScreen(Minecraft mc, Screen screen) {
        //#if MC >= 26.2
        mc.gui.setScreen(screen);
        //#else
        mc.setScreen(screen);
        //#endif
    }

    /** The loading overlay (resource reload), or null. */
    public static Object overlay(Minecraft mc) {
        //#if MC >= 26.2
        return mc.gui.overlay();
        //#else
        return mc.getOverlay();
        //#endif
    }

    public static long windowHandle(Minecraft mc) {
        //#if MC >= 1.21.9
        return mc.getWindow().handle();
        //#else
        return mc.getWindow().getWindow();
        //#endif
    }

    public static boolean isF7Down(Minecraft mc) {
        //#if MC >= 26.3
        return InputConstants.isKeyDown(InputConstants.KEY_F7);
        //#elif MC >= 1.21.9
        return InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_F7);
        //#else
        return InputConstants.isKeyDown(mc.getWindow().getWindow(), InputConstants.KEY_F7);
        //#endif
    }

    public static String versionName() {
        //#if MC >= 1.21.6
        return net.minecraft.SharedConstants.getCurrentVersion().name();
        //#else
        return net.minecraft.SharedConstants.getCurrentVersion().getName();
        //#endif
    }

    /** Opens the create-world screen (automated test only). */
    public static void openCreateWorld(Minecraft mc) {
        Screen back = screen(mc);
        //#if MC >= 1.21.9
        CreateWorldScreen.openFresh(mc, () -> setScreen(mc, back));
        //#else
        CreateWorldScreen.openFresh(mc, back);
        //#endif
    }

    public static int selectedSlot(Minecraft mc) {
        //#if MC >= 1.21.5
        return mc.player.getInventory().getSelectedSlot();
        //#else
        return mc.player.getInventory().selected;
        //#endif
    }

    public static void setSelectedSlot(Minecraft mc, int slot) {
        //#if MC >= 1.21.5
        mc.player.getInventory().setSelectedSlot(slot);
        //#else
        mc.player.getInventory().selected = slot;
        //#endif
    }

    // ---------------------------------------------------------------- mouse

    public static void mouseMove(Minecraft mc, double x, double y) {
        //#if MC >= 26.3
        ((MouseHandlerInvoker) mc.mouseHandler).resinvr$onMove(windowHandle(mc), x, y, 0, 0);
        //#else
        ((MouseHandlerInvoker) mc.mouseHandler).resinvr$onMove(windowHandle(mc), x, y);
        //#endif
    }

    /** Left (or right) mouse button press or release over the current screen. */
    public static void mouseButton(Minecraft mc, boolean right, boolean press) {
        int button = right ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT;
        int action = press ? InputConstants.PRESS : InputConstants.RELEASE;
        //#if MC >= 1.21.9
        ((MouseHandlerInvoker) mc.mouseHandler).resinvr$onButton(windowHandle(mc), new MouseButtonInfo(button, 0), action);
        //#else
        ((MouseHandlerInvoker) mc.mouseHandler).resinvr$onPress(windowHandle(mc), button, action, 0);
        //#endif
    }

    // ---------------------------------------------------------------- render targets

    /** The render target vanilla draws the frame into. */
    public static RenderTarget mainTarget(Minecraft mc) {
        //#if MC >= 26.2
        return mc.gameRenderer.mainRenderTarget();
        //#else
        return mc.getMainRenderTarget();
        //#endif
    }

    /** Swaps the main render target, so vanilla code draws into an eye or the GUI panel. */
    public static void setMainTarget(Minecraft mc, RenderTarget target) {
        //#if MC >= 26.2
        ((GameRendererAccessor) mc.gameRenderer).resinvr$setMainRenderTarget(target);
        //#else
        ((MinecraftAccessor) mc).resinvr$setMainRenderTarget(target);
        //#endif
    }

    public static RenderTarget newTarget(String name, int w, int h) {
        //#if MC >= 26.3
        return new TextureTarget(name, w, h, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        //#elif MC >= 26.2
        return new TextureTarget(name, w, h, true, GpuFormat.RGBA8_UNORM);
        //#elif MC >= 1.21.5
        return new TextureTarget(name, w, h, true);
        //#elif MC >= 1.21.2
        return new TextureTarget(w, h, true);
        //#else
        return new TextureTarget(w, h, true, Minecraft.ON_OSX);
        //#endif
    }

    public static void resize(RenderTarget t, int w, int h) {
        //#if MC >= 1.21.2
        t.resize(w, h);
        //#else
        t.resize(w, h, Minecraft.ON_OSX);
        //#endif
    }

    /** True when the game draws with OpenGL, which ResinVR needs (26.x can also use Vulkan). */
    public static boolean usesOpenGl(Minecraft mc) {
        // Only 26.2 and later can draw with something else (Vulkan); before that it is always OpenGL.
        //#if MC >= 26.2
        return glId(mainTarget(mc).getColorTexture()) != 0;
        //#else
        return true;
        //#endif
    }

    //#if MC >= 1.21.5
    /**
     * GL name of a game texture, 0 when it is not an OpenGL texture. Looks inside wrappers that
     * hold the real texture, such as the usage checks NeoForge puts around textures in its
     * development runs.
     */
    static int glId(Object texture) {
        for (int i = 0; i < 4 && texture != null; i++) {
            //#if MC >= 26.4
            if (texture instanceof GlTextureAccessor) return ((GlTextureAccessor) texture).resinvr$glId();
            //#else
            if (texture instanceof GlTexture) return ((GlTexture) texture).glId();
            //#endif
            try {
                texture = texture.getClass().getMethod("getRealTexture").invoke(texture);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return 0;
            }
        }
        return 0;
    }
    //#endif

    /** GL texture name of the target's color, 0 when there is none. */
    public static int colorTexture(RenderTarget t) {
        //#if MC >= 1.21.5
        return glId(t.getColorTexture());
        //#else
        return t.getColorTextureId();
        //#endif
    }

    /** GL texture name of the target's depth, 0 when there is none. */
    public static int depthTexture(RenderTarget t) {
        //#if MC >= 1.21.5
        return glId(t.getDepthTexture());
        //#else
        return t.getDepthTextureId();
        //#endif
    }

    /** Clears a target's color to {@code argb} and its depth to far. */
    public static void clear(RenderTarget t, int argb) {
        //#if MC >= 26.2
        Vector4f color = new Vector4f(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f, ((argb >>> 24) & 0xFF) / 255f);
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(t.getColorTexture(), color, t.getDepthTexture(), clearDepth());
        //#elif MC >= 1.21.5
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(t.getColorTexture(), argb, t.getDepthTexture(), clearDepth());
        //#else
        t.setClearColor(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f, ((argb >>> 24) & 0xFF) / 255f);
        //#if MC >= 1.21.2
        t.clear();
        //#else
        t.clear(Minecraft.ON_OSX);
        //#endif
        //#endif
    }

    /** Makes the target the one GL draws into. From 1.21.5 on every draw names its target, so nothing to do. */
    public static void bindWrite(RenderTarget t) {
        //#if MC < 1.21.5
        t.bindWrite(true);
        //#endif
    }

    // ---------------------------------------------------------------- player skin

    /** The local player's skin: its GL texture name and whether it uses the slim (3-pixel) arms. */
    public record Skin(int texture, boolean slim) {}

    /** The local player's skin, or null when there is no player or its texture is not on the GPU yet. */
    public static Skin playerSkin(Minecraft mc) {
        if (mc.player == null) return null;
        try {
            //#if MC >= 1.20.2
            var skin = mc.player.getSkin();
            //#if MC >= 1.21.9
            var location = skin.body().texturePath();
            //#else
            var location = skin.texture();
            //#endif
            //#else
            var location = mc.player.getSkinTextureLocation();
            //#endif
            var texture = mc.getTextureManager().getTexture(location);
            //#if MC >= 1.21.5
            //#if MC >= 26.4
            int id = glId(texture.textureView().texture());
            //#else
            int id = glId(texture.getTexture());
            //#endif
            //#else
            int id = texture.getId();
            //#endif
            //#if MC >= 1.20.2
            // Both versions' model enums name the slim model SLIM.
            return id == 0 ? null : new Skin(id, "SLIM".equals(skin.model().name()));
            //#else
            return id == 0 ? null : new Skin(id, "slim".equals(mc.player.getModelName()));
            //#endif
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- projection and depth

    public static float depthFar(Minecraft mc) {
        //#if MC >= 26.1
        return cameraState(mc).depthFar;
        //#else
        return mc.gameRenderer.getDepthFar();
        //#endif
    }

    //#if MC >= 26.1
    /** The camera as extracted for this frame; the level renderer draws from it. */
    public static net.minecraft.client.renderer.state.level.CameraRenderState cameraState(Minecraft mc) {
        //#if MC >= 26.2
        return mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        //#else
        return mc.gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
        //#endif
    }
    //#endif

    /** Depth the frame is cleared to: far away. */
    public static double clearDepth() {
        //#if MC >= 26.2
        return 0.0; // reversed depth
        //#else
        return 1.0;
        //#endif
    }

    /** The GL depth test that lets nearer things through, for the version's depth convention. */
    public static int depthFunc() {
        //#if MC >= 26.2
        return GL11.GL_GEQUAL;
        //#else
        return GL11.GL_LEQUAL;
        //#endif
    }

    /** An eye's projection in the version's depth convention. */
    public static Matrix4f eyeProjection(Fov f, float far) {
        //#if MC >= 26.2
        // Reversed depth, like Projection.getMatrix: the near and far planes trade places. The frustum
        // edges are given at the first plane, here the far one.
        boolean zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
        return new Matrix4f().setFrustum(
                (float) (far * f.tanLeft()), (float) (far * f.tanRight()),
                (float) (far * f.tanDown()), (float) (far * f.tanUp()), far, NEAR, zeroToOne);
        //#else
        return new Matrix4f().setFrustum(
                (float) (NEAR * f.tanLeft()), (float) (NEAR * f.tanRight()),
                (float) (NEAR * f.tanDown()), (float) (NEAR * f.tanUp()), NEAR, far);
        //#endif
    }
}
