// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client.event;

import org.vivecraft.api.client.InteractModule;
import org.vivecraft.api.client.Tracker;

/** Handed to the handlers given to {@code VRClientAPI.addClientRegistrationHandler}. */
public interface VivecraftClientRegistrationEvent {
    void registerTrackers(Tracker... trackers);

    void registerInteractModules(InteractModule... modules);
}
