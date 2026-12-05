# Code Review Report

Scope: launcher, htr-core, common, mc1_21_11, mc26_2, access-server, scripts and CI. Findings are
documentation-only; this report does not change access, Worker or secrets.

## Critical

- No critical issue was confirmed that could bypass approval or expose a secret. The access and
  credential paths continue to use the existing machine-ID hash and stored token/refresh-token
  handling.

## High

- `src-tauri/src/lib.rs:27-34`, `src-tauri/crates/htr-core/src/presence.rs:93-104` — Launcher state
  drop joins the Discord worker thread while the runtime may be shutting down. Confidence: high.
  This can cause the observed Tokio "Cannot drop a runtime in a context where blocking is not
  allowed" panic and an abrupt process exit. Proposed fix: never join worker threads from a runtime
  drop callback; move shutdown to Tauri window-run cleanup and have the worker exit from channel
  notification with bounded `try_join` on the platform thread.

- `src-tauri/src/lib.rs:569-575`, `src-tauri/crates/htr-core/src/game.rs:1015-1060` —
  Cancel sets only `launch_cancelled`; download/dependency preparation and file verification do
  not share a child-kill/download-abort handle. Confidence: high. Proposed fix: one explicit
  launch controller owns the download client, Java `Child`, cancellation flag and stage; every
  stage calls `ensure_launch_not_cancelled`, and cancel first aborts the HTTP response/download
  then kills the child and returns a ready state.

- `src-tauri/crates/htr-core/src/access.rs:279-332` — Access refresh and offline-grace fallback
  are coupled to filesystem token and machine-ID helpers without a visible lock around all
  transitions. Confidence: medium/high. Proposed fix: a single access-state machine and test one
  approved/expired/revoked/worker-unreachable race set.

## Medium

- `src-tauri/src/lib.rs:136-142` — `spawn_blocking` cancellation cannot stop tasks already in
  `reqwest::blocking` downloads or Java process setup. Confidence: high. Proposed fix: explicit
  abort handles and avoid a fire-and-forget frontend Promise.

- `src/screens/PlayScreen.tsx:280-278`, `src/screens/PlayScreen.tsx:420-500` — Launch UI state
  and Rust launch state are separate sources of truth (`isLaunching`, progress, cancel flag,
  `LaunchResult`). Confidence: medium. Proposed fix: map every Rust state to one frontend
  launch-state enum and reset it unconditionally in success/error/cancel.

- `src-tauri/crates/htr-core/src/htr_client.rs:223-225` — Legacy Spotify overlay detection remains
  even though launcher media is removed. Confidence: medium. Proposed fix: remove only after
  migration/tests prove no existing installer relies on the legacy jar cleanup.

- `src-tauri/crates/htr-core/src/performance_pack.rs:268-313` — Cache and destination updates can
  leave manifest/`mods` state partly changed if a later mod fails. Confidence: medium. Proposed
  fix: stage every resolved mod in cache, commit manifest/destination only after all enabled mods
  pass; on failure preserve prior pack state.

- `src-tauri/crates/htr-core/src/release_art.rs:48-67` — Release-art host allowlist accepts any
  `*.minecraft.net` or `*.akamaihd.net` subdomain and only validates download bytes size, not
  image format. Confidence: medium. Proposed fix: parse PNG/JPEG dimensions and require exact
  official Minecraft host/path metadata.

- `mc1_21_11/build.gradle:14-45`, `spotify-overlay/src/main/java/.../TansClient.java`,
  `mc26_2/src/main/java/.../TansClient.java` — 1.21 and 26.2 still duplicate source/overlay
  registrations and optimized override lists. Confidence: medium. Proposed fix: keep shared
  registration code in `common` and use explicit 1.21/26.2 resource-only overrides.

- `mc1_21_11/src/main/java/.../ModuleMenuScreen.java:180-210`,
  `mc26_2/src/main/java/.../ModuleMenuScreen.java:180-210` — Sidebar/Tab layout code is duplicated
  across versions and can drift. Confidence: medium. Proposed fix: shared layout helper in
  `common` only for layout, not 26.2 behavior.

- `src-tauri/crates/htr-core/src/performance_pack.rs:268`,
  `src-tauri/crates/htr-core/src/fabric.rs:145` — Verified hash types are good, but an SHA-512
  value is unwrapped after validation. Confidence: low/medium. Proposed fix: return an owned
  Option-less result or use checked extraction to avoid future rearrangement panics.

## Low

- `src-tauri/src/lib.rs:1067` — Production entry uses `.expect("error while running tauri application")`.
  Confidence: medium. Proposed fix: log and return an error path instead of panic.

- `src-tauri/crates/htr-core/src/game.rs:1846` — Test-only sanitized UTF-8 `expect` remains under test
  code; not shipped production. Confidence: high.

- `src-tauri/crates/htr-core/src/skins.rs:221-224`, test code only — PNG encoder unwrap calls are
  test helpers, not runtime. Confidence: high.

- `mc1_21_11/src/main/java/.../HudEditorScreen.java:122-180` — Right-panel HUD controls are
  visual/partial in this checkpoint; several labels and actions may need real setting widgets.
  Confidence: medium. Proposed fix: connect each control to existing preferences and lock state.

- `src-tauri/crates/htr-core/src/presence.rs:93-104` — Worker join can block shutdown briefly.
  Confidence: medium. Proposed fix: bounded shutdown timeout.

## Secrets and access

- No secret value or `.env` file was found in tracked branch content; only `".env.example"` is
  tracked. `CURSEFORGE_API_KEY`, `ADMIN_PASSWORD`, `TOKEN_PRIVATE_KEY`, and
  `TAURI_SIGNING_PRIVATE_KEY` are named only in runtime/workflow code and tests. No live Worker
  request or deploy was performed.
