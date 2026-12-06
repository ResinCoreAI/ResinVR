// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.neoforge;

import ai.resincore.resinvr.mc.ResinVrClient;
import ai.resincore.resinvr.openxr.OpenXrProvider;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;

/** NeoForge entrypoint. Client only; on a server the mod loads and does nothing yet. */
@Mod(value = "resinvr", dist = Dist.CLIENT)
public final class ResinVrNeoForge {
    public ResinVrNeoForge() {
        ResinVrClient.init(FMLPaths.CONFIGDIR.get(), new OpenXrProvider());
    }
}
