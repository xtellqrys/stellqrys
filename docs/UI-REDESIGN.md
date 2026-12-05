# HTR Launcher UI Redesign

## Branch

Created from `fix-client-bugs` on `ui-redesign`.

## Completed in the first checkpoint

- Removed the launcher left sidebar and launch-log bar from the main shell.
- Removed the bottom launcher media player from the shell.
- Removed launcher media Rust commands, bridge state and `htr-core::media` module.
- Added a settings gear and a three-column top-bar grid.
- Removed the visible online/version pill and removed the visible search box while preserving Ctrl+K.
- Reworked Home with a selected-profile hero, Launch/settings controls and profile cards.
- Removed the Home "At a glance" section.
- Removed launcher media/player code and settings.
- Added profile tabs for Logs, Mods, Textures and Settings while keeping Overview.
- Added a runtime official-art loader with disk cache and theme-gradient fallback.
- Official source page: `https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-11`
- Usage status: the page is Mojang's official release page, but no explicit public reuse/license statement was found for reusing its artwork. The implementation therefore caches it as optional launcher presentation art and uses the gradient fallback; confirm Mojang/Minecraft usage terms before commercial redistribution.
- Removed the "shaders" tab from 1.21.11 profile details.
- Added launch cancellation stage checks and a Close action for launch errors.
- Preserved the HTR theme, gradient and purple/pink accent styling.
- Added a 1.21.11-only HTR main panel with back/forward/close controls, search, version footer and grouped left sections.
- Added 1.21.11 Mods filters for All, Favorites, Performance, Visuals, HUD, Utility, Quality of Life and Other, with an automatic responsive card grid.
- Updated the 1.21.11 per-mod options page to a full-width compact shared row layout.
- Added a 1.21.11 HUD Studio override with right-side Settings/Designer tabs, right-panel sections and a selected-element toolbar with hide, lock and delete actions.

## Verified

- Frontend production build passed after the first checkpoint.
- Rust compile passed for the redesign/cancellation changes.
- 1.21.11 keybind crash fix and tests passed earlier.
- Frontend build, ESLint and htr-core tests passed.
- Java common/1.21.11 builds and 26.2 compile/tests passed.
- Worker tests passed.
- Release bypass scan passed: 32 release/dist artifacts.
- Integrated Browser metrics passed at 900x600, 1280x720, 1920x1080, 2560x1440, 125% and 150% zoom with no horizontal overflow.

## Remaining

- Full profile tab content, including logs stays hidden, Mods/Textures/Settings details.
- Account menu Skins link and account menu cleanup.
- Update/active downloads top-bar behavior.

## Manual checklist

- Launcher top bar: no overlap or truncation at minimum, 1280x720, 1920x1080, 2560x1440 and 125%/150%.
- Home hero: profile name, subtitle, Launch and settings icon.
- Profile cards: selected highlight and create profile card.
- Profile tabs: only Overview, Logs, Mods, Textures, Settings.
- Cancel: works before download, during download/verify/start and after an error.
- Media: no player bar, settings entry or background media timer.
