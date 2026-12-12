// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC < 26.3
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.TestDriver;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Automated tests (-Dresinvr.test.hidden=true) run with the game window hidden. */
@Mixin(Window.class)
public abstract class WindowMixin {
    //#if MC >= 1.21.9
    @Shadow @Final private long handle;
    //#else
    @Shadow @Final private long window;
    //#endif

    /** Vanilla and Fabric: create the window hidden. NeoForge creates it elsewhere, so this may not apply. */
    @Inject(method = "<init>", require = 0, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false))
    private void resinvr$hiddenForTests(CallbackInfo ci) {
        hideNextWindow();
    }

    /** Newer versions create the GLFW window in a static helper instead of the constructor. */
    @Inject(method = "createGlfwWindow", require = 0, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false))
    private static void resinvr$hiddenForTestsStatic(CallbackInfoReturnable<Long> cir) {
        hideNextWindow();
    }

    //#if FORGE
    /**
     * Forge creates the window through its own ImmediateWindowHandler. Forge's Mixin refuses an @Inject at a call
     * inside a constructor, so this wraps the call instead.
     */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "<init>", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J",
            remap = false))
    private long resinvr$hiddenForTestsForge(java.util.function.IntSupplier width, java.util.function.IntSupplier height,
            java.util.function.Supplier<String> title, java.util.function.LongSupplier monitor,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
        hideNextWindow();
        return original.call(width, height, title, monitor);
    }
    //#endif

    private static void hideNextWindow() {
        if (TestDriver.hiddenWindow()) {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        }
    }

    /** Every loader: hide whatever window we ended up with. */
    @Inject(method = "<init>", at = @At("TAIL"))
    private void resinvr$hideForTests(CallbackInfo ci) {
        if (TestDriver.hiddenWindow()) {
            //#if MC >= 1.21.9
            GLFW.glfwHideWindow(handle);
            //#else
            GLFW.glfwHideWindow(window);
            //#endif
        }
    }
}
