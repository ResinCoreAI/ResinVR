// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

import ai.resincore.resinvr.core.math.Fov;
import ai.resincore.resinvr.core.math.Pose;

/** One eye for the coming frame: its pose in tracking space and its field of view. */
public final class EyeView {
    public final Pose pose;
    public final Fov fov;

    public EyeView(Pose pose, Fov fov) {
        this.pose = pose;
        this.fov = fov;
    }
}
