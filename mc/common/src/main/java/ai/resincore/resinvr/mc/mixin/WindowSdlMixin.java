// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.3
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.TestDriver;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Automated tests (-Dresinvr.test.hidden=true) run with the game window hidden. */
@Mixin(Window.class)
public abstract class WindowSdlMixin {
    private static final long SDL_WINDOW_HIDDEN = 0x8L;

    @ModifyArg(method = "createWindow", require = 0, index = 3, at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private long resinvr$hiddenForTests(long flags) {
        return hidden(flags);
    }

    /** Forge creates the window in its own static createWindowStatic (shared with its loading screen). */
    @ModifyArg(method = "createWindowStatic", require = 0, index = 3, at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private static long resinvr$hiddenForTestsForge(long flags) {
        return hidden(flags);
    }

    private static long hidden(long flags) {
        return TestDriver.hiddenWindow() ? flags | SDL_WINDOW_HIDDEN : flags;
    }
}
