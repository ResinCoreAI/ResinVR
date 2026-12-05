// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * The level renderer empties the extracted entity lists once it has submitted them. In VR the world is
 * drawn twice per frame, so they are kept until the second eye.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererVrMixin {
    @Shadow @Final private LevelRenderState levelRenderState;

    @WrapOperation(method = "submitFeatures", at = @At(value = "INVOKE", target = "Ljava/util/List;clear()V"))
    private void resinvr$keepForSecondEye(List<?> list, Operation<Void> original) {
        ResinVrClient vr = ResinVrClient.get();
        boolean extracted = list == levelRenderState.entityRenderStates
                || list == levelRenderState.blockEntityRenderStates
                || list == levelRenderState.blockBreakingRenderStates;
        if (extracted && vr != null && vr.renderer().isFirstOfTwoEyes()) return;
        original.call(list);
    }
}
