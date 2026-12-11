// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client;

import net.minecraft.client.player.LocalPlayer;
//#if MC >= 1.21.11
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Takes over the interact control of a hand while {@link #isActive} says so. Modules are asked in
 * order of {@link #getPriority()}, then {@link #getId()}; the first active one gets the hand.
 * In Resin VR the interact control is the use control of that hand's controller.
 */
public interface InteractModule {
    //#if MC >= 1.21.11
    Identifier getId();
    //#else
    ResourceLocation getId();
    //#endif

    default int getPriority() { return 0; }

    boolean isActive(LocalPlayer player, InteractionHand hand, Vec3 handPosition);

    boolean onPress(LocalPlayer player, InteractionHand hand);

    default void reset(@Nullable LocalPlayer player, InteractionHand hand) {}

    default boolean swingsArm() { return true; }
}
