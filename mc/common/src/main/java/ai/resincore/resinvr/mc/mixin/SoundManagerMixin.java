// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//#if MC >= 1.21.6
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#else
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

/**
 * Sounds the game starts, so VR can answer some of them with a controller pulse (a shield
 * stopping a hit). Every version plays the shield's block sound for its user, through a packet
 * or an entity event, so this one place catches it.
 */
@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
    @Inject(method = "play", at = @At("HEAD"))
    //#if MC >= 1.21.6
    private void resinvr$sound(SoundInstance sound, CallbackInfoReturnable<?> cir) {
    //#else
    private void resinvr$sound(SoundInstance sound, CallbackInfo ci) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null || sound == null) return;
        //#if MC >= 1.21.11
        String id = String.valueOf(sound.getIdentifier());
        //#else
        String id = String.valueOf(sound.getLocation());
        //#endif
        vr.onSound(id, sound.getX(), sound.getY(), sound.getZ());
    }
}
