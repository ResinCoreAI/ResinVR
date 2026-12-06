// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

//#if MC < 26.2
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mutable;
//#endif
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
//#if MC < 1.21.2
import org.spongepowered.asm.mixin.gen.Invoker;
//#endif

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    //#if MC >= 26.2
    /** Makes the game set up the window surface again on the next frame (picks up the vsync change). */
    @Accessor("windowSurfaceNeedsReconfiguring")
    void resinvr$setWindowSurfaceNeedsReconfiguring(boolean value);
    //#else
    /** Swaps the game's main render target, so vanilla code draws into an eye or the GUI panel. */
    @Mutable
    @Accessor("mainRenderTarget")
    void resinvr$setMainRenderTarget(RenderTarget target);
    //#endif

    //#if MC < 1.21.2
    /** The game's frame cap for this frame, for the test run's report. */
    @Invoker("getFramerateLimit")
    int resinvr$getFramerateLimit();
    //#endif
}
