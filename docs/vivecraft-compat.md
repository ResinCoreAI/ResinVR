# Vivecraft add-on support in Resin VR 2

Status: design approved by the user on 2026-12-11 and built on branch `vivecraft-compat`.

Code:
- `mc/common/src/main/java/org/vivecraft/api/**`: the API types.
- `mc/common/src/main/java/ai/resincore/resinvr/mc/vivecraft/`: the bridge to Resin VR.
- `core/.../body/MotionHistory.java`: the pose-history maths.

## Clean-room sources

Only public documentation was used. No Vivecraft source, jar or decompiled code was opened.

- Javadoc: https://vivecraft.github.io/javadoc/ (all 18 types, every member)
- Wiki: https://github.com/Vivecraft/VivecraftMod/wiki/Mod-API, plus the VRAPI, VRClientAPI, VRRenderingAPI and VRServerAPI sub-pages
- Modrinth's public API, for which add-ons list `vivecraft` as required.
- Later on, the errors add-ons print at runtime. They are used as black boxes and never read.

## 1. The API that add-ons call

Vivecraft has had a public "Mod API" since Vivecraft 1.3.0. There is no separate API jar: add-ons compile against the whole Vivecraft mod and list mod id `vivecraft` as required.

| Package | Types (methods) |
|---|---|
| `org.vivecraft.api` | `VRAPI`: `instance()`, `isVRPlayer(Player)`, `getVRPose(Player)`, `getHistoricalVRPoses(Player)` |
| `org.vivecraft.api.client` | `VRClientAPI`: `instance()`, `addClientRegistrationHandler(Consumer<VivecraftClientRegistrationEvent>)`, `isVRInitialized()`, `isVRActive()`, `getLatestRoomPose()`, `getPostTickRoomPose()`, `getPreTickWorldPose()`, `getPostTickWorldPose()`, `getWorldRenderPose()`, `getHistoricalVRPoses()`, `triggerHapticPulse(VRBodyPart, float[, float, float, float])`, `isSeated()`, `isLeftHanded()`, `getFBTMode()`, `getWorldScale()`, `openKeyboard(OpenKeyboardContext)`, `closeKeyboard(CloseKeyboardContext)` |
| | `VRRenderingAPI`: `instance()`, `isVanillaRenderPass()`, `getCurrentRenderPass()`, `isFirstRenderPass()`, `getRenderPassMatrix(RenderPass)`, `getHandRenderPos(InteractionHand)`, `setupRenderingAtHand(InteractionHand, PoseStack \| Matrix4f)` |
| | `Tracker` (+ `Tracker.ProcessType` PER_FRAME / PER_TICK), `ItemInUseTracker`, `InteractModule`, `HeldInteractModule`: interfaces that add-ons implement and register |
| `org.vivecraft.api.client.event` | `VivecraftClientRegistrationEvent`: `registerTrackers(Tracker...)`, `registerInteractModules(InteractModule...)` |
| `org.vivecraft.api.client.data` | enums `RenderPass` (LEFT, RIGHT, CENTER, THIRD, GUI, SCOPER, SCOPEL, CAMERA, MIRROR, VANILLA + 3 static helpers), `OpenKeyboardContext`, `CloseKeyboardContext` |
| `org.vivecraft.api.data` | `VRPose`, `VRPoseHistory` (200 ticks; `netMovement`, `averageVelocity`, `averageSpeed`, `averagePosition`, with and without `playerPositionRelative`), `VRBodyPartData` (`getPos`, `getDir`, `getPitch`, `getYaw`, `getRoll`, `getRotation`), enums `VRBodyPart` (10 parts + helpers), `FBTMode` |
| `org.vivecraft.api.server` | `VRServerAPI`: `instance()`, `sendHapticPulse(ServerPlayer, VRBodyPart, float[, float, float, float])` |

Signatures use Mojang names (`Player`, `Vec3`, `InteractionHand`, `PoseStack`, `ResourceLocation`) and JOML (`Matrix4f`, `Quaternionfc`). Resin VR's shared code is already Mojang-named, and Loom remaps it to intermediary on Fabric, so add-on jars link against it unchanged.

**Real add-ons that require `vivecraft` on Fabric 1.21.1 (Modrinth):**
- VR Swing Sprint (vss 1.1.3)
- VR Throwing Extensions (vte 1.4.2)
- VR Jester API
- CC: VR
- Quest: Rebound
- InteractiveMC
- Vivecraft Boots/Claws Disabler

Which of these use only the public API is not known until they run (see §4).

## 2. Loaders and versions

All of Resin VR 2's targets get the layer, from the shared `mc/common` code:

| Loader | Minecraft | Tested in this change |
|---|---|---|
| Fabric / Quilt | 1.21 – 26.3 | Fabric 1.21.1 with a real add-on; the rest build and smoke-test only |
| NeoForge | 1.21 – 1.21.11 | build plus a dev-run smoke test (via `subst Q:`) |
| NeoForge | 26.x | builds only (its dev runs already fail inside FML, as before) |

