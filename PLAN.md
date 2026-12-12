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
  - Minecraft itself through the official Mojang mappings / Parchment / Yarn / MCP names,
  - for the Vivecraft add-on API only (`org.vivecraft.api`): Vivecraft's public API documentation
    (https://vivecraft.github.io/javadoc/ and the Mod API wiki pages). Add-ons are tested as black
    boxes: installed and run, never read. See docs/vivecraft-compat.md.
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
mc/common/               Minecraft code shared by every modern version and loader, Mojang names,
                         no loader API: mixins for stereo rendering, camera, input, GUI in 3D.
                         Version differences are `//#if MC >= 1.21.2` branches (see below);
                         calls that merely moved live in McCompat. ResinVR's own drawing (GUI
                         panel, controllers, laser, window mirror) is GlCompositor: plain
                         OpenGL 3.2 core that saves and restores the GL state it touches, so it
                         is the same on every version and renderer.
mc/<version>/<loader>/   Thin layer: entrypoint, metadata, packaging. Its build runs the
                         preprocessor over mc/common for that version and loader.
buildSrc/                The preprocessor and the `resinvr.mc` Gradle plugin.
```

Everything is one Gradle build (`./gradlew build`), each loader layer pulling in `mc/common` as
preprocessed sources and nesting `core`, `runtime-openxr` and the LWJGL OpenXR module (plus its loader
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

Minecraft's renderer changed in steps. Modern versions share `mc/common`; differences are
preprocessor branches, evaluated per target at build time:

```java
//#if MC >= 1.21.2 && !FORGE       conditions: MC <op> <version>, FABRIC, FORGE, NEOFORGE, !, &&, ||
    new code
//#elif MC >= 1.21
    ...
//#else
    old code
//#endif
//#file MC >= 1.21.5               first lines of a file: the whole file only for these targets
```
Inactive lines become blank, so line numbers stay right. The mixin config is generated from the
mixin classes left after preprocessing. When an era differs too much (likely M7's renderer
rewrite), its renderer classes become `//#file`-gated siblings instead of long branches.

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
| M8 | 26.1 and newer | unobfuscated Minecraft, Java 25, extract-then-render frames |

Where things moved inside M7 and M8 (each found by building against that version):
- 1.21.5: GPU device and command encoder (clears name their textures, no `bindWrite`), `GlTexture.glId()`,
  `Inventory.getSelectedSlot()`, `ClientInput.moveVector`, `TextureTarget(name, w, h, depth)`.
- 1.21.6: GUI collected first and drawn later (`GuiRenderer`), no `GameRenderer.setRenderHand`,
  `Screenshot.grab(..., scale, ...)`, `WorldVersion.name()`.
- 1.21.9: input events as records (`MouseButtonInfo`), `Window.handle()`, `invertMouseY`,
  `CreateWorldScreen.openFresh(mc, Runnable)`.
- 1.21.11: `improvedTransparency` replaces Fabulous, `Camera.setup(Level, ...)`.
- 26.1: unobfuscated, Java 25, LWJGL 3.4.1; camera set up in `GameRenderer.update` and extracted
  into `CameraRenderState` before drawing.
- 26.2: screens and overlay on `Gui`, HUD in its own `Hud` class, main target on `GameRenderer`,
  reversed depth, window surfaces with present modes, Vulkan backend next to OpenGL.
- 26.3: renderer moved to `com.mojang.renderpearl`, SDL3 window, 5-argument `onMove`.
  Moved packages are listed once in `mc/common/renames.txt` instead of `//#if` lines.

M8 notes (from the decompiled 26.3; 26.1 and 26.2 differ as listed above):
- The frame is set up first (`GameRenderer.update`: camera; `Minecraft.pick`; `GameRenderer.extract`:
  culling and render states), then drawn (`GameRenderer.render`). ResinVR starts the VR frame before
  `update`, puts the camera on the head there and culls with a view wide enough for both eyes; while
  drawing, each eye moves the extracted camera state to its own pose and projection.
- The main target is `GameRenderer.mainRenderTarget`; `Minecraft` shows it after `render`.
- The level renderer empties its extracted entity lists after submitting them; they are kept until
  the second eye.
- Depth is reversed (cleared to 0, nearer is greater) and may be zero-to-one (`glClipControl`).
- VR needs the OpenGL backend: with VR enabled, OpenGL is tried first; on Vulkan VR does not start
  and says why. A Vulkan OpenXR path is future work.

