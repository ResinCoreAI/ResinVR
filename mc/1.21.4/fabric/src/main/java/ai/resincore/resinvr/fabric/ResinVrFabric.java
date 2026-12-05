// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.fabric;

import ai.resincore.resinvr.mc.ResinVrClient;
import ai.resincore.resinvr.openxr.OpenXrProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** Fabric (and Quilt) entrypoint. Everything else lives in mc/common. */
public final class ResinVrFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ResinVrClient.init(FabricLoader.getInstance().getConfigDir(), new OpenXrProvider());
    }
}
