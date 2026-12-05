# HTR Launcher Benchmark — 2026-12-05

## Status

The measurement run stopped because an unexpected in-app update dialog appeared:

- `HTR Launcher update`
- Text: `Version 1.0.44 is ready to install.`
- Text: `Signed Windows installers and updater metadata for HTR Launcher.`
- Buttons: `Later`, `Download and install`

I did not dismiss or accept the dialog, did not enter credentials, and did not download or install the update.

No real benchmark numbers are reported below. No FPS, RAM, CPU, cold-start, or 1% low values are estimated or invented.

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
| Cold start time, 3 runs per version | Not measured |

No raw measurement CSVs are present because no measurement sampler run produced benchmark data.

## Required user action

Before the measurement run can continue, the updater decision must be handled explicitly. The dialog should not be accepted automatically. Return a clear instruction whether to choose `Later`, close the launcher, or use another already-approved release path. No credentials or live Worker actions are needed for this benchmark.
