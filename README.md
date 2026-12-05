# Resin VR for Meta Quest (standalone, OpenXR) — branch `resin-1.20.4-quest`

This branch is Resin VR for **Minecraft 1.20.4**, built from Vivecraft's `openxr-legacy` branch, the one Vivecraft
branch whose OpenXR provider has a working Android path (OpenGL ES swapchains, the Android OpenXR loader). It is what
the ResinCraft Launcher's Quest app (an APK that runs Minecraft Java on the headset itself) installs.

- On Android it always uses OpenXR (`os.version` contains "Android"); anywhere, `-Dresinvr.provider=openxr|openvr|nullvr`
  picks the provider.
- The launcher's Quest app provides the native pieces the mod loads: `libvloader.so` (the EGL context and the Android
  activity, for `org.vivecraft.util.VLoader`) and Khronos' `libopenxr_loader.so`.
- OpenXR's Java bindings with the Android and OpenGL ES classes come from QuestCraftPlusPlus' LWJGL fork (BSD-3-Clause),
  bundled in the jar as Vivecraft's branch does.
- It has not been run on a headset yet.

# Resin VR

ResinCraft's VR mod: play Minecraft Java with a VR headset (Meta Quest and Rift, HTC Vive, Valve Index, Windows Mixed
Reality and any other SteamVR or OpenXR headset), on Fabric, Quilt, Forge and NeoForge.

Resin VR is a fork of [Vivecraft](https://github.com/Vivecraft/VivecraftMod) by fayer3, Ferri_Arnus, IMS, jrbudda,
minecraft player and Techjar, and like Vivecraft it is licensed under the **LGPL-3.0** (see `LICENSE.md`). All the VR
work is theirs; thank them on [Modrinth](https://modrinth.com/mod/vivecraft) and [Ko-fi](https://ko-fi.com/vivecraft).

What Resin VR changes:
- **Starts in VR when the ResinCraft Launcher says so.** The launcher's VR mode passes `-Dresinvr.start=true` when
  SteamVR, Meta Quest Link or another VR runtime is running, and `false` when none is, so the game opens straight in
  the headset (or on the monitor) without the title screen's VR button. Without the flag it behaves like Vivecraft.
- Updates come through the launcher: no update notice from Vivecraft's Modrinth page.
- Its own name and icon.

What it keeps, on purpose: the mod id and resource namespace `vivecraft`, the network channel and Vivecraft's version
number, so servers running Vivecraft (or its Spigot/Paper plugin) treat Resin VR players as Vivecraft players. Resin VR
and Vivecraft can't be installed together; use one.

## Versions

One branch per Minecraft base, each a Vivecraft `Multiloader-*` branch with the Resin VR changes on top:

| Branch | Minecraft | Loaders | Java |
|---|---|---|---|
| `26.3` | 26.3 | Fabric/Quilt, Forge, NeoForge | 25 |
| `26.2` | 26.2 | Fabric/Quilt, Forge, NeoForge | 25 |
| `26.1` | 26.1 – 26.1.2 | Fabric/Quilt, Forge, NeoForge | 25 |
| `1.21.11` | 1.21.11 | Fabric/Quilt, Forge, NeoForge | 21 |
| `1.21.9` | 1.21.9 – 1.21.10 | Fabric/Quilt, Forge, NeoForge (1.21.10 only) | 21 |
| `1.21.6` | 1.21.6 – 1.21.8 | Fabric/Quilt, Forge, NeoForge (1.21.7 – 1.21.8 only) | 21 |
| `1.21.5` | 1.21.5 | Fabric/Quilt, Forge, NeoForge | 21 |
| `1.21.4` | 1.21.4 | Fabric/Quilt, Forge, NeoForge | 21 |
| `1.21.3` | 1.21.2 – 1.21.3 | Fabric/Quilt, Forge, NeoForge | 21 |
| `1.21` | 1.21 – 1.21.1 | Fabric/Quilt, Forge, NeoForge | 21 |
| `1.20.5` | 1.20.5 – 1.20.6 | Fabric/Quilt, Forge (1.20.6 only), NeoForge | 21 |
| `1.20.4` | 1.20.3 – 1.20.4 | Fabric/Quilt, Forge, NeoForge (1.20.4 only) | 17 |
| `1.20.2` | 1.20.2 | Fabric/Quilt, Forge, NeoForge | 17 |
| `1.20` | 1.20 – 1.20.1 | Fabric/Quilt, Forge | 17 |
| `1.19.4` | 1.19.4 | Fabric/Quilt, Forge | 17 |
| `1.19.3` | 1.19.3 | Fabric/Quilt, Forge | 17 |
| `1.19` | 1.19.2 | Fabric/Quilt, Forge | 17 |
| `1.18` | 1.18.2 | Fabric/Quilt, Forge | 17 |

Older versions (1.7.10 – 1.17) were separate Vivecraft projects built by patching decompiled Minecraft with OptiFine;
Resin VR doesn't cover them.

Build: `./gradlew build` with the Java version above. The jars are in `fabric/build/libs`, `forge/build/libs` and
`neoforge/build/libs`.

---


# Vivecraft Mod (of Vivecraft fabric)
A port of [Vivecraft](https://www.vivecraft.org) to Fabric/Quilt and back to Forge.\
This is an official continuation of the project, using mixin's instead of patches.\
This means we could use a multiloader setup to develop on Fabric, Forge and Quilt at the same time.\
It also removed Optifine as a dependency, so mod compatibility *should* be better as well.

Curseforge: [![DOWNLOAD](https://cf.way2muchnoise.eu/title/667903.svg)](https://www.curseforge.com/minecraft/mc-mods/vivecraft)\
Modrinth: [![Modrinth](https://img.shields.io/modrinth/dt/vivecraft)](https://modrinth.com/mod/vivecraft)

Since this version no longer has Optifine, we recommend you use Sodium (and the rest of the family) on Fabric/Quilt (and the unofficial ports on Forge) to maximize performance. For shaders you can use Iris on Fabric/Quilt (and the unofficial ports on Forge).

## Mod compatibility
Mod compatibility is important to us. If you find any issues, don't be afraid to open an issue. Be sure to check if it isn't already known though, so we don't have duplicates.

## Current status
- [x] Loaded in game
- [x] Moving in game
- [x] Playable (with some bugs and missing features)
- [x] Fully playable
- [x] Sodium support
- [X] Iris support
- [X] In game VR switching
- [ ] API
- [ ] OpenXR support

[Vivecraft Discord server](https://discord.gg/2x3QCk8qa9)\
[Development Discord server](https://discord.gg/jYyyv7zhSW)
