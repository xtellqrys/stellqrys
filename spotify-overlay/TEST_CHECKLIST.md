# HTR Client Phase 7 Test Checklist

## Automated verification

| Check | Result |
|---|---|
| Launcher ESLint (`npm run lint`) | PASS |
| Launcher TypeScript and production build (`npm run build`) | PASS |
| Rust formatting (`cargo fmt -- --check`) | PASS |
| Launcher native tests (`cargo test`) | PASS — 28 tests |
| Fabric tests and remapped build (`gradlew.bat test build`) | PASS — 36 tests |
| Module icon map, atlas dimensions, and bundled favorite star sprites | PASS |
| HTR module-library/options buttons: square solid purple fill, 1px border, hover-only color change, no glow/bevel, disabled-state suppression | PASS — focused state-color test and Fabric build |
| Keyboard-only focus rings and pointer input tracking through Minecraft screen hooks | PASS — mapped method check and Fabric build |
| Vanilla-neutral single-fill buttons and single-shape HTR settings panel | PASS — focused state-color test and Fabric build |
| Vanilla-screen gradient buttons, accent focus ring, contrast-aware labels, and HTR UI exclusion | PASS — focused contrast test and Fabric build |
| Native singleplayer/server lists with themed selection/hover, favorite marker, and launcher account notice | PASS — Fabric build; live interaction NOT RUN |
| Blur-once-per-frame guard | PASS — focused test and build; crash-report root cause confirmed |
| Embedded client-mod JAR | PASS — SHA-256 matches the Fabric build; media classes and mixin are packaged |
| Updated unsigned x64 review MSI (`HTR Launcher_1.0.15_x64_en-US.msi`) | PASS — generated locally with updater artifacts disabled; not installed or runtime-tested |
| Frame-time/GC profiling | SKIPPED — per user direction; client performance was reported as acceptable |

These are build, serialization, configuration, and packaging checks. They do **not** prove in-game rendering or runtime behavior.

## Screen and button verification

