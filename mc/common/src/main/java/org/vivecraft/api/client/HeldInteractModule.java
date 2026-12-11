// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;

/** An interact module that keeps the hand until the control is released or {@link #onHoldTick} says stop. */
public interface HeldInteractModule extends InteractModule {
    default boolean onHoldTick(LocalPlayer player, InteractionHand hand) { return true; }

    void onRelease(@Nullable LocalPlayer player, InteractionHand hand);
}
