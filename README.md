# ResinVR

Play Minecraft Java Edition in virtual reality. ResinVR is written from scratch by Puirkle and
licensed under the GNU Affero General Public License v3.0 only (AGPL-3.0-only).

- Mod id `resinvr`. Client side only by default; install it on the server too for the full feature set.
- Runtime: OpenXR (SteamVR, Oculus/Meta, Windows Mixed Reality, Monado, WiVRn, ...).
- No headset? `-Dresinvr.preview=true` opens the desktop preview: the same VR renderer with a
  simulated head moved by the mouse and both eyes side by side.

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

## Launcher

The ResinCraft launcher passes `-Dresinvr.start=true|false` in VR mode; ResinVR honors it.

## Building

```
./gradlew build
```

Needs JDK 25 for Gradle (picked up from the daemon toolchain file) and JDK 21 for Minecraft 1.21.x.
Jars land in `mc/<version>/<loader>/build/libs/`.

## Status

Phase 1: Minecraft 1.21 / 1.21.1 on Fabric (and Quilt) and NeoForge.
Stereo rendering, head tracking, controller movement, turning, buttons and pointing, menus and the
HUD as panels in the world. Tested with the desktop preview; not yet on a headset.

![Desktop preview in a 1.21.1 world](docs/screenshots/fabric-1.21.1-2-turned.png)

## License

Copyright (C) 2026 Puirkle

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU Affero General Public License as published by the Free Software Foundation, version 3.
See [LICENSE](LICENSE).