### Loader coverage

| Loader | Oldest | Newest | Notes |
|--------|--------|--------|-------|
| Fabric | 1.19 | newest | Fabric jar also runs on Quilt |
| Quilt | 1.19 | newest | via the Fabric jar; tested separately |
| NeoForge | 1.20.2 | newest | own layer (1.20.1 "NeoForge" is Forge-compatible, uses the Forge jar) |
| Forge (modern) | 1.19.2 | newest Forge release | |

The OpenXR floor is Minecraft 1.19: LWJGL's OpenXR binding first shipped with LWJGL 3.3.1, which
Minecraft 1.19 - 1.20.1 use. 1.18.2 and older ship LWJGL 3.2.x, and a newer LWJGL cannot be loaded
next to the game's own (the natives and Java classes must match). Older versions would need an OpenXR
binding of our own (JNI or Panama) and are not planned now; the 1.x rows below stay as history.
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
- Item-specific grips (bows, maps, crossbows) and use animations are not done yet; every item
  uses its model's ordinary in-hand look (see the feature set).
- Fabulous graphics is switched to Fancy in VR; glowing outlines and post effects are skipped.
- F7 is a fixed key; a rebindable key mapping needs each loader's key registration.
- NeoForge dev runs (`runClient`) fail when the project path contains `!`
  (`D:\!CodingD\...`). A `subst` drive no longer helps (Gradle resolves it back to the real
  path); run them from a git worktree in a folder without `!`, with muted `run/options.txt` copied in.
- NeoForge development runs wrap the game's textures in usage checks (`ValidationGpuTexture`);
  ResinVR looks inside such wrappers for the GL texture (`McCompat.glId`). 2026-12-06: the comfort
  pass, held items, shield gesture and haptics pass the smoke test on NeoForge 1.21.1, 1.21.4,
  1.21.5, 1.21.8, 1.21.10 and 1.21.11, and on Fabric 1.21.1 to 26.3.

### Phase 2 - widen the range of versions
Progress:
- [x] Shared `mc/common` with the build-time preprocessor (`buildSrc`, unit tested).
- [x] Fabric and NeoForge 1.21.4 (era M6): smoke test passes on both.
- [x] Quilt: the Fabric jar loads and passes the smoke test on Quilt Loader 0.30.2
      (`-Presinvr.quilt`; 1.21.1).
- [x] Minecraft 26.3 (era M8, newest release) on Fabric: smoke test passes (stereo world, HUD
      panel, controllers with depth against the world, laser, inventory panel).
- [x] NeoForge 26.1 - 26.4: smoke test passes on each (dev runs from a path without `!`). NeoForge
      26.1 - 26.3 show a warning screen for the deprecated `logoFile`; the mods.toml uses `iconFile`.
- [x] Fabric 1.21.5, 1.21.6 - 1.21.8 (built on 1.21.8), 1.21.9 - 1.21.10 (built on 1.21.10),
      1.21.11, 26.1 - 26.1.2 and 26.2: smoke test passes on each. 1.21.1, 1.21.4, 26.3 re-tested.
- [x] NeoForge 1.21.5 (21.5.101), 1.21.8 (21.8.57), 1.21.10 (21.10.64), 1.21.11 (21.11.48):
      smoke test passes on each (dev runs from a `subst` drive).
- [x] Forge 1.19.2 - 26.4 with Architectury Loom (1.13 for 1.x, loom-no-remap for 26.x; ForgeGradle's
      first setup kept timing out). Forge 26.4 passes in its dev run. Architectury's Forge dev runtime
      does not start on Forge 52 (1.21.1) and NeoForge 20.2, so those and every Forge 1.19 - 1.20 jar
      were tested as built (SRG-named) jars in normal installs made with the official installer.
- [x] Each jar widened to every version it runs on, each version tested once (`-Presinvr.mc.*`).
- [x] Eras M4 and M3 down to 1.19 (see the table below). 1.19.3 differs from 1.19.4 in items in hand
      (`ItemTransforms.TransformType`), the vignette and when toasts are drawn; 1.19 - 1.19.2 have
      Minecraft's own maths classes, so the jar brings JOML and converts where it meets the game.