`setupRenderingAtHand(…, Matrix4f)` is documented for Minecraft 1.20.5 and later, so all Resin VR targets have it. Where Minecraft renamed a type (`ResourceLocation` became `Identifier` in 1.21.11), the layer uses the existing `renames.txt` preprocessor. That matches what an add-on built for that version expects.

## 3. How Resin VR 2 answers to `vivecraft`

- **Fabric / Quilt:** add `"provides": ["vivecraft"]` to `fabric.mod.json`. Fabric gives a provided id the providing mod's version, so `vivecraft` will appear as 2.x.
  - An add-on that asks for `vivecraft >=1.3.0`, or any version, loads.
  - An add-on that pins an exact Vivecraft version (for example `1.21.1-1.3.x`) would still be refused. The dev run will show the exact range. If real add-ons pin versions, the fix is a version string for the provided id that meets their range.
  - Quilt reads the same field.
- **NeoForge:** `neoforge.mods.toml` has no `provides`. The equivalent is a second `[[mods]]` entry, `modId="vivecraft"`, in the same jar, with a tiny `@Mod("vivecraft")` class (`VivecraftApiMod`).
  - That entry has its own version string, `<Minecraft>-1.3.99-resinvr` (for example `1.21.1-1.3.99-resinvr`). This copies the `<Minecraft>-<Vivecraft>` numbering in Vivecraft's public Modrinth file names, so ranges written for Vivecraft 1.3 pass.
  - The display name will read "Vivecraft API (provided by Resin VR)", so the mod list is honest.
- **Both loaders:** real Vivecraft and Resin VR 2 can't be installed together (duplicate mod id). That is correct, since only one VR mod can run, and the launcher already keeps just one switched on.

## 4. Behaviour

**Backed by Resin VR's own state:**

| API | Resin VR source |
|---|---|
| `isVRInitialized` / `isVRActive` | `VrSession.isActive()`. The desktop preview counts as active, so add-ons can be tried without a headset. |
| Poses: HEAD, MAIN_HAND, OFF_HAND | Head pose and controller aim poses. Room poses come from tracking space, world poses are world-relative plus the eye position. A pose is captured before tick, after tick, and per frame for `getWorldRenderPose`. |
| `VRPoseHistory` | New 200-tick ring buffer for the local player, with the averages the javadoc describes |
| `getFBTMode` | Always `ARMS_ONLY`: Resin VR has no full-body trackers. Other body parts return `null`, which the javadoc allows. |
| `triggerHapticPulse` | `VrSession.vibrate`, so it respects Resin VR's haptics strength. Frequency and delay are approximated (OpenXR takes a frequency; delay goes through a short scheduler). |
| `isSeated` / `isLeftHanded` | `false` / Minecraft's main-arm option. Resin VR has no seated or left-handed mode yet. |
| `getWorldScale` | `VrConfig.worldScale` |
| Rendering: current pass, first pass, pass matrix | `StereoRenderer`: LEFT / RIGHT while drawing the eyes, GUI while the HUD is drawn into its panel during a VR frame, VANILLA outside VR |
| Rendering: hand position, `setupRenderingAtHand` | Controller poses relative to the camera |
| Trackers | Collected from `addClientRegistrationHandler`. PER_TICK runs in the client tick and PER_FRAME before rendering, only in VR, following the javadoc's idle → active / inactive contract. |
| `InteractModule` / `HeldInteractModule` | Hooked into Resin VR's "use" input per hand. Active modules are asked in priority order; the first `onPress` that returns true takes the press and gets a haptic tick. Hold ticks and release follow. |
| `ItemInUseTracker` | Keeps the use key held while any tracker says the item is in use |

**Not supported, logged instead:**

| API | Why |
|---|---|
| `VRAPI` for other players | Resin VR 2 has no network part yet. `isVRPlayer` is `false` and `getVRPose` is `null` for anyone but the local player. |
| `VRServerAPI.sendHapticPulse` | No network yet. It works in singleplayer, where the target is the local player; otherwise it is ignored. |
| `openKeyboard` / `closeKeyboard` | Resin VR has no VR keyboard. Both return `false`. |
| RenderPass CENTER / THIRD / SCOPER / SCOPEL / CAMERA / MIRROR | Resin VR has no such passes, so they are never reported |

**Unsupported calls:**
- They return the safe value the javadoc allows (`false`, `null`, or nothing happens) and log one WARN line per method, naming the calling class: `Resin VR: <caller> called VRClientAPI.openKeyboard, which Resin VR doesn't support yet; ignored`.
- They are never thrown back at the add-on.

**Outside the public API:** add-ons that reach into Vivecraft internals (`org.vivecraft.client_vr.*` and so on), mixin into Vivecraft classes, or talk on Vivecraft's network channel. Resin VR can't stand in for those without guessing at Vivecraft's code, which the clean room forbids.
- **What happens:** a missing internal class shows up as `NoClassDefFoundError: org/vivecraft/...`, and a mixin target is reported missing.
- **What Resin VR adds:** a crash-report section and a log line for these: "<mod> uses Vivecraft internals (org.vivecraft.X), not its public API; play it with Vivecraft".
- **What's left:** these add-ons still need Vivecraft, which the launcher can pick (see §6).

