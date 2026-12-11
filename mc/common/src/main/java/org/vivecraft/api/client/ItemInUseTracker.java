// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client;

import net.minecraft.client.player.LocalPlayer;

/** A tracker that can keep the held item in use, as if the use key stayed down. */
public interface ItemInUseTracker extends Tracker {
    boolean itemInUse(LocalPlayer player);
}
