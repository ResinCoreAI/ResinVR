// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 1.21.5
package ai.resincore.resinvr.mc.mixin;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientInput.class)
public interface ClientInputAccessor {
    @Accessor("moveVector")
    Vec2 resinvr$getMoveVector();

    @Accessor("moveVector")
    void resinvr$setMoveVector(Vec2 move);
}
