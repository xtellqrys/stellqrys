# Changelog

## 1.0.44

### HTR Client
- Add Keybinds Overlay, Clip Recorder using the OBS Replay Buffer, and Resource Pack Quick Switcher modules for Minecraft 1.21.11 and 26.2.
- Improve option controls with editable numeric values, more visible sliders, compact buttons, and clickable theme color swatches.
- Rebuild and embed both supported Minecraft client JARs.

## 1.0.43

### HTR Client UI
- Apply theme-accent button styling across HTR screens.
- Restore the vanilla pause-menu position and reduce the watermark size.
- Refresh the embedded 1.21.11 and 26.2 client JARs and manifest checksums.

## 1.0.42

### HTR Client UI
- Keep title-screen icons visible against accent-colored buttons and make disabled buttons more legible.
- Use consistent rounded accent buttons on Minecraft's Controls screen and translate module keybind names.
- Reduce the pause-menu watermark and rebuild both embedded client JARs.

### Launcher
- Add the latest HTR client fixes to the News screen's Recent changes.

## 1.0.41

### Launcher Play dashboard
- Remove Play-screen skin management and the welcome player head.
- Keep Account, Version, and Profile cards aligned with equal widths at supported desktop sizes.

### HTR Client UI
- Unify button surfaces with the theme accent and restore the shared Fraktur wordmark and pause-menu placement.
- Remove the non-interactive module-options arrow and improve scaled tooltip behavior.
- Port the UI updates to Minecraft 26.2 and refresh both embedded client JARs and their manifest.

## 1.0.37

### HTR Client UI
- Migrate existing UI preference configs to the HTR button theme by default.
- Prevent HUD module descriptions from colliding with the Show HUD control.
- Restore vanilla slot frames in the Armor Status HUD and reduce per-frame HUD/library layout work.

## 1.0.36

### HTR Client
- Fix multiplayer controls and server-list layout across GUI scales and screen sizes.
- Normalize module search so punctuation and spacing do not prevent matches such as `hit_` → Hitbox.
- Keep module-library tabs and headings readable in narrow layouts, and label the theme selector consistently as Button style.
- Rebuild and embed both supported Minecraft client JARs with these changes.

### Development and release
- Keep the CurseForge API key out of the example environment file; local `.env` remains ignored.

## 1.0.32

### HTR Client fonts
- Use lowercase font resource paths so Minecraft can load Inter and Fraktur font providers.
- Check that embedded font paths and provider references remain lowercase.

## 1.0.31

### Launcher startup
- Restore the existing launcher window when the app is opened again, preventing duplicate background instances and tray icons.
- Prioritize the bundled static Roboto font for HTR menus to avoid missing glyphs when Inter fails to render on a system.

## 1.0.30

### HTR Client fonts
- Add a bundled static Roboto fallback to the Inter font providers for both supported Minecraft versions.
- Verify the embedded client JARs contain the fallback font and provider definitions.

## 1.0.29

### Java setup
- Detect installed Java runtimes automatically when Settings opens, recognize equivalent Windows extended paths, and clarify automatic runtime installation.

## 1.0.28

### Onboarding
- Select a supported Fabric profile immediately; Fabric installation runs during game launch instead of blocking version selection.

## 1.0.27

### Minecraft font packaging
- Rebuilt the embedded Minecraft clients with bundled Unicode font fallbacks so supported text no longer depends on custom font coverage alone.
- Added checks that the packaged client JARs include the Unicode fallback providers.

## 1.0.26

### Minecraft UI
- Improved menu scaling across GUI scales and screen resolutions.
- Added Unicode font fallbacks to reduce missing glyphs and tightened module-menu text to card widths.
- Increased visibility of the animated theme gradient on Options screens.

### Launcher
- Restrict game-version choices to supported Fabric releases for Minecraft 1.21.11 and 26.2.
- Added the animated `.gg/htrdx` sidebar wordmark.

## 1.0.18

### Friends-only access
- Improved access-service error reporting so HTTP failures show their status instead of a misleading response-decoding error.

## 1.0.17

### Friends-only access
- Added a Cloudflare Workers and D1 approval service with a password-protected device admin page.
- Added Windows MachineGuid-based device IDs and Ed25519-signed 10-day access tokens, verified and stored by the Rust backend.
- Added a first-launch access request screen, approval polling, offline token use, and background revocation checks.
- Protected all launcher Tauri commands until the device has a valid approved token.

## 1.0.16

### Minecraft UI
- Restored vanilla-style layouts and action order for the title, pause, and Options screens while retaining HTR theme styling.
- Added the small HTR settings shortcut to the native Options screen.
- Kept title and pause menu controls within small scaled game windows.
- Normalized installed-mod icons, matched Mod Menu's library/child filtering metadata, and exposed optional Mod Menu configuration screens.
- Added Esc-to-unbind and mouse-button capture to the HTR keybind editor; key changes persist through Minecraft's options.
- Routed Save and Quit through Minecraft's normal local-world disconnect and save flow.
- Reworked the HUD editor toolbar, profile picker, selection handles, and adaptive toolbar placement.
- Simplified HTR Client module cards with icon-only settings/favorite controls, single-line descriptions, and full-width status toggles.
- Added distinct procedural module icons and kept narration text available through accessible button labels and hover tooltips.

### Media
- Use Windows system media sessions for launcher and in-game media controls; Spotify API, OAuth, and client-ID setup are not required.

### Build and verification
- Synchronized launcher version metadata to 1.0.16.
- Frontend build/lint, Rust formatting/tests, and Fabric tests/build pass locally.