- [x] Camera before 1.21: the camera's rotation turns +Z (not -Z) to the view direction, so the eye
      orientation gets a half turn about its up axis there. The smoke test compares the camera's
      rotation with vanilla's own for the same angles (1.0000 on 1.19 - 1.21.1).

Loader quirks found on the way:
- Forge's Mixin refuses `@Inject` at a call inside a constructor (use `@WrapOperation`), and Forge 45 -
  50 only know compatibility levels up to JAVA_17 (`resinvrMc { javaLevel = 17 }`).
- Forge creates the window itself (`ImmediateWindowHandler` on 1.21.x, `createWindowStatic` from 26.3).
- NeoForge 20.4 and older: `META-INF/mods.toml`, no `dist` on `@Mod`, and their own `pack.mcmeta`
  (without it NeoForge 20.2 stops on its loading-error screen); NeoForge 20.2 wants `mandatory = true`.
- ModDevGradle starts at NeoForge 20.6; the NeoForge 20.2/20.4 layers build with Architectury Loom.
- Fabric version ranges: `~1.x.y` reaches the next minor version; the jars name exact ranges.

| Minecraft | Fabric | NeoForge | Forge |
|-----------|--------|----------|-------|
| 26.4 | dev run | dev run | dev run |
| 26.3, 26.2, 26.1 | dev run | dev run | built, mixins checked against the patched jar |
| 1.21.11, 1.21.9 - 1.21.10, 1.21.6 - 1.21.8, 1.21.5 | dev run | dev run | built, mixins checked |
| 1.21.4 (+ 1.21.2, 1.21.3) | dev run on each | dev run (1.21.3 also) | built, mixins checked |
| 1.21 - 1.21.1 | dev run | dev run | Forge 52 install |
| 1.20.5 - 1.20.6 | dev run on each | dev run | Forge 50 install |
| 1.20.3 - 1.20.4 | dev run on each | dev run, NeoForge 20.4 install | dev run, Forge 49 install |
| 1.20.2 | dev run | NeoForge 20.2 install | Forge 48 install |
| 1.20 - 1.20.1 | dev run on each, Quilt | (Forge jar) | Forge 47 install |
| 1.19.4, 1.19.3 | dev run | - | Forge 45 / 44 install |
| 1.19 - 1.19.2 | dev run on each | - | Forge 43 install (1.19.2) |

Not covered: Forge 1.19, 1.19.1, 1.20.3, 1.21.2, 1.21.3 (short-lived Forge builds), NeoForge 20.3.

Steps:
1. NeoForge and Forge for 1.21.1, Quilt check.
2. Eras M6, M7, M8 (1.21.2 up to the newest 26.x) for Fabric and NeoForge; Forge where it exists.
3. Eras M4, M3 (1.17 - 1.20.4), then M2, M1 (1.13 - 1.16.5) for Fabric and Forge.
4. Build matrix: one line per (loader, version range) in `versions.json`, one jar each,
   named `ResinVR-<version>-<loader>-<mc range>.jar`.
5. Gameplay depth while widening: room-scale walking (moving in the room moves the player),
   hand-held item rendering at the grip pose, bow aiming from both hands, swimming/climbing by
   arm motion, teleport movement option, seated mode, comfort vignette, height calibration,
   VR settings screen, rebindable controls, keyboard in VR.

### Feature set (user request 2026-12-06: "same as vivecraft hand playerskin all feature")
The goal is the full VR experience players know from other VR mods. Each feature is rebuilt from
how it behaves in game and from Minecraft's own code. No other mod's code is opened (see Ground
rules). The shared parts live in `core` (pure math and logic, unit tested), and only the drawing
and the game hooks live in `mc/common`.

Body and hands
- [x] First-person hands and forearms drawn from the player's own skin (slim and wide models,
      sleeve layers), following each controller. `hands=controllers` in `resinvr.properties`
      gives the old box look. The arm shape and UVs are in `core/body/SkinArm` (unit tested);
      the game side only fetches the skin texture (`McCompat.playerSkin`) and draws it.
- [ ] Reverse hands for left-handed players (main hand on the left controller).
- [ ] Arms turn see-through while sneaking, so they don't block the view of edges.
- [x] Held items in the hand that holds them: main hand and offhand (following the player's main
      arm setting). Minecraft places an item in a character's hand in the arm's model space, and
      each item model's "third person" display settings are made for that space; `core/body/HeldItem`
      maps that space onto the drawn arm, so tools, blocks, flat items and special models (shield)
      all sit in the fist as their models expect. Items are drawn by the game's own item renderer
      in place of the first-person hands, with the eye's projection and depth against the world.
