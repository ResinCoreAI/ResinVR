// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

/** A runtime could not start or failed. The message is shown to the player, so keep it plain. */
public class VrException extends Exception {
    public VrException(String message) { super(message); }
    public VrException(String message, Throwable cause) { super(message, cause); }
}
