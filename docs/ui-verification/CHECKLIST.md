# 1.21.11 UI Verification Checklist

Only the 1.21.11 development client is in scope. Each DONE item must name a saved screenshot that visibly verifies it. Do not mark an item DONE based only on source inspection.

## Part A: Buttons and icons

- [ ] A1 BLOCKED — Shared icon rendering snaps to the effective pixel scale and icon-plus-text grouping uses centered layout, but the complete x2/x3/x4/Auto control matrix was not captured after the final shared-button adjustment. Evidence: `edit-hud-x2-1920x1080.png`, `module-library-x2-1920x1080.png`, `module-library-x3-1920x1080.png`, `module-library-x4-1920x1080.png`, `module-library-xAuto-1920x1080.png`. The missing post-adjustment screenshots are the blocker.
- [x] A2 DONE — Button actions use explicit icon IDs; SAVE and CHECK are custom vector-drawn disk/check marks (not the similarly named texture paths). The role mapping is included in the final report. Evidence: `edit-hud-x2-1920x1080.png`, `module-library-x2-1920x1080.png`, `module-options-armor-status-x2-1920x1080.png`.
- [x] A3 DONE — The title screen, Game Menu, and replaced vanilla Options use the flat HTR surface; disabled controls use the dimmed version. The gray stone regression occurred where Minecraft's standard `AbstractButton` renderer was not intercepted because the screen/button was outside the themed-renderer eligibility check. Evidence: `game-menu-x4-1920x1080.png`, `vanilla-options-x4-1920x1080.png`.
- [ ] A4 BLOCKED — The title screenshot shows the line-icon set, matching `.gg/htrdx` text, and a separated player badge, but the Media Player overlay obscures part of the wordmark in the x4 capture, so the no-cutoff requirement is not verified. Evidence: `title-screen-x4-1920x1080.png`.

## Part B: Layout fixes

- [x] B1 DONE — The x2 Module Options capture shows spaced description/scale/sections, in-panel EXPORT then IMPORT, visible color swatches and selectable HUD-anchor arrows; no stray square is visible. Evidence: `module-options-armor-status-x2-1920x1080.png`, `key-strokes-options-x2-1920x1080.png`.
- [x] B2 DONE — Settings heading and scale/size/opacity controls are aligned, with values between minus/plus controls. Evidence: `settings-tab-x4-1920x1080.png`.
- [x] B3 DONE — Hue palette, gradient swatch, sample preview, and footer controls are visible inside the editor. Evidence: `edit-theme-x2-1920x1080.png`, `edit-theme-x4-1920x1080.png`.
- [x] B4 DONE — Tint opacity and text-size controls are in the right-hand control column. Evidence: `htr-game-ui-x4-1920x1080.png`.
- [x] B5 DONE — Card icons, names, stars, NEW badges and two-line descriptions remain inside their cards and clear of action buttons in the inspected library captures. Evidence: `module-library-x2-1920x1080.png`, `module-library-x3-1920x1080.png`, `module-library-x4-1920x1080.png`.
- [x] B6 DONE — Profile selector and CONFIGURATION sidebar sections are compactly grouped. Evidence: `module-library-x2-1920x1080.png`.
- [x] B7 DONE — The panel border is clean and the final shared label renderer displays the full DUPLICATE label with its copy icon. Evidence: `edit-hud-x2-1920x1080.png`.
- [x] B8 DONE — Waypoints displays a pin icon and empty-state hint; ADD AT CURRENT LOCATION is consistently dimmed while unavailable. Evidence: `waypoints-x4-1920x1080.png`.

## Part C: HUD consistency

- [ ] C1 BLOCKED — Shared HUD base settings are visible on Armor Status, but every HUD module was not opened and audited; persistence, profile switching, import/export, and non-HUD exclusions were not fully tested. Evidence: `module-options-armor-status-x2-1920x1080.png`; the requested per-module evidence is incomplete.
- [ ] C2 BLOCKED — The updated x2 Key Strokes capture shows clicks/CPS/movement/space/arrows, Border, inner border/thickness, box size, pressed/unpressed backgrounds, pressed text color, and fade delay. The inherited normal Text Color/Text Shadow and the final x3/x4 post-change views were not all captured, so the entire requested checklist is not verified. Evidence: `key-strokes-options-x2-1920x1080.png`.
- [ ] C3 BLOCKED — Only one x4 all-HUD capture exists, and it does not prove every HUD was enabled or compare x1/x2/x3. HUD overlap, normalized-position persistence, and consistent apparent size across all scales remain unverified. Evidence: `all-hud-enabled-x4-1920x1080.png`.

## Part D: Saved screenshot matrix

- [ ] D1 BLOCKED — Library, Armor Status, and Coordinates have x2/x3/x4 screenshots; Key Strokes has older x2/x3/x4 captures plus a refreshed x2 capture. The required post-change x4 run reached the client, but the UI screenshot channel stopped returning images after search-field interaction, and safe keyboard navigation did not reach Key Strokes Options. Clock has only x2. Missing required captures: `clock-options-x3-1920x1080.png`, `clock-options-x4-1920x1080.png`, and current `key-strokes-options-x3/x4-1920x1080.png`.
- [ ] D2 BLOCKED — Existing captures cover several screens/scales, but the full 20-image x2/x4 matrix is incomplete (for example Profiles, Theme, Waypoints, Keybinds, HTR Game UI, Edit HUD, and Game Menu lack one or both scales). See the current files in `1.21.11/`; missing scale captures prevent completion.
- [ ] D3 BLOCKED — The x4 capture shows multiple HUD elements, but all modules were not confirmed enabled and no x2 capture exists. Evidence: `all-hud-enabled-x4-1920x1080.png`.

## Completion rule

No item may remain TODO at handoff. Use BLOCKED with the exact environment or reproducible technical reason when the requested screenshot or behavior cannot be obtained. Do not claim visual correctness without the named screenshot.

## Part E: Newly requested modules

- [ ] E1 BLOCKED — Saved x2/x4 card and Options screenshots for all three modules, plus Keybinds Overlay and Resource Pack Quick Switcher action screenshots at both scales. Clip Recorder's saved-toast/action screenshot is missing because no OBS WebSocket server was available. Evidence is in `docs/ui-verification/1.21.11/` using the expected feature names.
- [ ] E2 BLOCKED — Fullscreen 1.21.11 runtime checks verified the Keybinds Overlay in-world at x2/x4 and verified one resource reload per changed pack selection; the original pack selection, keybind, module state, and GUI scale were restored. OBS connection/clip saving, reload-failure rollback, restart/profile persistence, and 26.2 runtime visuals remain unverified.

Expected screenshot pattern under `docs/ui-verification/` for each version (`1.21.11/` and `26.2/`): `<feature>-<card|options|action>-x<2|4>-1920x1080.png`. The 1.21.11 folder now has the captured matrix; Clip Recorder action and 26.2 runtime screenshots are still blocked as described above.
