// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

//#if NEOFORGE || FORGE
//#if NEOFORGE
import net.neoforged.fml.common.Mod;
//#else
import net.minecraftforge.fml.common.Mod;
//#endif

/**
 * NeoForge and Forge have no "provides": the jar declares a second mod, {@code vivecraft}, so add-ons that require
 * Vivecraft find it. This is that mod's entry point; it has nothing to do (Resin VR runs the API).
 */
@Mod("vivecraft")
public final class VivecraftApiMod {
}
//#endif
