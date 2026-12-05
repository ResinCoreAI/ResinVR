# ResinVR plan

ResinVR is a VR mod for Minecraft Java Edition, written from scratch by Puirkle and licensed
AGPL-3.0-only. Goal: one codebase that supports every loader (Forge, Fabric, Quilt, NeoForge) from
the oldest Minecraft version each one supports up to the newest.

## Ground rules

- **Clean room.** ResinVR is inspired by the idea of VR Minecraft, not by anyone's code. No source,
  jar or decompiled output of Vivecraft (or its forks, including the older ResinCoreAI/ResinVR fork)
  is opened, read or copied. The only inputs are public specifications and APIs:
  - the OpenXR specification (Khronos) and, for an OpenVR fallback, the OpenVR headers (Valve),
  - LWJGL's OpenXR / OpenVR / OpenGL bindings,
  - the loaders' own documentation (Fabric, Quilt, Forge, NeoForge),
  - Minecraft itself through the official Mojang mappings / Parchment / Yarn / MCP names.
- **One contributor.** Every commit is authored and committed as
  `Puirkle <100525881+Puirkle@users.noreply.github.com>`, without trailers.
- **License.** AGPL-3.0-only. Every source file starts with
  `SPDX-License-Identifier: AGPL-3.0-only` and `Copyright (C) 2026 Puirkle`.
- **Mod id** `resinvr`, display name ResinVR.

## Client first, server optional

ResinVR is client-side only by default: it works on vanilla servers, Realms, and any modded server.
When the same mod is also installed on the server, it unlocks the full feature set (see phase 4):
other players see VR players' head and hands, aiming and reach follow the hand instead of the head,
and the server can tell who plays in VR. Missing on either side never blocks joining.

## Architecture

```
core/              Java 8, no dependencies. Math (vectors, quaternions, poses, asymmetric
                   projections), play space / tracking, controller -> game input mapping,
                   config, VR session state machine, desktop preview runtime.
runtime-openxr/    Java 8. OpenXR backend on LWJGL 3 (instance, session, swapchains,
                   actions with bindings for common controllers). Depends on core only.
mc/<version>/common/     Minecraft code for one rendering era, Mojang names, no loader API:
                         mixins for stereo rendering, camera, input, GUI in 3D, hooks.
mc/<version>/<loader>/   Thin layer: entrypoint, metadata, logging, packaging.
```

Everything is one Gradle build (`./gradlew build`), each loader layer pulling in `common` as
sources and nesting `core`, `runtime-openxr` and the LWJGL OpenXR module (plus its loader
natives) inside the mod jar.

How a VR frame works (all versions):
1. Begin frame: the runtime predicts head, eye and controller poses for display time.
2. Each eye renders the world into its own framebuffer: the game's main render target is swapped
   for the eye target, the camera gets the eye pose, the projection gets the eye's asymmetric FOV.
3. The HUD and screens render once into a transparent GUI framebuffer, which is drawn into each eye
   as a panel in the world (menus in front of the player, HUD below the view).
4. Controller lasers are drawn, each eye is copied into the runtime's swapchain, frame ends.
5. The desktop window shows a mirror (one eye, or both side by side).

Without a headset, the same path runs against the **desktop preview** runtime (simulated head
moved by the mouse, side-by-side mirror), so the full renderer can be tested on any PC.

### Rendering eras

Minecraft's renderer changed in steps. Each step is one `common` code family; versions inside a
family differ only in small ways, handled with a comment preprocessor (`//? if >=1.21.3`) at build time.

| Era | Versions | What defines it |
|-----|----------|-----------------|
| L1 | 1.7.10 - 1.12.2 | LWJGL 2, fixed-function OpenGL, legacy Forge (and Legacy Fabric / Ornithe) |
| M1 | 1.13 - 1.14.4 | LWJGL 3, GlStateManager, flattening |
| M2 | 1.15 - 1.16.5 | PoseStack / MatrixStack |
| M3 | 1.17 - 1.19.2 | core-profile shaders, Java 17 |
| M4 | 1.19.3 - 1.20.4 | JOML math |
| M5 | 1.20.5 - 1.21.1 | DeltaTracker, new vertex builder API, LWJGL 3.3.3 |
| M6 | 1.21.2 - 1.21.4 | shader program and render target changes |
| M7 | 1.21.5 - 1.21.11 | GpuDevice / RenderPass abstraction (Blaze3D rewrite) |
| M8 | 26.1 and newer | unobfuscated Minecraft, newest renderer |