**Conventions the javadoc leaves open,** decided by Resin VR:
- **Angles:** `getYaw` and `getPitch` are Minecraft's entity angles in radians. Yaw 0 faces south (+Z) and grows clockwise; pitch is positive looking down.
- **Rotation and direction:** `getRotation` turns -Z into `getDir`, the same convention as Minecraft's camera.
- **Hand poses:** a hand's pose is the controller's pointing (aim) pose. `getHandRenderPos` and `setupRenderingAtHand` use the grip pose, where Resin VR draws the hand. `setupRenderingAtHand` works relative to the camera being drawn.
- **Interact control:** an `InteractModule`'s interact control is that hand's use control, the left trigger or the right grip. While a module holds a hand, that press doesn't also use the held item.

## 4b. What a real add-on did (probe, 2026-12-11)

Run: VR Swing Sprint 1.1.3 (Fabric 1.21.1), with only `provides: ["vivecraft"]` and no API yet. Watched as a black box: only the log was read.
- **The dependency passed:** Fabric accepted the provided `vivecraft` and loaded the add-on.
- **It uses the public API:** the game then stopped with `ClassNotFoundException: org.vivecraft.api.VRAPI`, from a mixin into `Player` that calls `VRAPI.instance()`.
- **It also touches one internal:** one of its mixins targets `org.vivecraft.client_vr.provider.MCVR`, a Vivecraft internal. Mixin skipped it with a warning ("@Mixin target … was not found"), not a crash. Whatever that mixin does in the add-on stays off with Resin VR.

## 5. Tests (2026-12-11)

All runs used the desktop preview: hidden window, master volume 0, `-Djava.awt.headless=true`. Nothing has been tested on a headset.

**Real add-ons, Fabric 1.21.1:** Fabric API 0.116.19, VR Swing Sprint 1.1.3 and VR Throwing Extensions 1.4.2. All three came from Modrinth, were checked against its sha512, and ran as black boxes.
- **Fabric Loader:** VR Throwing Extensions needs Fabric Loader 0.17.3 or newer, so this run used `-Presinvr.fabricLoader=0.17.3`.
- **They load:**
  - VR Swing Sprint logs "Registered SwingTracker with Vivecraft".
  - VR Throwing Extensions logs "Vivecraft detected! VR throwing enabled."
  - Resin VR runs their 4 trackers every tick and frame.
- **No errors from Resin VR:** no crash, no class-not-found error, and no "switched off" line. The rest of the smoke test passed: shield, vignette, screenshots.
- **One internal skipped:** the only Vivecraft-internal reference was VR Swing Sprint's mixin into `org.vivecraft.client_vr.provider.MCVR`. Mixin skipped it with a warning.

**API self-check:** `ApiSelfTest`, run by `-Dresinvr.test.autoplay`, uses only `org.vivecraft.api`.
- **Poses:** head yaw and pitch equal the player's yRot and xRot (0/0, then 60/24 after turning). Hands sit below and in front of the eyes, the main hand on the right. The history fills to 200 ticks, and `getHistoricalData(201)` throws.
- **Integrated server:** it sees the player as a VR player with the same head position.
- **Haptics:** pulses reach the preview runtime from the client and from the server API.
- **Unsupported calls:** `openKeyboard` logs its one "doesn't support yet" line.
- **Where it passes:**
  - Fabric 1.21.1, 1.21.11 (uses `Identifier`) and 26.3 (newest; `swing` changed there);
  - NeoForge 1.21.1, where FML lists `mod/resinvr,vivecraft` from the one jar.

**Unit tests:** `core` has `MotionHistoryTest`.

**Builds:** all 18 Fabric and NeoForge jars build. Forge 1.21.1 is still unbuilt, as before, and has no `vivecraft` entry yet.

## 6. Launcher (not edited here)

`src-tauri/src/game/vr.rs` in `rc-ui` (`ui-rework`), `wanted()`:
- **Today:** when Automatic is chosen and any mod that's on requires `vivecraft`, the instance plays with Vivecraft.
- **After this ships:** keep Resin VR when the Resin VR 2 release has a jar for that loader + Minecraft version whose metadata provides `vivecraft`. The launcher can read that from the jar's `fabric.mod.json` `provides` or the `[[mods]]` list, or simply check Resin VR ≥ the release that adds this layer.
- **Fall back to Vivecraft** only when:
  - the add-on's range rejects Resin VR's provided version, or
  - the last game log or crash report has Resin VR's "uses Vivecraft internals" line, or a `NoClassDefFoundError: org/vivecraft/` for a class outside `org.vivecraft.api`. The launcher remembers that per instance.
- **Other updates:**
  - `needing_line`'s Resin VR message changes from "it may not load" to "Resin VR provides the Vivecraft API".
  - `needing_vivecraft` already skips jars whose ids contain `resinvr`. It must keep treating Resin VR 2 as the provider, not as an add-on.
  - The test `mods_that_need_vivecraft` gets a case for a Resin VR 2 jar that provides `vivecraft`.
