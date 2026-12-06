# HTR Launcher Benchmark — 2026-12-05

## Status

The measurement run stopped before NEW benchmark measurements because the separate NEW game directory and NEW-profile setup could not be verified.

No FPS, 1% low, Java RAM, Java CPU, launcher RAM, launcher idle CPU, or three-run medians/min/max values exist. No values are estimated or invented.

## Real observations

### NEW launcher pre-launch verification

- Release executable: `C:\Users\Admin\TanLauncher\stellqrys\src-tauri\target\release\htr-launcher.exe`
- Observed release: `1.0.44`
- The NEW launcher automatically uses Java 21 for HTR 1.21.11.
- It selects:
  `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot\bin\java.exe`
- Source verification confirmed direct Fabric API installation in the launch path, independent of the Performance Pack:
  `0.141.6+1.21.11`
- No separate NEW benchmark game directory exists. `C:\Users\Admin\HTR-Benchmark` contains only `old-1.21.11`.
- The NEW launcher profile was observed still pointing to the OLD directory, so no NEW benchmark run was started.

### Bundled mods and client screen issues

- The OLD log reports `Unable to open Mod Menu's Mods screen: Mod Menu is not installed`.
- The HTR client title screen's Mods button cannot open its destination without Mod Menu; bundled mods are therefore not visible through that path.
- The OLD log contains invalid-font/invalid-resource-path warnings for the custom HTR font resources. These correspond to glyphs and missing text rendering reported in the game:
  - `tansclient:font/inter/InterVariable.ttf`
  - `tansclient:font/fraktur/UnifrakturMaguntia-Book.ttf`
- The OLD title/menu area was reported too high and was outside vanilla-height expectations. This was not benchmarked.

### Launcher updater

- The old launcher showed `HTR Launcher update` and offered `Later` and `Download and install`.
- The updater dialog was dismissed by the explicit `Later` action.
- It was dismissed again after cold restart.
- No update was downloaded or installed.

### OLD cold start

One cold-start window-ready measurement was recorded:

- Window became targetable approximately 996 ms after `startApp` was invoked.
- This is a process/window-ready timing, not a full UI-ready or gameplay timing.

The cold-start table was not completed with three runs.

### OLD Java/runtime setup

- The initial launch failed because the selected runtime was Java 17.
- The launcher was changed to:
  `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot\bin\java.exe`
- The first retry then reached Fabric verification.
- The launch log reported `tansclient 0.1.0+mc1.21.11` required Fabric API `0.140.0` or later.
- A compatible existing JAR was copied only into the isolated OLD benchmark directory:
  `C:\Users\Admin\HTR-Benchmark\old-1.21.11\mods\fabric-api-0.141.6+1.21.11.jar`

### OLD gameplay result

- The retry reached the Minecraft title menu.
- Minecraft title:
  `Minecraft* 1.21.11`
- Fabric Loader window:
  `Fabric Loader 0.20.1`
- The offline account `pqov` reached gameplay.

### World/setup blocker

A world named `htr-bench-1` was created through the test screen, but verification of Creative and Peaceful settings could not be completed reliably.

- Fixed world name: `htr-bench-1`
- `/gamemode creative` was rejected because cheats were off.
- `Escape` returned to the title menu during the attempt to open LAN controls.
- No safe, verified retry was attempted to delete or recreate the isolated world.
- The world was not changed in the real `.minecraft` directory.

Consequently, no OLD, NEW Performance Pack on, or NEW Performance Pack off in-game measurement is valid.

## Versions

| Item | Value |
|---|---|
| OLD launcher | 1.0.20, commit `ad3c5920650d00a6f3a5454ac1e0f6c646d25535` |
| NEW launcher | 1.0.44, commit `a54fe53387285c6136426bf7f0b815c678645f6d` |
| New launcher executable | `stellqrys\src-tauri\target\release\htr-launcher.exe` |
| Old launcher executable | `C:\Program Files\HTR Launcher\htr-launcher.exe` |
| Minecraft | 1.21.11 |
| Old isolated game directory | `C:\Users\Admin\HTR-Benchmark\old-1.21.11` |
| Branch | `measurements` |

## PC

| Item | Value |
|---|---|
| OS | Windows 11 Pro |
| CPU | AMD Ryzen 5 5600 |
| Logical CPUs | 12 |
| GPU | AMD RX 5700 XT |
| RAM | 31.93 GB |

No PresentMon or comparable external frame-time tool was found in the earlier setup checks.

## Why no measurements were completed

- The old 1.21.11 launch could not be confirmed as a stable game process.
- A relaunch of the old installed launcher was stopped at an unexpected updater dialog offering 1.0.44.
- Per the benchmark safety rules, no update action was taken and no further launch attempts were made.

## Measurements not completed

| Measurement | Status |
|---|---|
| OLD 3-run FPS average | Not measured |
| OLD 3-run FPS 1% lows | Not measured |
| NEW Performance Pack on 3-run average FPS | Not measured |
| NEW Performance Pack on 3-run 1% lows | Not measured |
| NEW Performance Pack off 3-run average FPS | Not measured |
| NEW Performance Pack off 3-run 1% lows | Not measured |
| Java RAM per version | Not measured |
| Launcher RAM per version | Not measured |
| Java CPU per version | Not measured |
| Launcher idle CPU, gradient on/off | Not measured |
| Cold start time, 3 runs per version | Not measured; one process/window-ready sample was 996 ms |

No raw measurement CSVs are present because no measurement sampler run produced benchmark data.

## Required user action

Before valid measurements can continue:

- Set up a verified brand-new `htr-bench-1` world as Creative and peaceful.
- Confirm the world is in the isolated OLD and NEW game directories, not the real `.minecraft` world directory.
- Use identical render distance, GUI scale, VSync, max FPS, fullscreen/window mode, and benchmark spot/direction for every run.
