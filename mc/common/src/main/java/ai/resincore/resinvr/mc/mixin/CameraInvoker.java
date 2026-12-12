// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC < 26.1
package ai.resincore.resinvr.mc.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Used only by the automated smoke test, to compare the VR camera with vanilla's own rotation. */
@Mixin(Camera.class)
public interface CameraInvoker {
    @Invoker("setRotation")
    void resinvr$setRotation(float yRot, float xRot);
}