- [ ] Item-specific grips and animations: bow and crossbow aiming, maps held up to read, trident
      and spyglass, eating and drinking, swing and block-break animations.
- [ ] Tune the wrist angle on a headset. The arm frame comes from the grip pose: the forearm
      leaves the fist along grip +Y and held tools point along grip -Z. The desktop preview's grip
      is its aim pose turned up 90 degrees, so the arm points where the laser points.
- [ ] Optional full-body look: an estimated torso and legs from head and hand poses
      (inverse kinematics), mirror-correct in third person and in the mirror view.

Interaction (room scale)
- [ ] Swing to hit: hand speed and the hand's path decide entity hits and block breaking.
      Swing mining in survival only (creative keeps the trigger), as an option.
- [x] Block with a shield by holding it up, with no button (`core/body/ShieldGesture`): the shield
      hand in front of the body, at chest height or above, with the shield's face turned forward.
      Separate raise and lower limits keep it from flickering. The shield is raised through its own
      hand, so the gesture never uses the other hand's item (a block, food), works with the shield
      in either hand, and leaves the controller's use button as it was. `shieldGesture=false` turns
      it off. Limits to tune on a headset.
- [x] Shield haptics: a light tap when the shield comes up and a firm pulse in the shield hand
      when it stops a hit, also when the shield was raised with the button. A stopped hit is told
      by the shield's block sound at the player (sent by every version, as an entity event before
      1.21.5 and as a sound after), so it needs nothing on the server.
- [ ] Two-handed bow: draw by pulling the string hand back from the bow hand, aim along the arrow.
- [ ] Eat and drink by bringing food to the mouth. Use items by touching them to blocks
      (buttons, levers, doors, note blocks).
- [ ] Climbing ladders and vines by grabbing. Swimming by arm strokes. Rowing boats with the arms.
- [ ] Real crouch and jump (head height) with calibration of the player's height.
- [ ] Backpack: reach over a shoulder to swap items. Touch the hotbar on the wrist or hip.
- [ ] Haptics on hits, block breaks, bow draw and damage. The output is in place: an OpenXR
      vibration action on every controller profile, `VrSession.vibrate`, and `haptics=0..1` in
      `resinvr.properties` for strength (0 turns it off); the desktop preview logs each pulse.

Movement and comfort
- [ ] Smooth movement along the head or the controller, teleport with an arc (only when the
      server allows it or in single player), snap and smooth turning, seated mode.
      Run-in-place as a third way to walk.
- [x] Comfort vignette (`core/comfort/ComfortVignette`): the view narrows to a soft-edged circle
      while the game moves the player without their body moving: stick walking, smooth turning,
      falling, riding, knockback. It closes in about 0.1 s, opens in about 0.3 s, ignores
      teleports and snap turns, and `comfortVignette=0..1` sets how far it closes (0 turns it off).
- [x] Seated play and height: recentering (Y) makes the current head height the player's eye
      height, so seated and standing players both see from the player's eyes.
- [ ] Red tint on damage, adjustable world scale in game, a seated mode that keeps real crouching
      for standing players only.
- [ ] Options: movement inertia, simulate falling when stepping off an edge in room scale, walk up
      full blocks, auto-sprint when the stick is pushed far.
- [ ] Elytra: steer with head or hands.