| Screen and controls | Build | Runtime |
|---|---|---|
| Title: high-resolution .gg/htrdx Fraktur wordmark only; grouped logo/button layout; flat square main buttons; compact player-skin account chip without dropdown; smaller round Mods/Settings/HTR Client shortcuts; version text | PASS — Fabric build | NOT RUN |
| Shared theme: launcher gradient stops/angle and colors load on startup; Use launcher theme defaults On; gradient-driven menu accents | PASS — Fabric build and config tests | NOT RUN |
| Title and menu backgrounds use the animated launcher theme gradient; no video decoder or blackhole asset is used | PASS — Fabric build | NOT RUN |
| HTR UI settings: Use launcher theme and Animated background both default On and persist | PASS — preferences test and Fabric build | NOT RUN |
| Installed Mods: vanilla layout/font, filtered count/search, Mod Menu library/child metadata filters, metadata details and links, optional Mod Menu config screen, normalized 64×64 local icons with fallback and full-description tooltip, clipped smooth scrolling | PASS | NOT RUN |
| HTR Client module library: title-screen HTR icon and in-game keybind | PASS | NOT RUN |
| HTR Client glass module library: branded header, tabs, active profile selector/editor, Import/Export/Save as new profile, filter chips, search/sort, centered icon cards, NEW/favorites, themed OPTIONS and Enabled/Disabled controls; compact 88-GUI-unit maximum card height, three-column cards, eased pixel scrolling and draggable scrollbar | PASS — Fabric build | NOT RUN |
| HTR module settings: search, glass setting cards, flat ON/OFF buttons, aligned sliders, color pickers, text fields, reset and back/tab navigation | PASS — Fabric build | NOT RUN |
| Unsecure-server warning toast: shared HTR glass surface and launcher accent instead of the vanilla blue treatment | PASS — Fabric build and mixin registration | NOT RUN |
| HUD editor: non-overlapping responsive profile row and evenly spaced action rows; theme outlines and alignment guides while dragging | PASS — Fabric build | NOT RUN |
| Pause: Back to Game, Advancements, Statistics, Mods, Options, HTR Options, Open to LAN, Save and Quit; controls fit scaled windows | PASS | NOT RUN |
| Pause footer: Minecraft version left and .gg/htrdx wordmark right | PASS | NOT RUN |
| Multiplayer: native server entries and ping/MOTD/player counts; Your Servers only; search and persistent pin/star favorites; no in-game account-switcher button or promoted servers | PASS — Fabric build | NOT RUN |
| Singleplayer: native world list and native action layout; search and sort retained | PASS — Fabric build | NOT RUN |
| Native screens: options and sub-screen backgrounds/buttons use shared theme; HTR module library/settings/HUD editor remain excluded | PASS — Fabric build | NOT RUN |
| Save and Quit: uses vanilla `disconnectFromWorld` local-world save/disconnect flow instead of bypassing it | PASS — Fabric build | NOT RUN — fresh singleplayer retest needed |
| HTR keybind editor: Esc clears to unbound, mouse buttons can be captured, changes save to `options.txt`, duplicate HTR bindings are identified | PASS — Fabric build | NOT RUN |
| Pause and title Mods buttons: open Installed Mods; Done/Escape return to the correct parent | PASS | NOT RUN |
| Native Options: FOV, Online, Skin Customization, Music & Sounds, Video Settings, Controls, Language, Chat Settings, Resource Packs, Accessibility Settings, Telemetry Data, Credits & Attribution, Done above hotbar, HTR settings shortcut | PASS | NOT RUN |
| Startup: OptionsScreen mixin and inherited widget invoker | PASS | NOT RUN — fixed after the reported startup crash; game was not relaunched |
| Blur preference: screen background, guarded once per render frame | PASS | NOT RUN — local crash report confirmed the duplicate-blur exception; retest is still needed |
| Loading overlay: persisted On/Off setting, real resource reload progress, reduced-motion handling, vanilla fallback | PASS — Fabric build and mapped method check | NOT RUN |
| World-leave/resource-reload diagnostics: timestamped disconnect/save/stop/clear/title markers and one-shot 10-second all-thread dump behind `-Dhtr.debug.worldleave=true` | PASS — Fabric build | NOT RUN |
| Options sub-screens: Video, Controls, Sound, Language, Chat, Resource Packs, Accessibility | PASS | NOT RUN |
| HUD editor: profile picker, New, Duplicate, Rename, Delete, Import, Export, Grid, Reset, Done, drag/resize, keyboard controls | PASS | NOT RUN |
| HTR Client: wrapped/clipped tab content, frame-time-smoothed module-card scrolling, module description tooltip, NEW badge, bundled module/favorite icons, search, sort, filters, settings gear and Enabled/Disabled toggle, Import/Export, Edit HUD | PASS | NOT RUN |
| Module options page: fixed tab bar, in-content back/header, visible search, non-overlapping scale and numeric controls, readable enum values, reset, navigation | PASS | NOT RUN |
| Waypoints tab: description, add action, and list use separate vertical positions | PASS | NOT RUN |

`PASS` here means the affected Java sources compile in the Fabric build; it does not mean the controls were clicked in Minecraft.

## Runtime checklist

Menu backgrounds use the existing launcher gradient stops and angle. The Animated background preference enables its lightweight 30-second reflected gradient motion; turning it off or enabling Reduce Motion renders the same gradient without animation. No background video is loaded or decoded.

For each module, enable it, verify the expected behavior, change each listed option away from its default and back, disable the module, and confirm its effect is removed. Reopen the game/config to check persistence. All modules below compile in the Fabric build; the in-game tests are **NOT RUN**.

All HUD modules also inherit the shared HUD controls: position/anchor, scale, opacity, tint, background mode/color, corner radius, and font. Their module toggle controls visibility. Test dragging, resizing, screen-edge anchoring, and profile save/load in the HUD editor separately.

