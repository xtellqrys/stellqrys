# HTR Launcher

A Minecraft launcher built with Tauri, React, and TypeScript.

This repository is a history-free monorepo: the Tauri launcher and Rust backend live at the
root, the shared Fabric client code is in `common`, version-specific client modules are in
`mc1_21_11` and `mc26_2`, and supporting services/tools are in `access-server` and
`spotify-overlay`.

## Architecture

The shipped desktop UI remains Tauri + React. This preserves the current gradients, glass,
responsive CSS, WebView accessibility, tray/window integration, updater, and all saved theme
settings. A native Rust UI rewrite was evaluated, but replacing the existing CSS/React layer
would not provide a lower-risk or measurably smaller equivalent. The domain/backend is instead
extracted into `src-tauri/crates/htr-core`; a future native UI can consume that crate without
duplicating launcher behavior. Tauri retains only platform commands, events, plugins, tray,
window handling, and presentation.

## Features

- Launch Minecraft with Microsoft or offline accounts and configurable profiles.
- Manage game versions, Java settings, memory, and JVM arguments.
- Browse and manage mods and resource packs.
- Choose optional standalone extras for Minecraft 1.21.11 Fabric; bundled optimizations need no presets or toggles.
- Save server bookmarks and join a selected server when launching.
- Use the bundled HTR Client for Minecraft 1.21.11 with Fabric.
- Customize themes and launcher appearance.
- HTR Client Jar-in-Jar includes verified 1.21.11 performance mods and Mod Menu.
- View news, skin previews, and live launch logs.

## Configuration and secrets

Copy `.env.example` to the ignored `.env` file for local development. Runtime variables:

- `CURSEFORGE_API_KEY` - CurseForge API key; never ship it in the frontend or commit it.
- `TANLAUNCHER_MICROSOFT_CLIENT_ID` - public Microsoft application client ID; no client
  secret is required.
- `TANLAUNCHER_DISCORD_APPLICATION_ID` - public Discord application ID used for Rich Presence.
  Rich Presence remains fully inactive if it is unset.

`CURSEFORGE_API_KEY` is read only at runtime from the launcher process environment or, for a
development checkout, from the nearest `.env` file above the `htr-core` crate. It is not compiled
as a build-time constant and is not packaged by Tauri, so it cannot be extracted from the
installer merely by inspecting strings. A developer machine with a real `.env` still stores a
secret in that local file and must keep it ignored and access-controlled.

To remove all client-side possession of the CurseForge key, a future Worker proxy would need
server-side endpoints for search/details/files, a Worker-only CurseForge secret, CORS and rate
limits, response validation/caching, and launcher URL migration. That change is deliberately
not implemented without approval because it changes API/authentication boundaries and requires
coordinating a live Worker deployment.

Cloudflare Worker secrets (configured only with Wrangler/Cloudflare, never stored in this
repository):

- `ADMIN_PASSWORD` - protects the access admin page.
- `TOKEN_PRIVATE_KEY` - PKCS#8 DER Ed25519 private key encoded as base64.

GitHub Actions release secrets:

- `TAURI_SIGNING_PRIVATE_KEY`
- `TAURI_SIGNING_PRIVATE_KEY_PASSWORD`

The access API and machine-ID format are intentionally compatibility-critical. The launcher
reads the Windows MachineGuid, trims it, concatenates
`com.tan.launcher:friendly-access-v1`, and stores the lowercase SHA-256 digest. Do not change
that algorithm, the Worker API, status strings, token payload, or signing key without an
explicit migration.

The Worker remains unreachable during an approved device's offline grace period only when the
saved token is valid and the last successful server check is recent enough. The default is 24
hours, controlled by the single named `OFFLINE_ACCESS_GRACE_PERIOD` constant in
`src-tauri/crates/htr-core/src/access.rs`. Change that one constant when intentionally
shortening or extending the grace period; do not change token signatures, payloads, or the
machine-ID algorithm.

## Licensing

No root project license is currently declared. Add one before redistributing the project.
The repository does not copy OneLauncher code; that project was used only as an architectural
reference. The verified 1.21.11 performance mods and Mod Menu are bundled inside HTR Client
from exact Modrinth releases and SHA-512-pinned build downloads; no mod JAR is committed.
