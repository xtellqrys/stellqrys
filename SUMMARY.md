# HTR Launcher delivery status

This is a status summary, not a declaration that every item in the original product brief is complete. See [README.md](./README.md) for setup and current feature details.

## Implemented and verified

- Tauri 2, React, TypeScript, Vite, and Rust launcher with HTR branding, preserved legacy storage identities, customizable gradients, reduced motion, and native icons.
- Microsoft/offline account support, profiles, version preparation, Java detection, textures, music, Spotify integration, Modrinth/CurseForge search, and local mod installation.
- Native game download/launch progress, hidden Java startup on Windows, cancellable launch, sanitized live stdout/stderr in the launcher log, and persistent startup log files.
- Optional keep-open/minimize/system-tray behavior after successful launch, with a tray restore menu.
- Performance profiles with conservative G1GC arguments and hardware-based memory recommendations.
- Dedicated News, Skins, and About pages.
- Signed Tauri updater configuration, startup update prompt, and a GitHub Actions workflow for draft Windows releases.
- Automatic profile Performance Pack for 1.21.11 and 26.2 using Sodium, Iris, Entity Culling, FerriteCore, Lithium, ImmediatelyFast, and Cloth Config API. Every file is resolved from Modrinth, checks exact Fabric/Minecraft metadata, is SHA-1/SHA-512 verified, and is cached in a bounded 128 MiB cache. Each mod and the pack remain independently toggleable.
- Fabric HTR Client Mod for Minecraft 1.21.11, with launcher theme handoff, custom module screens, HUD modules, and HTR styling for vanilla menu backgrounds, buttons, text fields, and screen text.
- In-game theme editor for primary/accent/background colors and corner radius, with live application and a persisted launcher-theme reset option.
- Persisted in-game menu tint, optional native blur, text scale/shadow, and built-in Unicode font controls.
- HTR replacement layouts for the title, pause, root Options, world-selection, and multiplayer screens, with native world/server data and actions retained.
- In-game 30-second world-render FPS benchmark with average/1% low estimates, up to two locally saved results, and sampler/statistics tests.
- Reduced-motion-aware, transform/opacity page transitions. The launcher gradient pauses while hidden, unfocused, minimized, launching, or playing and uses stepped GPU-friendly transforms rather than per-frame work.
- Phase 2 preserves Tauri + React instead of replacing it with Freya. Heavy downloads, launch, repair, provider APIs, access, updater, and media behavior now live in `src-tauri/crates/htr-core`; Tauri retains only platform adapters, commands, tray/window lifecycle, and plugins.
- The launcher has Home / Versions / Browse / Stats top navigation, a responsive versions detail panel, and locally persisted daily/hourly play statistics.
- Both client versions share the responsive sidebar menu, the required mod filters/search, HUD Settings/Designer navigation, compact module settings, and Changelog/Credits views.

## Still incomplete

- The first signed release still requires the owner to add the private signing key (and optional password) to GitHub Actions secrets, push a matching version tag, and publish the generated draft release.
- The Skins page previews the active account and links to official skin management; skin upload and local skin-library features are not included.
- Settings-category screens and the loading overlay still use Minecraft's native layouts; world/server list contents and operations also remain native within HTR layouts.
- Controlled before/after FPS, Java/launcher RAM and CPU, cold-start, idle menu CPU, and gradient-on/off measurements were not performed. The existing 30-second in-game FrameBenchmark records local results, but a target PC/session is required for a trustworthy comparison table.
- A standalone responsive access-worker admin restyle exists at
  `tools/access-worker/admin-restyled.html`; it has not been wired into or deployed to the
  live Worker.
- Forge/NeoForge mod builds are out of scope; the client remains Fabric.
- Several optional modules remain unavailable; the current list is documented in the README.

## Validation run

- `npm run build`
- `cargo fmt --manifest-path src-tauri/Cargo.toml -- --check`
- `cargo test --manifest-path src-tauri/crates/htr-core/Cargo.toml` (62 tests)
- `gradlew.bat :common:test :mc1_21_11:test :mc26_2:test :mc1_21_11:build :mc26_2:build`
- `npm run tauri:build -- --no-bundle`
- `node --test access-server/test/worker.test.mjs`
- PowerShell measurement-script smoke test with a 5-second short duration
- 97 client tests across common/1.21.11/26.2, with zero failures

## Available measurements

| Metric | Phase 1 baseline | Current | Notes |
| --- | ---: | ---: | --- |
| Release executable | 26.92 MiB | 26.99 MiB | Build artifact; architecture extraction has negligible packaging impact. |
| NSIS installer | 8.55 MiB | 8.58 MiB | Final unsigned installer generated successfully; release signing remains pending. |
| MSI installer | 12.23 MiB | 12.32 MiB | Final unsigned installer generated successfully; release signing remains pending. |
| Embedded client JARs | 3.95 MiB total | 3.96 MiB total | Latest optimized JARs are hash-verified by Rust tests. |
| In-game FPS/RAM/CPU | Not measured | Not measured | Controlled Minecraft and GPU benchmark required. |
| Launcher idle CPU/RAM | Not measured | Not measured | Controlled 5-minute minimized/focused samples required. |
| Cold start | Not measured | Not measured | Repeated signed-installer runs required. |

## Access and licensing

- The Windows MachineGuid hashing algorithm, salt, lowercase SHA-256 representation, Worker URL/API/status strings, token payload, Ed25519 verification, and public key were preserved. Existing approvals are therefore migration-compatible; the live per-device admin list was not changed or queried.
- Access is checked once at startup and again at launch, with no background polling. A valid signed token allows a 24-hour offline grace window when the Worker is unreachable.
- The live Worker was not redeployed and its admin password was not changed.
- No OneLauncher or other GPL implementation code was copied. The repository has no root project license; choose and add one before redistribution. Third-party mods are not bundled and remain subject to their own licenses.

The updater release pipeline has not been run from this workspace; it requires a GitHub push/tag and the private signing key in repository Actions secrets.
