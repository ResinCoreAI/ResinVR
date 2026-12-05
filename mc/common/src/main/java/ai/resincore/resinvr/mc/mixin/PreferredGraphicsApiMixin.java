// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.mc.ResinVrClient;
import com.mojang.renderpearl.api.device.GpuBackend;
import com.mojang.renderpearl.backend.opengl.GlBackend;
import net.minecraft.client.PreferredGraphicsApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/** ResinVR hands OpenGL textures to the headset: when VR may start, OpenGL is tried first. */
@Mixin(PreferredGraphicsApi.class)
public abstract class PreferredGraphicsApiMixin {
    @Inject(method = "getBackendsToTry", at = @At("RETURN"), cancellable = true)
    private void resinvr$openGlFirst(CallbackInfoReturnable<GpuBackend[]> cir) {
        ResinVrClient vr = ResinVrClient.get();
        VrConfig config = vr != null ? vr.config() : new VrConfig();
        if (VrSession.requestFromSystemProperties(config) == VrSession.Request.OFF) return;
        GpuBackend[] backends = cir.getReturnValue();
        List<GpuBackend> sorted = new ArrayList<>();
        for (GpuBackend b : backends) if (b instanceof GlBackend) sorted.add(b);
        for (GpuBackend b : backends) if (!(b instanceof GlBackend)) sorted.add(b);
        cir.setReturnValue(sorted.toArray(new GpuBackend[0]));
    }
}
