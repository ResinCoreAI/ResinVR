// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client;

import net.minecraft.client.player.LocalPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Runs for the local player each tick or each frame, only in VR: {@link #idleProcess} first, then
 * {@link #activeProcess} or {@link #inactiveProcess} depending on {@link #isActive}.
 */
public interface Tracker {
    ProcessType processType();

    boolean isActive(@Nullable LocalPlayer player);

    default void idleProcess(@Nullable LocalPlayer player) {}

    void activeProcess(@Nullable LocalPlayer player);

    default void inactiveProcess(@Nullable LocalPlayer player) {}

    enum ProcessType {
        PER_FRAME,
        PER_TICK
    }
}
