// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.forge;

import ai.resincore.resinvr.mc.ResinVrClient;
import ai.resincore.resinvr.openxr.OpenXrProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

/** Forge entrypoint. Client only; on a server the mod loads and does nothing yet. */
@Mod("resinvr")
public final class ResinVrForge {
    public ResinVrForge() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ResinVrClient.init(FMLPaths.CONFIGDIR.get(), new OpenXrProvider());
        }
    }
}
