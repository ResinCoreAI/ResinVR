// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#if MC >= 26.2
import net.minecraft.client.gui.Hud;
//#else
import net.minecraft.client.gui.Gui;
//#endif
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The HUD is a panel in VR: a crosshair in its middle points nowhere, and the vignette would darken the panel. */
//#if MC >= 26.2
@Mixin(Hud.class)
//#else
@Mixin(Gui.class)
//#endif
public abstract class HudMixin {
    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void resinvr$noCrosshair(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isActive()) ci.cancel();
    }

    @Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
    private void resinvr$noVignette(GuiGraphicsExtractor graphics, Entity camera, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.isActive()) ci.cancel();
    }
}
