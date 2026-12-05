# HTR Launcher delivery status

This is a status summary, not a declaration that every item in the original product brief is complete. See [README.md](./README.md) for setup and current feature details.

## Implemented and verified

- Tauri 2, React, TypeScript, Vite, and Rust launcher with HTR branding, preserved legacy storage identities, five palettes, reduced motion, and native icons.
- Microsoft/offline account support, profiles, version preparation, Java detection, textures, music, Spotify integration, Modrinth/CurseForge search, and local mod installation.
- Native game download/launch progress, hidden Java startup on Windows, cancellable launch, sanitized live stdout/stderr in the launcher log, and persistent startup log files.
- Optional keep-open/minimize/system-tray behavior after successful launch, with a tray restore menu.
- Performance profiles with conservative G1GC arguments and hardware-based memory recommendations.
- Dedicated News, Skins, and Servers pages. Server bookmarks are persisted locally and can be selected for validated direct-join launch.
- Signed Tauri updater configuration, startup update prompt, and a GitHub Actions workflow for draft Windows releases.
- Opt-in Modrinth performance mod installer that checks selected-version/Fabric compatibility and license metadata before requesting player confirmation.
- Fabric HTR Client Mod for Minecraft 1.21.11, with launcher theme handoff, custom module screens, HUD modules, and HTR styling for vanilla menu backgrounds, buttons, text fields, and screen text.
- In-game theme editor for primary/accent/background colors and corner radius, with live application and a persisted launcher-theme reset option.
- Persisted in-game menu tint, optional native blur, text scale/shadow, and built-in Unicode font controls.
- HTR replacement layouts for the title, pause, root Options, world-selection, and multiplayer screens, with native world/server data and actions retained.
- In-game 30-second world-render FPS benchmark with average/1% low estimates, up to two locally saved results, and sampler/statistics tests.
- Reduced-motion-aware page transitions using opacity and GPU-friendly transforms.
- An older Windows MSI and NSIS bundle exists, but it predates the newest page and server-launch changes and is not the final installer.

## Still incomplete

- The first signed release still requires the owner to add the private signing key (and optional password) to GitHub Actions secrets, push a matching version tag, and publish the generated draft release.
- The Skins page previews the active account and links to official skin management; skin upload and local skin-library features are not included.
- Settings-category screens and the loading overlay still use Minecraft's native layouts; world/server list contents and operations also remain native within HTR layouts.
- Automated before/after FPS comparison, automatic performance-mod installation at launch, and Forge/NeoForge mod builds.
- Several optional modules remain unavailable; the current list is documented in the README.

## Validation run

- `npm run build`
- `cargo fmt -- --check`, `cargo check`, and `cargo test` (29 Rust tests)
- `spotify-overlay\\gradlew.bat test build` (theme persistence and FPS benchmark sampler tests)
- `npm run tauri:build -- --no-bundle` (release executable built; no MSI/NSIS installer generated)

The updater release pipeline has not been run from this workspace; it requires a GitHub push/tag and the private signing key in repository Actions secrets.
