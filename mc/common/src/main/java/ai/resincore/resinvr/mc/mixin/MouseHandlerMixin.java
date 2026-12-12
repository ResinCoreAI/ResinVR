// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In VR the head turns the view, not the mouse. In the desktop preview the mouse moves the simulated head. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.20.5
    private void resinvr$turn(double movementTime, CallbackInfo ci) {
    //#else
    private void resinvr$turn(CallbackInfo ci) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        //#if MC >= 1.21.9
        boolean invert = minecraft.options.invertMouseY().get();
        //#else
        boolean invert = minecraft.options.invertYMouse().get();
        //#endif
        double dy = invert ? -accumulatedDY : accumulatedDY;
        if (vr != null && vr.onMouseTurn(accumulatedDX, dy, minecraft.options.sensitivity().get())) ci.cancel();
    }
}
