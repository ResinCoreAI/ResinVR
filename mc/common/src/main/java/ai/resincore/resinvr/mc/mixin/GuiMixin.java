// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC < 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The HUD is a panel in VR: a crosshair in its middle points nowhere, and the vignette would darken the panel. */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void resinvr$noCrosshair(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }

    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    private void resinvr$noVignette(GuiGraphics graphics, Entity entity, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isVrFrame()) ci.cancel();
    }
}
