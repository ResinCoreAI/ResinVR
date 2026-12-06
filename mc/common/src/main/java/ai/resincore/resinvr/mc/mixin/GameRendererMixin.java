// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC < 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
    private void resinvr$beginFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onRenderStart();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void resinvr$endFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onRenderEnd();
    }

    /** Draw the world once per eye. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void resinvr$renderEyes(GameRenderer self, DeltaTracker deltaTracker, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.renderer().renderEyes(() -> original.call(self, deltaTracker))) {
            original.call(self, deltaTracker);
        }
    }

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
    //#else
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;flush()V"))
    private void resinvr$status(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci, @Local GuiGraphics graphics) {
        drawStatus(graphics);
    }
    //#endif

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

    //#if MC >= 1.21.5
    /**
     * Vanilla clears the depth before drawing the hand over the world. The hand is not drawn in VR,
     * and the controllers need the world's depth later, so the clear is skipped.
     */
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void resinvr$keepWorldDepth(com.mojang.blaze3d.systems.CommandEncoder encoder,
                                        com.mojang.blaze3d.textures.GpuTexture texture, double depth, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || !vr.isVrFrame()) original.call(encoder, texture, depth);
    }
    //#endif

    //#if MC >= 1.21.6
    /** The first-person hand follows the head, not the controller; hidden in VR for now. */
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void resinvr$noHand(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }
    //#endif

    @Inject(method = "getProjectionMatrix", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void resinvr$eyeProjection(float fov, CallbackInfoReturnable<Matrix4f> cir) {
    //#else
    private void resinvr$eyeProjection(double fov, CallbackInfoReturnable<Matrix4f> cir) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        Matrix4f m = vr == null ? null : vr.eyeProjection(getDepthFar());
        if (m != null) cir.setReturnValue(m);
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
