# ResinVR

Play Minecraft Java Edition in virtual reality. ResinVR is written from scratch by Puirkle and
licensed under the GNU Affero General Public License v3.0 only (AGPL-3.0-only).

- Mod id `resinvr`. Client side only by default; install it on the server too for the full feature set.
- Runtime: OpenXR (SteamVR, Oculus/Meta, Windows Mixed Reality, Monado, WiVRn, ...).
- No headset? `-Dresinvr.preview=true` opens the desktop preview: the same VR renderer with a
  simulated head moved by the mouse and both eyes side by side.

- Versions (2.1.0): Fabric and Quilt 1.19 - 26.4, Forge 1.19.2 - 26.4, NeoForge 1.20.2 - 26.4. One jar
  per range, named after every Minecraft version it covers. Tested with the desktop preview; not yet on
  a real headset. 1.19 is the floor: older Minecraft ships LWJGL 3.2, which has no OpenXR binding.
- Resin VR 1.x, the earlier build based on Vivecraft (Forge, Minecraft 1.18.2 - 1.20.x), now lives at
  [ResinCoreAI/ResinVR-Vivecraft](https://github.com/ResinCoreAI/ResinVR-Vivecraft). This repository
  shares no code with it.

See [PLAN.md](PLAN.md) for the design and the road to every version and loader.

## Controls (default)

| Control | Action |
|---------|--------|
| Left stick | Walk |
| Left stick click | Sprint |
| Right stick left/right | Turn (30 degree snap, or smooth) |
| Right stick up/down | Previous / next hotbar slot |
| Right trigger | Attack, break |
| Left trigger, right grip | Use, place |
| A / B | Jump / sneak |
| X / Y | Inventory / recenter |
| Menu | Pause |
| F7 (keyboard) | Toggle VR |

Settings live in `config/resinvr.properties`.

Comfort: snap turning is the default (`smoothTurn=true` for smooth), the view narrows while the game
moves you (`comfortVignette`, 0 to 1), the HUD stays put until you turn, and the game's frame caps,
pause on lost focus and screen-warp effects are off while you play in a headset.

## Vivecraft add-ons

ResinVR answers to Vivecraft's mod id (`provides` on Fabric/Quilt, a second `vivecraft` mod entry on
NeoForge) and ships Vivecraft's public mod API (`org.vivecraft.api`, Vivecraft 1.3+), backed by
ResinVR's own head and controller tracking. Add-ons written against that API load and run with
ResinVR. What ResinVR can't do yet (other players' poses, the VR keyboard, body trackers) answers
safely and writes one line to the log. Add-ons that reach into Vivecraft's internal classes still
need Vivecraft for those parts; the log says so. Details: [docs/vivecraft-compat.md](docs/vivecraft-compat.md).
Real Vivecraft and ResinVR can't be installed together.

## Launcher

The ResinCraft launcher passes `-Dresinvr.start=true|false` in VR mode; ResinVR honors it.

## Building

```
./gradlew build
```

Needs JDK 25 for Gradle (picked up from the daemon toolchain file) and for Minecraft 26.x, JDK 21 for
Minecraft 1.20.5 - 1.21.x and JDK 17 for 1.19 - 1.20.4.
Jars land in `mc/<version>/<loader>/build/libs/`, Quest copies (`*-quest.jar`) in `build/quest/`.

- `-Presinvr.noForge` leaves out the Forge layers (their first setup downloads a lot from Forge's server).
- `-Presinvr.targets=1.20.4-neoforge,26.4` configures only the layers whose `<version>-<loader>` starts
  with one of these (much faster than all of them).
- `-Presinvr.mc.<layer version>=<other version>` builds and runs a Fabric layer against another version
  of its range (each version of a jar's range is tested this way).
- `-Presinvr.quilt` runs a Fabric layer on Quilt's loader.
- The Minecraft code lives once in `mc/common`; `//#if MC >= 1.21.2` lines pick per version, and
  `mc/common/renames.txt` lists classes that moved (see PLAN.md).

## Status

Fabric (and Quilt): Minecraft 1.19 - 1.19.2, 1.19.3, 1.19.4, 1.20 - 1.20.1, 1.20.2, 1.20.3 - 1.20.4,
1.20.5 - 1.20.6, 1.21 - 1.21.1, 1.21.2 - 1.21.4, 1.21.5, 1.21.6 - 1.21.8, 1.21.9 - 1.21.10, 1.21.11, 26.1,
26.2, 26.3 and 26.4 (the newest release). Forge: 1.19.2, 1.19.3, 1.19.4, 1.20.1, 1.20.2, 1.20.4, 1.20.6,
1.21 - 1.21.1, 1.21.4, 1.21.5, 1.21.6 - 1.21.8, 1.21.9 - 1.21.10, 1.21.11 and 26.1 - 26.4. NeoForge:
1.20.2, 1.20.4, 1.20.6, 1.21 - 1.21.1, 1.21.3 - 1.21.4, 1.21.5, 1.21.6 - 1.21.8, 1.21.9 - 1.21.10, 1.21.11
and 26.1 - 26.4. PLAN.md lists how each one was tested. Meta Quest (standalone) through the
Resin Launcher Quest app. On 26.x VR needs the OpenGL renderer (chosen automatically when VR is on).
Stereo rendering, head tracking, controller movement, turning, buttons and pointing, menus and the
HUD as panels in the world, and first-person arms in the player's own skin (wide or slim, with sleeves)
that follow the controllers, holding the items in the main hand and offhand. Hold a shield up in
front of you to block; no button needed. The controller taps when the shield comes up and kicks when it
stops a hit. Tested with the desktop preview; not yet on a headset.

![Desktop preview in a 1.21.1 world](docs/screenshots/fabric-1.21.1-2-turned.png)

![Skin arms at the controllers in a 1.21.8 world](docs/screenshots/fabric-1.21.8-2-arms.png)

![A sword in the main hand and a shield in the offhand in a 1.21.4 world](docs/screenshots/fabric-1.21.4-held-items.png)

![A shield held up to block in a 26.3 world](docs/screenshots/fabric-26.3-shield-raised.png)

![Desktop preview in a 1.21.8 world with the inventory open](docs/screenshots/fabric-1.21.8-3-inventory.png)

![Desktop preview in a 26.3 world](docs/screenshots/fabric-26.3-1-world.png)

## License

Copyright (C) 2026 Puirkle

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU Affero General Public License as published by the Free Software Foundation, version 3.
See [LICENSE](LICENSE).
