// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.2
import org.spongepowered.asm.mixin.injection.ModifyArg;
//#endif

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void resinvr$tick(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onTick();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void resinvr$tickEnd(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.onTickEnd();
    }

    //#if MC >= 26.2
    @Inject(method = "close", at = @At("HEAD"))
    //#else
    @Inject(method = "destroy", at = @At("HEAD"))
    //#endif
    private void resinvr$destroy(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.shutdown();
    }

    //#if MC >= 26.1
    /** The right controller picks blocks and entities in place of the crosshair. */
    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void resinvr$controllerPick(float partialTicks, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.pointer().pick(partialTicks);
    }
    //#endif

    //#if MC >= 26.2
    /** No vsync to the monitor while a headset paces the frames. */
    @ModifyArg(method = "renderFrame", index = 1, at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuSurface$PresentMode;getSupportedVsyncMode(Ljava/util/Collection;Z)Lcom/mojang/renderpearl/api/device/GpuSurface$PresentMode;"))
    private boolean resinvr$vsync(boolean vsync) {
        ResinVrClient vr = ResinVrClient.get();
        return vsync && (vr == null || !vr.vsyncOff());
    }
    //#endif
}
