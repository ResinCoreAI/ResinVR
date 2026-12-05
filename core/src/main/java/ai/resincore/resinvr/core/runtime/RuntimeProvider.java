// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

/** Creates a runtime for a real headset, or explains why it can't. */
public interface RuntimeProvider {
    String name();

    /**
     * Probe for a runtime and a connected headset and return a runtime ready for {@link VrRuntime#start()}.
     * Must not leave anything open when it throws.
     *
     * @throws VrException with a short, player-readable reason, such as "no OpenXR runtime installed"
     */
    VrRuntime create() throws VrException;
}
