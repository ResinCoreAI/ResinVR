// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC < 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.HandItems;
import ai.resincore.resinvr.mc.ResinVrClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
//#if MC >= 1.21
import net.minecraft.client.DeltaTracker;
//#endif
import net.minecraft.client.Minecraft;
//#if MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#endif
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.network.chat.FormattedText;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    public abstract float getDepthFar();

    @Inject(method = "render", at = @At("HEAD"))
    //#if MC >= 1.21
    private void resinvr$beginFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
    //#else
    private void resinvr$beginFrame(float partialTick, long nanos, boolean renderLevel, CallbackInfo ci) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onRenderStart();
    }

    @Inject(method = "render", at = @At("TAIL"))
    //#if MC >= 1.21
    private void resinvr$endFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
    //#else
    private void resinvr$endFrame(float partialTick, long nanos, boolean renderLevel, CallbackInfo ci) {
    //#endif
        //#if MC < 1.19.4
        // Before 1.19.4 nothing in this method follows the GUI, so the status line goes on top here,
        // before the frame (and with it the GUI panel) is finished.
        drawStatus(new PoseStack());
        //#endif
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onRenderEnd();
    }

    /** Draw the world once per eye. */
    //#if MC >= 1.21
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void resinvr$renderEyes(GameRenderer self, DeltaTracker deltaTracker, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.renderer().renderEyes(() -> original.call(self, deltaTracker))) {
            original.call(self, deltaTracker);
        }
    }
    //#elif MC >= 1.20.5
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(FJ)V"))
    private void resinvr$renderEyes(GameRenderer self, float partialTick, long nanos, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.renderer().renderEyes(() -> original.call(self, partialTick, nanos))) {
            original.call(self, partialTick, nanos);
        }
    }
    //#else
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void resinvr$renderEyes(GameRenderer self, float partialTick, long nanos, PoseStack pose, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.renderer().renderEyes(() -> original.call(self, partialTick, nanos, pose))) {
            original.call(self, partialTick, nanos, pose);
        }
    }
    //#endif

    /** World icons are taken from the left eye instead of the GUI panel. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;tryTakeScreenshotIfNeeded()V"))
    private void resinvr$worldIcon(GameRenderer self, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null) original.call(self);
        else vr.renderer().withLeftEyeAsMain(() -> original.call(self));
    }

    /** Glowing outlines and post effects are sized to the window; skipped in VR for now. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V"))
    private void resinvr$entityOutline(LevelRenderer self, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(self);
    }

    //#if MC == 1.21.5
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;process(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Ljava/util/function/Consumer;)V"))
    private void resinvr$postEffect(PostChain self, com.mojang.blaze3d.pipeline.RenderTarget target,
                                    com.mojang.blaze3d.resource.GraphicsResourceAllocator allocator,
                                    java.util.function.Consumer<com.mojang.blaze3d.systems.RenderPass> uniforms, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(self, target, allocator, uniforms);
    }
    //#elif MC >= 1.21.2
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;process(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;)V"))
    private void resinvr$postEffect(PostChain self, com.mojang.blaze3d.pipeline.RenderTarget target,
                                    com.mojang.blaze3d.resource.GraphicsResourceAllocator allocator, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(self, target, allocator);
    }
    //#else
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;process(F)V"))
    private void resinvr$postEffect(PostChain self, float partialTick, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(self, partialTick);
    }
    //#endif

    /** Status line (preview notice, "no headset found", ...) on top of every HUD and menu. */
    //#if MC >= 1.21.6
    // From 1.21.6 the GUI is collected first and drawn later; the toasts are the last thing collected.
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/ToastManager;render(Lnet/minecraft/client/gui/GuiGraphics;)V"))
    private GuiGraphics resinvr$status(GuiGraphics graphics) {
        drawStatus(graphics);
        return graphics;
    }
    //#elif MC >= 1.20
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;flush()V"))
    //#if MC >= 1.21
    private void resinvr$status(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci, @Local GuiGraphics graphics) {
    //#else
    private void resinvr$status(float partialTick, long nanos, boolean renderLevel, CallbackInfo ci, @Local GuiGraphics graphics) {
    //#endif
        drawStatus(graphics);
    }
    //#elif MC >= 1.19.4
    // Before 1.20 the GUI draws straight onto a PoseStack; the toasts are drawn last.
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/ToastComponent;render(Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private PoseStack resinvr$status(PoseStack pose) {
        drawStatus(pose);
        return pose;
    }
    //#endif

    //#if MC >= 1.20
    private static void drawStatus(GuiGraphics graphics) {
        ResinVrClient vr = ResinVrClient.get();
        String line = vr == null ? null : vr.statusLine();
        if (line == null) return;
        Minecraft mc = Minecraft.getInstance();
        int width = graphics.guiWidth() - 8;
        int lines = mc.font.split(FormattedText.of(line), width).size();
        graphics.fill(0, 0, graphics.guiWidth(), 6 + lines * 9, 0xA0000000);
        graphics.drawWordWrap(mc.font, FormattedText.of(line), 4, 4, width, 0xFFFFD27A);
    }
    //#else
    private static void drawStatus(PoseStack pose) {
        ResinVrClient vr = ResinVrClient.get();
        String line = vr == null ? null : vr.statusLine();
        if (line == null) return;
        Minecraft mc = Minecraft.getInstance();
        int guiWidth = mc.getWindow().getGuiScaledWidth();
        int width = guiWidth - 8;
        int lines = mc.font.split(FormattedText.of(line), width).size();
        net.minecraft.client.gui.GuiComponent.fill(pose, 0, 0, guiWidth, 6 + lines * 9, 0xA0000000);
        //#if MC >= 1.19.4
        mc.font.drawWordWrap(pose, FormattedText.of(line), 4, 4, width, 0xFFFFD27A);
        //#else
        mc.font.drawWordWrap(FormattedText.of(line), 4, 4, width, 0xFFFFD27A);
        //#endif
    }
    //#endif

    //#if MC >= 1.21.5
    /**
     * Vanilla clears the depth before drawing the hand over the world. In VR the held items stand in
     * the world at the controllers, and the arms are drawn later against the world's depth, so the
     * clear is skipped.
     */
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void resinvr$keepWorldDepth(com.mojang.blaze3d.systems.CommandEncoder encoder,
                                        com.mojang.blaze3d.textures.GpuTexture texture, double depth, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(encoder, texture, depth);
    }
    //#endif

    //#if MC < 1.21.5
    /**
     * Vanilla clears the depth before drawing the hand over the world. In VR the held items stand in
     * the world at the controllers, and the arms are drawn later against the world's depth, so the
     * clear is skipped.
     */
    //#if MC >= 1.21.2
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(I)V"))
    private void resinvr$keepWorldDepth(int mask, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(mask);
    }
    //#else
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V"))
    private void resinvr$keepWorldDepth(int mask, boolean checkError, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(mask, checkError);
    }
    //#endif

    /** Vanilla draws the hand with the window's viewport still set; in VR the hand pass fills the eye. */
    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void resinvr$eyeViewport(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) return;
        org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT, resinvr$viewport);
        ai.resincore.resinvr.mc.McCompat.bindWrite(ai.resincore.resinvr.mc.McCompat.mainTarget(Minecraft.getInstance()));
        resinvr$viewportSaved = true;
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void resinvr$windowViewport(CallbackInfo ci) {
        if (!resinvr$viewportSaved) return;
        resinvr$viewportSaved = false;
        com.mojang.blaze3d.systems.RenderSystem.viewport(resinvr$viewport[0], resinvr$viewport[1], resinvr$viewport[2], resinvr$viewport[3]);
    }

    @org.spongepowered.asm.mixin.Unique
    private final int[] resinvr$viewport = new int[4];
    @org.spongepowered.asm.mixin.Unique
    private boolean resinvr$viewportSaved;
    //#endif

    //#if MC >= 1.21.6
    @Shadow
    @org.spongepowered.asm.mixin.Final
    private net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer levelProjectionMatrixBuffer;

    /** The hand has its own projection made for the window; in VR the held items use the eye's, like the world. */
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/CachedPerspectiveProjectionMatrixBuffer;getBuffer(IIF)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private com.mojang.blaze3d.buffers.GpuBufferSlice resinvr$handProjection(
            net.minecraft.client.renderer.CachedPerspectiveProjectionMatrixBuffer self, int width, int height, float fov,
            Operation<com.mojang.blaze3d.buffers.GpuBufferSlice> original) {
        ResinVrClient vr = ResinVrClient.get();
        Matrix4f m = vr == null ? null : vr.eyeProjection(getDepthFar());
        return m != null ? levelProjectionMatrixBuffer.getBuffer(m) : original.call(self, width, height, fov);
    }
    //#endif

    /** Vanilla's first-person hands follow the head; in VR the held items are drawn at the controllers instead. */
    //#if MC >= 1.21.9
    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V"))
    private void resinvr$handItems(net.minecraft.client.renderer.ItemInHandRenderer self, float partialTicks, PoseStack pose,
                                   net.minecraft.client.renderer.SubmitNodeCollector out, net.minecraft.client.player.LocalPlayer player,
                                   int light, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) {
            HandItems.render(pose, out, light);
            // Vanilla draws what was submitted only after the hand pass has undone the view; draw it now.
            featureRenderDispatcher.renderAllFeatures();
            renderBuffers.bufferSource().endBatch();
        } else {
            original.call(self, partialTicks, pose, out, player, light);
        }
    }

    @Shadow
    @org.spongepowered.asm.mixin.Final
    private net.minecraft.client.renderer.feature.FeatureRenderDispatcher featureRenderDispatcher;

    @Shadow
    @org.spongepowered.asm.mixin.Final
    private net.minecraft.client.renderer.RenderBuffers renderBuffers;
    //#else
    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V"))
    private void resinvr$handItems(net.minecraft.client.renderer.ItemInHandRenderer self, float partialTicks, PoseStack pose,
                                   net.minecraft.client.renderer.MultiBufferSource.BufferSource out, net.minecraft.client.player.LocalPlayer player,
                                   int light, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) HandItems.render(self, pose, out, light);
        else original.call(self, partialTicks, pose, out, player, light);
    }
    //#endif

    @Inject(method = "getProjectionMatrix", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void resinvr$eyeProjection(float fov, CallbackInfoReturnable<Matrix4f> cir) {
    //#elif MC >= 1.19.3
    private void resinvr$eyeProjection(double fov, CallbackInfoReturnable<Matrix4f> cir) {
    //#else
    private void resinvr$eyeProjection(double fov, CallbackInfoReturnable<com.mojang.math.Matrix4f> cir) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        Matrix4f m = vr == null ? null : vr.eyeProjection(getDepthFar());
        //#if MC >= 1.19.3
        if (m != null) cir.setReturnValue(m);
        //#else
        if (m != null) {
            // Before 1.19.3 Minecraft has its own matrix class; both store columns first.
            // (JOML writes buffers through their native address, so it fills an array, not a heap buffer.)
            float[] columns = m.get(new float[16]);
            com.mojang.math.Matrix4f projection = new com.mojang.math.Matrix4f();
            projection.load(java.nio.FloatBuffer.wrap(columns));
            cir.setReturnValue(projection);
        }
        //#endif
    }

    /** View bobbing and hurt shake move the camera without the head moving; both cause motion sickness in VR. */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void resinvr$noBob(PoseStack poseStack, float partialTicks, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void resinvr$noHurtShake(PoseStack poseStack, float partialTicks, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }

    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void resinvr$controllerPick(float partialTicks, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.pointer().pick(partialTicks);
    }
}
