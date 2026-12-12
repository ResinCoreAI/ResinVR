// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC < 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
//#if MC >= 1.21
import net.minecraft.client.DeltaTracker;
//#endif
import net.minecraft.client.gui.Gui;
//#if MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#endif
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The HUD is a panel in VR: a crosshair in its middle points nowhere, and the vignette would darken the panel. */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21
    private void resinvr$noCrosshair(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //#elif MC >= 1.20.5
    private void resinvr$noCrosshair(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
    //#elif MC >= 1.20
    private void resinvr$noCrosshair(GuiGraphics graphics, CallbackInfo ci) {
    //#else
    private void resinvr$noCrosshair(com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }

    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.20
    private void resinvr$noVignette(GuiGraphics graphics, Entity entity, CallbackInfo ci) {
    //#elif MC >= 1.19.4
    private void resinvr$noVignette(com.mojang.blaze3d.vertex.PoseStack pose, Entity entity, CallbackInfo ci) {
    //#else
    private void resinvr$noVignette(Entity entity, CallbackInfo ci) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }
}