| Module | Toggle and options to exercise | Expected behavior | Build | In game |
|---|---|---|---|---|
| FPS | Toggle; Label, Text color, Background, Show min/average | Live frame rate; optional sample statistics and background follow settings | PASS | NOT RUN |
| Clock | Toggle; Clock source, 24-hour format | Shows selected local or world time format | PASS | NOT RUN |
| Memory | Toggle; Show maximum memory, Text color | JVM used/maximum memory values update; maximum can be hidden | PASS | NOT RUN |
| Armor Status | Toggle; Show durability | Equipped armor and durability appear; durability detail can be hidden | PASS | NOT RUN |
| CPS | Toggle; Show right click, Separator, Text color, Background | Counts left/right clicks per second and applies display options | PASS | NOT RUN |
| Key Strokes | Toggle; Key size, Pressed color, Unpressed color, Fade time, Show CPS inside mouse keys, Show Shift, Show Ctrl | Pressed movement/mouse/modifier keys animate and respect selected size/colors/options | PASS | NOT RUN |
| Coordinates | Toggle; Decimals, Text color, Orientation, Show facing, Show biome, Background | Displays current position and selected facing/biome details | PASS | NOT RUN |
| Day Counter | Toggle; Prefix, Text color, Background | Displays the current world day with configured prefix/style | PASS | NOT RUN |
| Direction HUD | Toggle | Cardinal indicators track player heading | PASS | NOT RUN |
| Potion Effects | Toggle; Blink when expiring, Show hidden effects, Orientation | Active effects and durations update; selected orientation/visibility/blink applies | PASS | NOT RUN |
| Potion Counter | Toggle; Tracked effect IDs, Show potion item type | Counts matching potion items; empty tracked list means all supported potion types | PASS | NOT RUN |
| Item Counter | Toggle; Item IDs, Text color | Counts configured inventory item IDs and updates as inventory changes | PASS | NOT RUN |
| Ping | Toggle; Good ping threshold, Warning ping threshold, Good color, Warning color, Bad color, Background | Shows connection latency and changes threshold color at configured boundaries | PASS | NOT RUN |
| Media Player | Toggle; Layout, Title color, Artist color, Progress color | Shows Windows SMTC metadata, cover art and progress; buttons/keys send play-pause, previous and next; compact/full and colors apply | PASS | NOT RUN |
| Server Address | Toggle; Hide server address, Singleplayer label | Shows the connected server address or configured singleplayer label | PASS | NOT RUN |
| Reach Display | Toggle; Decimal places, Text color, Background | Displays distance for the last server-confirmed hit, not a client-only reach estimate | PASS | NOT RUN |
| Combo Counter | Toggle; Combo reset time, Text color | Counts consecutive confirmed hits on the same target and resets after the timeout | PASS | NOT RUN |
| Cooldowns | Toggle; Ender pearl, Chorus fruit, Shield, Totem, Bar color | Shows enabled item cooldown progress and hides disabled cooldown rows | PASS | NOT RUN |
| Scoreboard | Toggle; Hide numbers, Background, Scoreboard scale, Text shadow, Text color | Restyles the vanilla sidebar while applying visibility and scale options | PASS | NOT RUN |
| Titles | Toggle; Scale, Horizontal offset, Vertical offset, Duration multiplier, Hide titles, Title color | Restyles/repositions vanilla title and subtitle; hide and timing options take effect | PASS | NOT RUN |
| Attack Indicator | Toggle; Style, Indicator color | Shows the selected vanilla attack-cooldown indicator without changing combat | PASS | NOT RUN |
| View Angles | Toggle; Decimal places, Text color | Displays current player yaw and pitch at configured precision | PASS | NOT RUN |
| Saturation | Toggle; Decimal places, Text color | Displays the saturation data available through Minecraft's client API | PASS | NOT RUN |
| Crosshair | Toggle; Shape, Size, Thickness, Gap, Outline, Color, Dynamic spread, Hide in third person | Renders the selected crosshair and applies geometry/color/spread/third-person options | PASS | NOT RUN |
| Hit Color | Toggle; Color, Opacity | Applies configured color and opacity to the client-side hurt flash | PASS | NOT RUN |
| Particle Changer | Toggle; Global density, Hidden particle types, Per-type density | Hides/reduces selected client-rendered particle types; disabling restores normal rendering | PASS | NOT RUN |
| Time Changer | Toggle; Time of day | Changes only the local rendered overworld sky time | PASS | NOT RUN |
| Toggle Sneak/Sprint | Toggle; Toggle sneak, Toggle sprint, Show status | Selected vanilla movement keys latch on press and release on a subsequent press; status follows configuration | PASS | NOT RUN |
| Zoom | Toggle; Zoom multiplier, Transition duration; Zoom keybind | Held key smoothly zooms to configured magnification and returns when released | PASS | NOT RUN |
| Waypoints | Toggle; Auto waypoint on death, Maximum render distance, Render beam, Render label and distance | Saved markers render within range with configured beam/label; optional death marker is created | PASS | NOT RUN |
| Tab Editor | Toggle; Hide ping bars, Sort mode, Color names, Name color, Maximum columns, Show header, Show footer | Player list reflects sorting, columns, colors, and visibility settings | PASS | NOT RUN |
| Chat | Toggle; Background opacity, Font scale, Width, Height, Retained messages, Timestamps, Compact duplicate messages, Text shadow, Unlimited chat history | Chat display and history follow configured dimensions, formatting, and retention behavior | PASS | NOT RUN |
| Nick Hider | Toggle; Replacement name | Replaces the local player's account name in supported client-rendered text; server identity is unchanged | PASS | NOT RUN |
| Screenshot Helper | Toggle; Show confirmation; F9 keybind | Captures through Minecraft's screenshot API and optionally shows confirmation | PASS | NOT RUN |
| Freelook | Toggle; V keybind; Server-compatible mode guard | Camera view rotates without changing player movement; remains blocked in Server-compatible mode | PASS | NOT RUN |
| FPS Preset | Toggle; Particle quality | Applies selected particle-quality preset and restores the previous setting when disabled | PASS | NOT RUN |
| Custom Cursor & Scroll | Toggle; Cursor style, Scroll speed | Uses selected cursor and applies scroll multiplier in supported HTR lists | PASS | NOT RUN |
| Custom Skies | Toggle; Sky color, Cloud color, Show sun, Show moon, Show stars, Sun and moon size, Resource-pack definition | Applies configured local sky/celestial settings and optional valid resource-pack definition | PASS | NOT RUN |
| Fullbright | Toggle; Gamma; Server-compatible mode guard | Raises only local gamma; remains disabled/blocked while Server-compatible mode is on | PASS | NOT RUN |
| Low Fire | Toggle; Fire height reduction | Lowers the first-person fire overlay by configured amount and restores it when disabled | PASS | NOT RUN |
| Hit Animation Tweaks | Toggle; Hurt flash intensity, Disable red hurt tint | Changes client-side hurt-flash intensity/tint and restores vanilla behavior when disabled | PASS | NOT RUN |
| Nametags | Toggle; Name color, Show own name | Styles rendered name tags without revealing entities through walls | PASS | NOT RUN |

