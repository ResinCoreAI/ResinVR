// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.4
package ai.resincore.resinvr.mc.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 26.4 made the OpenGL texture class package-private; its GL name is still needed to submit eyes. */
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlTexture")
public interface GlTextureAccessor {
    @Invoker("glId")
    int resinvr$glId();
}