### Loader coverage

| Loader | Oldest | Newest | Notes |
|--------|--------|--------|-------|
| Fabric | 1.14 | newest | Fabric jar also runs on Quilt |
| Quilt | 1.18.2 | newest | via the Fabric jar; tested separately |
| NeoForge | 1.20.2 | newest | own layer (1.20.1 "NeoForge" is Forge-compatible, uses the Forge jar) |
| Forge (modern) | 1.13 | newest Forge release | |
| Forge (legacy) | 1.7.10 | 1.12.2 | LWJGL 2; see phase 3 |
| Legacy Fabric / Ornithe | 1.3 - 1.13.2 | | community loaders for old versions, after phase 3 |
| Forge before 1.7.10 | 1.6.4 and older | | investigated last; tooling is the question |

## Phases

### Phase 1 - core + first target (this milestone)
- [x] Fresh repository, AGPL license, plan, single Gradle build.
- [x] Core: math, play space, input mapping, config, session, desktop preview; unit tests.
- [x] OpenXR backend: instance, system, session with OpenGL binding, stage/local space,
      per-eye swapchains, actions and suggested bindings (Khronos simple, Oculus Touch,
      Valve Index, HTC Vive, WMR), event loop, frame loop with projection layer.
- [x] Fabric 1.21.1 layer (era M5): stereo rendering, head tracking, eye projections, controller
      movement/turning/buttons, controller aiming, lasers, GUI panel in 3D, mirror, status line.
- [x] Tested in a real 1.21.1 game with the desktop preview (no headset on the dev PC):
      Fabric and NeoForge both pass the smoke test; screenshots in `docs/screenshots/`.
      The OpenXR probe runs for real and reports `XR_ERROR_RUNTIME_UNAVAILABLE` on this PC.
- [ ] Tested on a real headset (needs a PC with one).
- [x] NeoForge 1.21.1 layer on the same `common` (entrypoint + metadata only).

Known gaps after phase 1 (next up):
- The session, swapchain and controller code paths only run with a headset; they follow the spec
  but are untested on hardware. A SteamVR or Meta runtime on a PC with a headset is the next test.
- Movement follows the head, not the controller; no room-scale walking yet.
- Held items are not drawn in the hands; the controllers are simple boxes.
- Fabulous graphics is switched to Fancy in VR; glowing outlines and post effects are skipped.
- F7 is a fixed key; a rebindable key mapping needs each loader's key registration.
- NeoForge dev runs (`runClient`) fail when the project path contains `!`
  (`D:\!CodingD\...`); run them from a mapped drive (`subst`) or another folder.

### Phase 2 - widen the range of versions
1. NeoForge and Forge for 1.21.1, Quilt check.
2. Eras M6, M7, M8 (1.21.2 up to the newest 26.x) for Fabric and NeoForge; Forge where it exists.
3. Eras M4, M3 (1.17 - 1.20.4), then M2, M1 (1.13 - 1.16.5) for Fabric and Forge.
4. Build matrix: one line per (loader, version range) in `versions.json`, one jar each,
   named `ResinVR-<version>-<loader>-<mc range>.jar`.
5. Gameplay depth while widening: room-scale walking (moving in the room moves the player),
   hand-held item rendering at the grip pose, bow aiming from both hands, swimming/climbing by
   arm motion, teleport movement option, seated mode, comfort vignette, height calibration,
   VR settings screen, rebindable controls, keyboard in VR.