## Required manual runtime pass

- [ ] Launch the supported Fabric 1.21.11 profile and confirm the mod loads without mixin errors.
- [ ] Exercise each module toggle and every option listed above; verify disable/reset behavior and config/profile persistence.
- [ ] Test HUD move/resize/snap/anchors at more than one GUI scale and after resizing the game window.
- [ ] Test title, multiplayer, singleplayer, pause, Options, and mod-menu navigation while checking for crashes and unreadable text.
- [ ] Check singleplayer actions and search/sort with worlds present; verify row hover/selection and native world details.
- [ ] Check Multiplayer with online and LAN servers; verify ping bars, player counts, MOTD, joining, Direct Connection, Add/Edit/Delete/Refresh/Back, and persistent pin/star ordering.
- [ ] Verify the Your Servers tab is present with no Discover/promoted entries and account changes remain launcher-managed.
- [ ] Check pause button labels/actions, Open to LAN enabled state, bottom-left Minecraft version, and bottom-right .gg/htrdx wordmark.
- [ ] Check Options, Video, Controls, Language, Chat, Resource Packs, and Accessibility backgrounds and button focus rings at more than one GUI scale; confirm HTR Client module/settings/HUD-editor buttons did not change.
- [ ] Verify the title has only the .gg/htrdx Fraktur wordmark, no subtitle gap, and about 24–32 physical pixels between the logo and first button at GUI scale 2; check GUI scales 1, 2, 3, Auto, and a short window.
- [ ] Verify flat single-fill title buttons with no doubled tones, the account skin/username/chevron, smaller smooth footer shortcuts, and visible motion from the bundled menu animation.
- [ ] Verify rounded translucent cards and chips have a uniform fill (no overlapping-alpha bands) on title and module-library screens.
- [ ] Hover in/out of HTR module-library/options buttons; confirm square solid fills, one thin border, no glow/bevel/highlight strip, hover-only color change, selected-state color, no disabled hover, and no focus styling after mouse navigation.
- [ ] Verify the moving theme gradient is visible behind the HTR module library and module-options panels, follows the launcher gradient, and becomes static when Animated background or Reduce Motion is disabled.
- [ ] Open the HTR Client menu, switch all tabs, search and filter the full module list, verify three visible rows of three cards at the default viewport, 12px card padding, separate icon/title/description rows, equal side-by-side OPTIONS/DISABLED buttons, a separate scrollbar gutter, pixel-smooth scrolling and dragging, and active-profile actions.
- [ ] Open module settings for HUD and non-HUD modules; test search, ON/OFF toggles, numeric sliders and buttons, enum values, color pickers, text fields, reset, back arrow, and tab navigation.
- [ ] Open the HUD editor at narrow and wide resolutions; use New, Duplicate, Rename, Delete, Import, Export, Grid, Reset, and Done, then test dropdown selection, drag, resize, snap guides, arrow nudge, Space hide, and H toolbar.
- [ ] Check the unsecure-server warning toast and confirm its title/body remain legible on both light and dark launcher gradients.
- [ ] Change the launcher gradient, launch Minecraft again, and verify button/border accents follow it; toggle Use launcher theme off and back on.
- [ ] Verify the theme gradient animates on the title and menu screens, and that no blackhole video decoder starts.
- [ ] Verify the account dropdown is compact and shows only the player head, and the multiplayer footer contains no In-Game Account Switcher.
- [ ] Compare title-screen and in-world FPS with Animated background on and off; record measured results and check that focus loss pauses playback. FPS has not yet been measured in this build.
- [ ] Join a singleplayer world and a multiplayer server, confirm the decoder/texture is released, then return to the menu and confirm playback restarts.
- [ ] Check Installed Mods at GUI scales 1–4 and Auto, 1280×720 and 1920×1080; exercise search, filters, sorting, links, folder open, icon fallback, wheel/scrollbar, Done, and Escape.
- [ ] Verify the loading overlay at startup and during resource reload, then toggle it off and enable Reduce Motion.
- [ ] Repeat singleplayer world leave with and without bots/HUD edits, and multiplayer leave/kick/lost connection. If it stalls, run with `-Dhtr.debug.worldleave=true` and retain the generated `latest.log` thread dump.
- [ ] With a Windows player publishing SMTC metadata, verify idle → playing → paused → closed states, album art, progress, and transport commands.
- [ ] Confirm Media Player button clicks work in menus and HUD editor with the mouse free; verify F6/F7/F8 rebindings.
- [ ] Repeat with the curated performance pack and common Sodium/Iris combinations.

The live thread dump showed the render thread inside HTR's Save and Quit callback and the vanilla disconnect wait loop; the integrated-server thread was still waiting for its next tick. The HTR callback had called `disconnectWithProgressScreen()` directly, bypassing Minecraft's normal `ClientLevel.disconnect` and local-world saving-screen sequence. Save and Quit now calls `disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE)`, matching vanilla's pause-screen flow. This has a successful Fabric build, but the still-running client was not interrupted and a fresh singleplayer retest remains NOT RUN. The opt-in `-Dhtr.debug.worldleave=true` watchdog remains available for follow-up if the fresh test still hangs. RRLS 5.1.15 remains a compatibility factor, not a confirmed cause.
