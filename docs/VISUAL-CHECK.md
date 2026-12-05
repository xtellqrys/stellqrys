# Integrated-browser visual check

Checked with the VS Code Integrated Browser only. The live Worker, launcher access service,
and Minecraft game were not opened and no credentials were provided.

## Launcher setup

- Vite ran with the explicit development-only `HTR_DEV_SKIP_ACCESS=1`.
- Browser-only Tauri command mocks were used for visual states and are compile-time removed
  from production builds.
- Synthetic offline account, two Fabric versions, and local play-history data were written
  only to the browser test tab's local storage.
- Modrinth responses were intercepted in the browser with fake safe data or an intentional
  500 response for the error-state check.

## Sizes checked

Every primary/sidebar launcher page was inspected at:

- 900 x 600 (configured minimum Tauri window size)
- 1280 x 720
- 1920 x 1080
- 2560 x 1440
- CSS 125% and 150% zoom

Pages: Home, Versions, Browse, Stats, Installed Mods, Textures, Skins, News, Settings, and
About. Version cards, the selected-version side panel/details tabs, charts, launch controls,
empty states, top/sidebar navigation, and high-DPI text/card reflow were included.

No page-level horizontal scrolling, off-screen controls, or detected non-truncated label
clipping remained in the measured layouts. Browse's mocked 500 response showed its inline
error and Retry action without shifting the surrounding shell. A clean mocked run emitted
only the intentional development bypass warning.

## Reduced motion

The browser's `prefers-reduced-motion: reduce` mode was enabled. All animated background
orbs computed to paused/static with a 0.00001-second duration fallback. Navigation still
worked and pages had no overflow.

## Admin artifact

`tools/access-worker/admin-restyled.html` was opened as a local file with four fake devices.
The page was checked at:

- 1280 px width
- 400 px width
- 400 px at 125% and 150% zoom

At 400 px it reflows table rows into stacked cards. Counts, search, status filter, shortened
copy ID, badges, action states, Delete confirmation, and Revoke confirmation were exercised.
The hidden full-ID tooltip was removed from mobile layout to prevent internal horizontal
scroll; the machine-ID button retains the full value in its `title` and accessible label.
No live fetch, password prompt, or Worker login was used.

## Fixes made from visual inspection

- Added accessible names/tooltips to compact icon-only top navigation.
- Corrected About's license label from an unchosen MIT claim to `Not selected`.
- Made the development banner pointer-transparent.
- Converted Versions to a responsive card grid plus sticky Launch/View side panel.
- Connected side-panel Launch to the existing launch request flow.
- Constrained the mobile admin machine-ID tooltip to eliminate internal overflow.
- Paused update/access polling while hidden, unfocused, or blurred.
- Removed the unused `@tauri-apps/plugin-store` dependency.

## Not checked in a browser

Minecraft itself, Tauri window/tray/file-dialog/updater behavior, real access Worker status,
Discord IPC/button activation, actual network providers, and process performance cannot be
validated by a plain web browser.

In both Minecraft 1.21.11 and 26.2, manually verify at GUI scale Auto and x1–x4:

- Title, pause, root Options, world selection, and multiplayer.
- Module sidebar/filter chips/search, HTR theme editor, changelog, and credits.
- Every HUD module in normal and Designer modes.
- HUD scale/custom scale, lock position, reset, background, shadow, F3/tab/GUI/chat visibility.
- 30-second FPS benchmark and result persistence.
- Small window, fullscreen, ultrawide, and high-DPI clipping/overlap.
- Discord Rich Presence join button while Discord is and is not running.
