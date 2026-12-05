// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void resinvr$tick(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onTick();
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void resinvr$destroy(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.shutdown();
    }
}
