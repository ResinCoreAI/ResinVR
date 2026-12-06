// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No frame cap while a headset paces the frames. The game caps menus at 60 FPS, the max FPS
 * setting may be below the headset's rate, and from 1.21.2 on it drops to 30 and then 10 FPS when
 * there has been no keyboard or mouse input for a while (controllers don't count) or the window
 * is minimized. Any of those leaves the headset showing old frames, which judders and makes people
 * ill. The headset's own frame wait keeps the pace instead.
 */
//#if MC >= 1.21.2
@Mixin(com.mojang.blaze3d.platform.FramerateLimitTracker.class)
//#else
@Mixin(net.minecraft.client.Minecraft.class)
//#endif
public abstract class FramerateLimitMixin {
    /** The game treats this limit and above as unlimited. */
    private static final int UNLIMITED = 260;

    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void resinvr$headsetPaces(CallbackInfoReturnable<Integer> cir) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null && vr.headsetPacesFrames()) cir.setReturnValue(UNLIMITED);
    }
}
