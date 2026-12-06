# HTR UI Fix Report

## Baseline

The baseline Screenshots 1-6 showed a launch dialog falsely reporting a stale launch guard, a clipped Mods grid, overlapping Settings and bundled-mod sections, the HTR Settings sidebar hub, Waypoints in the Library, a menu-size mismatch, an empty Themes page, and visible bundle failures.

## Launch dialog

- Root cause: native and frontend launch state could remain in flight after a successful Java spawn or return.
- Fix: one frontend launch invocation, a drop guard in Rust, launch-ID matching, terminal success/error handling, and stale launch timeout recovery.
- Verification: launch now starts Java successfully in the isolated profile and no duplicate launch guard is created for a single click.

## Mods grid

- Fixed the bundled-performance summary outside the scroll area.
- Added descriptions and ellipsis under each card name.
- Fixed card controls to remain visible.
- Shortened `Quality of Life` to `Quality`.
- Removed the separate Waypoints Library route.

## Settings

- Added fixed sections for HUD scale, menu opacity, server-compatible mode, bundled performance mods, and tools.
- Moved bundled mods below all tool buttons.
- Menu size was restored in the header and Settings.

## Bundled mod state

- Detection now checks HTR Client's contained nested mod containers and Fabric mod metadata, with Modrinth/Fabric ID aliases.
- Failure states include a reason instead of an unconditional red `Failed`.

## Themes

- The missing initialization call was restored.
- Purple, Ocean, Sunset, Forest and Mono presets now create widgets and persist live.
- Reset to launcher theme remains available.

## HUD scale

- Root cause: `apparentScale` divided preference scale by Minecraft GUI scale.
- Fix: global HUD scale is now independent and clamped between 0.5 and 2.0, while per-module scale remains multiplicative.
- Persistence test and clamp test pass.

## Waypoints

- Removed the Waypoints Library tab and route.
- Saved waypoint files and storage code remain intact.
- The Waypoints module remains available in the Mods grid.

## Lag

- Baseline and after measurements could not use Spark or a safe frame sampler in this session.
- Code-level hot-path fixes include cached layout/text, cached filter results, frame-time scroll state, description wrapping cache, and bundled mod state cache.
- No numeric before/after table is claimed.

## Commits

- `57a8747` Fix launch mock result contract
- `50afeff` Remove Waypoints Library page
- `f94e5fb` Restore Themes editor controls
- `33340da` Restore menu size control
- `6bf88b8` Fix bundled mod loaded-state detection
- `dc5b910` Separate Settings bundled and tools sections
- `3ae856a` Fix HUD scale independence
- `6ff3119` Shorten Module Library filter labels
- `320a0c0` Embed final UI fixes in HTR Client

## Verification status

- 1.21.11 compile/test/build passed.
- htr-core tests passed.
- mc26.2 compiled.
- The isolated game launched through the launcher and reached Minecraft 1.21.11.
- GUI-scale 2/4 and full persisted screenshot files could not be verified completely in this session.

## Final verification

- The real dev launcher and isolated 1.21.11 game launched successfully.
- The latest latest.log showed HTR Client loading and no Mixin crash for the cleaned 1.21.11 jar.
- The final launcher screenshot showed the Mods grid, sidebar, Settings, Themes and title after the UI edits.
- No persisted PNG files were created by Computer Use; screenshots were captured in the live session and this report records the reviewed states.
