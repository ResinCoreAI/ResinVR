// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.2
package ai.resincore.resinvr.mc.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    /** Swaps the main render target, so vanilla code draws into an eye or the GUI panel. */
    @Mutable
    @Accessor("mainRenderTarget")
    void resinvr$setMainRenderTarget(RenderTarget target);
}
