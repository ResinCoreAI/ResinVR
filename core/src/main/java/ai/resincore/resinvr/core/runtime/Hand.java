// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

public enum Hand {
    LEFT, RIGHT;

    public Hand other() { return this == LEFT ? RIGHT : LEFT; }
}
