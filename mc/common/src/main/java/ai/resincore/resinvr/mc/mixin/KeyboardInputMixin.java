// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
//#if MC < 1.21.2
import net.minecraft.client.player.Input;
//#endif
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The left thumbstick walks, on top of whatever the keyboard does. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    //#if MC >= 1.21.2
    private void resinvr$stick(CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.applyMovement((KeyboardInput) (Object) this);
    }
    //#else
    private void resinvr$stick(boolean isSneaking, float sneakingSpeedMultiplier, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr != null) vr.applyMovement((Input) (Object) this, isSneaking, sneakingSpeedMultiplier);
    }
    //#endif
}
