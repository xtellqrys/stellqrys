# Measuring launcher and game performance

The repository does not include measured before/after FPS, CPU, or RAM values. Run these
checks on the target PC and fill in the blank table below.

## Requirements

- Windows PowerShell 5.1 or newer.
- A repeatable Minecraft world, seed, render-distance setting, shader state, and graphics
  settings.
- The old `xtellqrys/HTR-Launcher` build available read-only as the comparison version.
- The new `xtellqrys/stellqrys` build installed separately or clearly renamed.
- Close unrelated games, browsers, updaters, and recording software.
- Reboot before each old/new test group where practical.

## Compare old and new builds

1. Use the same world copy, spawn position, orientation, time of day, biome, entity load,
   render distance, simulation distance, shader/resource packs, window size, GUI scale, Java
   runtime, and JVM arguments.
2. Put the old and new launchers in different folders and test one version at a time.
3. Start from the same saved spot. Do not move before the FPS benchmark begins.
4. Keep the launcher visible for an idle launcher test; hide/minimize it for the in-game run
   according to the chosen after-launch setting.
5. Record driver, Windows power mode, monitor refresh rate, and whether V-Sync is enabled.
6. Run the existing 30-second HTR FPS benchmark three times for each build. Record average
   FPS and 1% low from every run, then calculate their average separately.
7. Repeat the same memory/CPU measurement for the old and new build.

Do not compare results if the world or settings changed between builds.

## Process RAM and CPU

Open PowerShell in the repository root and run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\measure\Measure-HtrProcesses.ps1
```

The default run samples every 5 seconds for 5 minutes. Keep the game and launcher open before
starting the script. It writes a timestamped CSV and summary under
`tools\measure\results\`.

For focused runs:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\measure\Measure-HtrProcesses.ps1 `
  -DurationSeconds 180 `
  -IntervalSeconds 5
```

The CSV includes one row per observed Java/launcher process per sample, RSS working-set memory,
process CPU percentage normalized across logical processors, and total system RAM use.

### Idle launcher gradient comparison

Run two separate 5-minute samples with Minecraft closed:

1. Gradient animation on and reduced/low-power mode off.
2. Gradient animation off.

Use the same launcher page, window size, monitor, and other background applications. Leave
the window focused and visible for both runs. Do not use the launcher while sampling.

## Cold start

1. Close the launcher completely, including the tray process.
2. Wait 15 seconds.
3. Start a stopwatch.
4. Launch the installer result's executable.
5. Stop when the launcher reaches the usable Home screen after access authorization.
6. Repeat three times after a reboot or after clearing the Windows file cache consistently
   between old/new comparisons.

Use the signed release executable for the final comparison when available.

## Results

| Metric | Old run 1 | Old run 2 | Old run 3 | Old average | New run 1 | New run 2 | New run 3 | New average |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| In-game average FPS |  |  |  |  |  |  |  |  |
| In-game 1% low FPS |  |  |  |  |  |  |  |  |
| Total Java working-set average |  |  |  |  |  |  |  |  |
| Total Java working-set peak |  |  |  |  |  |  |  |  |
| Launcher working-set average (game open) |  |  |  |  |  |  |  |  |
| Launcher working-set peak (game open) |  |  |  |  |  |  |  |  |
| Launcher idle CPU, gradient on |  |  |  |  |  |  |  |  |
| Launcher idle CPU, gradient off |  |  |  |  |  |  |  |  |
| System RAM use average (game open) |  |  |  |  |  |  |  |  |
| Cold start time |  |  |  |  |  |  |  |  |

For Java processes, sum the per-process working-set average values for a run to obtain
`Total Java working-set average`. Preserve the raw CSV even if multiple Java helper processes
appear; do not discard launcher/bootstrap JVMs.

## GUI verification

The automated client tests do not prove that Minecraft renders without overlap. On both
1.21.11 and 26.2, inspect these screens at GUI scale Auto and x1, x2, x3, and x4:

- Title screen
- Pause screen
- Options screen
- World selection
- Multiplayer/server list
- HTR module menu and each requested filter
- Theme editor
- FPS benchmark screen
- HUD Designer and every HUD module
- Changelog and Credits

Check the smallest supported window and fullscreen/high-DPI. Confirm buttons, labels, tabs,
tooltips, text fields, profile dropdowns, option rows, and HUD overlays are not truncated or
overlapping. Record screenshots and the exact GUI scale/resolution for any issue.
