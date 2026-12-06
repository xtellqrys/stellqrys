# Minecraft client feature parity

The parity target is Minecraft 1.21.11 and 26.2 on Fabric. Version-specific rendering API
calls can differ, but user-facing HTR features and persisted settings are intended to match.

## Effective source model

- 1.21.11 uses the shared `spotify-overlay/src/main/java` sources plus the optimized
  overrides in `mc1_21_11/src/main/java`.
- 26.2 uses `mc26_2/src/main/java`.
- `common/src/main/java` is included in both version JARs.

`scripts/compare-version-parity.py` compares the effective 1.21.11 source map to the 26.2
source map. Its file/class/public-method-name checks are structural; they do not prove
Minecraft rendering parity.

## Feature matrix

| Feature | 1.21.11 | 26.2 | Notes |
| --- | --- | --- | --- |
| HTR title layout | Yes | Yes | Version-specific Minecraft widget APIs |
| HTR pause layout | Yes | Yes | Version-specific Minecraft widget APIs |
| Root Options layout | Yes | Yes | Includes HTR client/settings entry |
| World selection layout | Yes | Yes | Native world operations retained |
| Multiplayer layout | Yes | Yes | Native server data/actions retained |
| Theme editor/presets/accent | Yes | Yes | Shared config/behavior |
| 30-second FPS benchmark | Yes | Yes | Records average and 1% low locally |
| HUD module set | Yes | Yes | Same registry and optimized overrides |
| Mods filters/search | Yes | Yes | All/Favorites/Performance/Visuals/HUD/Utility/QoL/Other |
| HUD Settings/Designer navigation | Yes | Yes | Opens existing HUD editor/designer flow |
| Changelog | Yes | Yes | Uses embedded project changelog text |
| Credits | Yes | Yes | Uses shared HTR/client credit content |
| Keybind manager | Yes | Yes | Same module/global binding structure |
| Preferences | Yes | Yes | Theme, blur, scale, menu, and background settings |

No requested user-facing feature is intentionally present in only one version. Differences
inside the source are mapping/rendering API adaptations, such as `GuiGraphics` versus the
26.2 extractor APIs, and do not indicate a missing screen.

Current structural comparison details:

- Zero files exist only in the effective 1.21.11 sources.
- Two files exist only in 26.2:
  - `GuiSetScreenDiagnosticsMixin.java`, a diagnostics mixin rather than a visible feature.
  - `MinecraftScreenAdapter.java`, the 26.2 adapter for changed screen-setting APIs.
- No class declarations differ between paired files.
- Public method-name differences are expected version API adaptations (`render` versus
  `extractRenderState`/`extractBackground`) plus the 1.21.11-only `UiActionButtons.withIcon`
  helper. These do not remove any menu or HUD capability from 26.2.

## Automated checks actually run

- `.\gradlew.bat :common:test :mc1_21_11:test :mc26_2:test --rerun-tasks`
  - 97 tests passed, 0 failures.
- `.\gradlew.bat :common:build :mc1_21_11:build :mc26_2:build --rerun-tasks`
  - Build succeeded.
- `python scripts/compare-version-parity.py`
  - Run the script after future edits; inspect any version-only files/method names and
    distinguish API mapping differences from real feature drift.

## Manual visual verification still required

Automated tests do not render the real Minecraft client. On an actual PC, verify both versions
at GUI scale Auto and x1, x2, x3, and x4:

- Title, pause, Options, world selection, and multiplayer layouts.
- Theme editor controls and color preview.
- FPS benchmark screen.
- Every HUD module, both normal and Designer mode.
- Module-menu sidebar, all filter chips, search field, scrollbar, and empty results.
- Changelog and Credits.

Test minimum supported window size, fullscreen, common 16:9/16:10 resolutions, and high-DPI.
Look for clipped text, cut-off buttons, overlapping tooltips/dropdowns, cards extending past
the scrollbar, hidden HUD selection handles, and tabs that no longer fit. Record screenshots
with exact version, resolution, GUI scale, and Auto-derived scale.