### Phase 3 - legacy Forge (1.7.10 - 1.12.2)
- Minecraft uses LWJGL 2 there, which shares package names with LWJGL 3, so the OpenXR binding is
  shaded and relocated (LWJGL 3 core + OpenXR under `ai.resincore.resinvr.shadow.lwjgl`, with its
  natives renamed) and talks to the game's GL context directly.
- Separate `mc/legacy-<version>/forge` layers built with RetroFuturaGradle (1.7.10) and
  ForgeGradle 2.x/3.x (1.8.9 - 1.12.2), fixed-function rendering, coremod/Mixin (MixinBooter/UniMix).
- The core is already Java 8, so it is reused unchanged.

### Phase 4 - server side and multiplayer
- Own network protocol (`resinvr:hello`, `resinvr:pose`), designed here, versioned.
- Server shares VR players' poses so other players see heads and hands, uses the hand for reach,
  bow and trident aim, and reports VR state to plugins. Paper/Spigot plugin later.

### Phase 5 - old community loaders
Legacy Fabric and Ornithe (1.3 - 1.13.2), and pre-1.7.10 Forge if the toolchain allows it.

### Standalone Meta Quest (after phase 2)
The Resin Launcher Quest app (launcher branch `quest`) runs Java Minecraft on the headset itself.
Its hand-over is `quest-handover.md` in the side-session notes. What it gives a VR mod, and what
ResinVR must do to run there:

- **Detect it:** `os.version` starts with `Android-`. The launcher passes `-Dresinvr.start=true`
  and `-Dresinvr.provider=openxr`. ResinVR should honour `resinvr.provider` (only `openxr` exists
  today) and never fall back to the desktop preview on Android.
- **OpenXR loader:** the APK ships Khronos' `libopenxr_loader.so` and passes
  `-Dorg.lwjgl.openxr.libname=<nativeDir>/libopenxr_loader.so`. `OpenXrProvider` must use that and
  skip extracting its bundled desktop loader.
- **Graphics:** the game's GL is MobileGlues (desktop GL translated to GLES 3) on an EGL context
  current on the render thread. The runtime needs `XR_KHR_opengl_es_enable` with
  `XrGraphicsBindingOpenGLESAndroidKHR`, and `XR_KHR_loader_init_android` /
  `XrInstanceCreateInfoAndroidKHR` (JavaVM + activity). The swapchain images are GLES texture
  names; whether MobileGlues accepts them as GL names is the biggest risk, test it first.
- **Bindings:** upstream LWJGL has no GLES/Android OpenXR classes. Either write the few structs and
  functions ourselves from the OpenXR spec with LWJGL's `Struct` and `JNI.callP*` helpers (preferred:
  no extra dependency), or use a BSD-3 LWJGL fork that has them.
- **Native handles:** the launcher's `libvloader.so` (its own code, `quest/src/main/cpp/vloader.c`)
  returns the EGL display/context/config, the JavaVM and the activity, and attaches the thread.
  Today it exports JNI symbols for the old fork's class name. ResinVR uses its own class
  (`ai.resincore.resinvr.openxr.android.AndroidHandles`), so the launcher needs matching exports
  added next to the old ones. That is a launcher change: ask the user first.
- **Release files:** Quest builds must be named `*-quest.jar`. The launcher installs only those on
  a Quest, and never installs them on a PC.
- **Testing:** no emulator can run OpenXR and there is no headset here, so Quest support is checked
  on a real Quest (a friend's Quest 2, per the launcher's `HOW TO TEST.md`).

## Testing

- `./gradlew :core:test` runs the math, play space and input tests.
- `./gradlew :mc-1.21.1-fabric:runClient` with `-Dresinvr.preview=true` starts the desktop preview.
- Automated smoke test (no window on screen, no sound): `-Dresinvr.test.hidden=true
  -Dresinvr.test.autoplay=true` creates a world, captures screenshots of the VR mirror, opens the
  inventory panel, captures again and quits. Screenshots land in `run/screenshots/`.
- Without a headset the OpenXR backend still runs its probe and logs why it can't start
  (for example `XR_ERROR_RUNTIME_UNAVAILABLE`); the HUD shows that reason next to the preview.

## Status

See the bottom of README.md for what works today.
