// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.HandItems;
import ai.resincore.resinvr.mc.ResinVrClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
//#if MC < 26.3
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.renderer.PostChain;
//#endif
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The VR frame from 26.1 on. The game sets up the camera and extracts what to draw first
 * (GameRenderer.update and extract), then draws (GameRenderer.render) and shows the main target.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererVrMixin {
    private static final Vector4f TRANSPARENT = new Vector4f(0, 0, 0, 0);

    /** Before the camera is set up: wait for the headset's frame and put the player's look on the head. */
    @Inject(method = "update", at = @At("HEAD"))
    private void resinvr$beginVrFrame(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.beginVrFrame();
    }

    //#if MC >= 26.4
    /**
     * Start of drawing: from here on the GUI panel is the main target, cleared to transparent. 26.4 no longer
     * clears the main target first when a world is drawn, so the frame starts at the top of render.
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void resinvr$beginFrame(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null) return;
        vr.onRenderStart();
        RenderTarget gui = vr.renderer().guiTarget();
        if (gui != null) {
            com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder()
                    .clearColorAndDepthTextures(gui.getColorTexture(), TRANSPARENT, gui.getDepthTexture(), 0.0);
        }
    }

    /** Without a world, the game clears the main target to the menu colour; the panel is already cleared. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lorg/joml/Vector4fc;Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
    private void resinvr$menuClear(CommandEncoder encoder, GpuTexture color, Vector4fc clearColor, GpuTexture depth, double clearDepth,
                                   Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || vr.renderer().guiTarget() == null) original.call(encoder, color, clearColor, depth, clearDepth);
    }
    //#elif MC >= 26.2
    /** The first clear of the frame: from here on the GUI panel is the main target, cleared to transparent. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lorg/joml/Vector4fc;Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
    private void resinvr$beginFrame(CommandEncoder encoder, GpuTexture color, Vector4fc clearColor, GpuTexture depth, double clearDepth,
                                    Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onRenderStart();
        RenderTarget gui = vr == null ? null : vr.renderer().guiTarget();
        if (gui == null) {
            original.call(encoder, color, clearColor, depth, clearDepth);
        } else {
            original.call(encoder, gui.getColorTexture(), (Vector4fc) TRANSPARENT, gui.getDepthTexture(), clearDepth);
        }
    }
    //#else
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/renderpearl/api/textures/GpuTexture;ILcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
    private void resinvr$beginFrame(CommandEncoder encoder, GpuTexture color, int clearColor, GpuTexture depth, double clearDepth,
                                    Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onRenderStart();
        RenderTarget gui = vr == null ? null : vr.renderer().guiTarget();
        if (gui == null) {
            original.call(encoder, color, clearColor, depth, clearDepth);
        } else {
            original.call(encoder, gui.getColorTexture(), 0, gui.getDepthTexture(), clearDepth);
        }
    }
    //#endif

    @Inject(method = "render", at = @At("TAIL"))
    private void resinvr$endFrame(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onRenderEnd();
    }

    /** Draw the world once per eye. */
    //#if MC >= 26.3
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private void resinvr$renderEyes(GameRenderer self, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.renderer().renderEyes(() -> original.call(self))) original.call(self);
    }
    //#else
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void resinvr$renderEyes(GameRenderer self, DeltaTracker deltaTracker, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.renderer().renderEyes(() -> original.call(self, deltaTracker))) original.call(self, deltaTracker);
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
            //#if MC >= 26.3
            target = "Lnet/minecraft/client/renderer/LevelRenderer;blitEntityOutline()V"))
            //#else
            target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V"))
            //#endif
    private void resinvr$entityOutline(LevelRenderer self, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(self);
    }

    //#if MC >= 26.3
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V"))
    private void resinvr$postEffects(GameRenderer self, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(self);
    }
    //#else
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;process(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;)V"))
    private void resinvr$postEffects(PostChain self, RenderTarget target, GraphicsResourceAllocator allocator, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(self, target, allocator);
    }
    //#endif

    /**
     * Vanilla clears the depth before drawing the hand over the world. In VR the held items stand in
     * the world at the controllers, and the arms are drawn later against the world's depth, so the
     * clear is skipped.
     */
    //#if MC >= 26.3
    @WrapOperation(method = "render3dHud", at = @At(value = "INVOKE",
    //#else
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
    //#endif
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearDepthTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
    private void resinvr$keepWorldDepth(CommandEncoder encoder, GpuTexture texture, double depth, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(encoder, texture, depth);
    }

    /** The hand has its own projection made for the window; in VR the held items use the eye's, like the world. */
    //#if MC >= 26.3
    @WrapOperation(method = "render3dHud", at = @At(value = "INVOKE",
    //#else
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
    //#endif
            target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lnet/minecraft/client/renderer/Projection;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private com.mojang.renderpearl.api.buffers.GpuBufferSlice resinvr$handProjection(
            net.minecraft.client.renderer.ProjectionMatrixBuffer self, net.minecraft.client.renderer.Projection projection,
            Operation<com.mojang.renderpearl.api.buffers.GpuBufferSlice> original) {
        ResinVrClient vr = ResinVrClient.get();
        org.joml.Matrix4f m = vr == null ? null : vr.eyeProjection(ai.resincore.resinvr.mc.McCompat.depthFar(Minecraft.getInstance()));
        return m != null ? self.getBuffer(m) : original.call(self, projection);
    }

    /** Vanilla's first-person hands follow the head; in VR the held items are drawn at the controllers instead. */
    //#if MC >= 26.3
    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;)V"))
    private void resinvr$handItems(net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer self, float partialTicks, PoseStack pose,
                                   net.minecraft.client.renderer.SubmitNodeCollector out,
                                   net.minecraft.client.renderer.state.level.PlayerRenderState player,
                                   net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState hands,
                                   Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) {
            Minecraft mc = Minecraft.getInstance();
            HandItems.render(pose, out, mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, 1.0F));
        } else {
            original.call(self, partialTicks, pose, out, player, hands);
        }
    }
    //#else
    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            //#if MC >= 26.2
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V"))
            //#else
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V"))
            //#endif
    private void resinvr$handItems(net.minecraft.client.renderer.ItemInHandRenderer self, float partialTicks, PoseStack pose,
                                   net.minecraft.client.renderer.SubmitNodeCollector out, net.minecraft.client.player.LocalPlayer player,
                                   int light, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        //#if MC >= 26.2
        if (vr != null && vr.isVrFrame()) HandItems.render(pose, out, light);
        else original.call(self, partialTicks, pose, out, player, light);
        //#else
        if (vr != null && vr.isVrFrame()) {
            HandItems.render(pose, out, light);
            // Vanilla draws what was submitted only after the hand pass has undone the view; draw it now.
            featureRenderDispatcher.renderAllFeatures();
            renderBuffers.bufferSource().endBatch();
        } else {
            original.call(self, partialTicks, pose, out, player, light);
        }
        //#endif
    }

    //#if MC < 26.2
    @org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    private net.minecraft.client.renderer.feature.FeatureRenderDispatcher featureRenderDispatcher;

    @org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    private net.minecraft.client.renderer.RenderBuffers renderBuffers;
    //#endif
    //#endif

    /** View bobbing and hurt shake move the camera without the head moving; both cause motion sickness in VR. */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void resinvr$noBob(CameraRenderState cameraState, PoseStack poseStack, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void resinvr$noHurtShake(CameraRenderState cameraState, PoseStack poseStack, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }
}