Frame pacing and comfort guards
- [x] No game frame cap while a headset paces frames: menus at 60 FPS, a low max FPS setting, and
      the 30/10 FPS limits for a minimized window or no keyboard and mouse input (from 1.21.2,
      and controllers don't count as input) would all leave the headset showing old frames.
- [x] No pause when the game window loses focus while a headset is in use (the player is not
      looking at the monitor). Put back when VR stops.
- [x] Distortion effects (nausea and portal warping) at 0 in VR: the game then shows its plain
      green overlay instead of warping the view. Put back when VR stops. View bobbing and the hurt
      shake were already off in VR.
- [ ] Render scale setting, so a slow PC lowers the resolution instead of missing frames.
- [ ] Judge on a headset: vignette strength, text size of menus and the HUD at the panel
      distances, frame timing over Link and standalone, and comfort with people new to VR.

Menus and tools
- [ ] Radial quick menu with custom quick commands, VR keyboard for chat and signs (pressed with
      the hands or aimed with the laser), GUI panel that can be grabbed and moved.
- [x] HUD follows lazily (`core/comfort/LazyFollow`): it stays still while the player looks around
      within 30 degrees and swings smoothly back in front when they turn, and it turns with snap
      and smooth turns. Content fixed to the head is tiring and breaks the sense of being there.
- [x] Menus open a little below the gaze and never more than 15 degrees up (looking up strains the
      neck more than looking down, and pointing low tires the arms less).
- [ ] HUD placement options: low in front (today), on the back of a hand, on the wrist.
- [ ] Settings screen in game for every option in `resinvr.properties`.
- [ ] Menu world: a small scene behind the title screen instead of a flat panel.
- [ ] Camera tool for screenshots from the hand, and a third-person spectator view on the monitor.

Multiplayer (needs ResinVR on the server too, phase 4)
- [ ] Other players see VR players' head, hands, held items and skin arms.
- [ ] Hand-based reach, bow and trident aim, and swing hits checked by the server.
- [ ] Shields block from the way the shield faces, not the way the head looks (vanilla servers
      use the look direction).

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

### Standalone Meta Quest (built ahead of phase 2)
The user's bar for "ready" is: it works on their Quest 2. Until then the old ResinVR stays on GitHub and
in the launcher, and nothing of this rewrite is pushed.

The Resin Launcher Quest app (launcher branch `quest`) runs Java Minecraft on the headset itself; its
hand-over is `quest-handover.md` in the side-session notes. What is done (in `runtime-openxr`,
`AndroidXr`), all from the OpenXR specification:

- [x] **Detection:** `os.version` starting with `Android-` (`VrSession.isStandaloneHeadset`). There the
      desktop preview never starts; without a headset the game plays without VR.
- [x] **`-Dresinvr.provider=<name>`** limits VR to that backend (the Quest app passes `openxr`).
- [x] **Loader:** a loader named by `-Dorg.lwjgl.openxr.libname` (the app's `libopenxr_loader.so`) wins;
      on Android the bundled desktop loader is never extracted. `xrInitializeLoaderKHR` with
      `XrLoaderInitInfoAndroidKHR` runs first, after attaching the render thread to the Android VM.
- [x] **Instance:** `XR_KHR_opengl_es_enable` plus `XR_KHR_android_create_instance`
      (`XrInstanceCreateInfoAndroidKHR`).
- [x] **Session:** `xrGetOpenGLESGraphicsRequirementsKHR`, then `XrGraphicsBindingOpenGLESAndroidKHR` with
      the current EGL display, context and the context's config (read from `libEGL.so` directly).
      Swapchain images are enumerated as `XrSwapchainImageOpenGLESKHR`.
- [x] **Colors:** sRGB encoding is switched off for the copy into the swapchain (GLES encodes by default).
- [x] **Android VM and activity:** read from the environment (`RESIN_DALVIK_VM`, `RESIN_DALVIK_ACTIVITY`,
      hex), which the Quest app sets before the game starts. ResinVR needs no native code of its own and
      no change to the launcher's `libvloader.so`.
- [x] **Release files:** `build/quest/ResinVR-<loader>-<mc>-<version>-quest.jar`, a renamed copy of the
      normal jar (the launcher installs only `*-quest.jar` on a Quest, and never on a PC).
- [x] Desktop check: with `-Dos.version=Android-test` the Android path runs, stops at the missing VM
      handle with a clear message, and the game carries on without VR.

Still open, needs the Quest 2:
- [ ] MobileGlues (desktop GL on GLES) must accept the runtime's swapchain texture names in
      `glFramebufferTexture2D`. If the headset shows black, this is the first suspect; the fix would be
      to do the copy with real GLES calls from `libGLESv3.so`.
- [ ] `glDisable(GL_FRAMEBUFFER_SRGB)` needs `EXT_sRGB_write_control` (Adreno has it); without it colors
      look washed out.
- [ ] Controls with Touch controllers, comfort on a 72-90 Hz standalone GPU (eye size, render distance).
- [ ] Which Minecraft versions the Quest app plays well; 1.21.1 is the only target so far.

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
