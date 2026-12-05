# HTR 1.21.11 Client Bug Fixes

## Summary

- Added a built-in installed-mods screen fallback for 1.21.11.
- The title and pause Mods buttons try Mod Menu first, then open the built-in HTR Mods screen if Mod Menu is missing or its API fails.
- Added a default-off Mod Menu profile toggle. The launcher resolves Mod Menu from Modrinth only at launch for 1.21.11/Fabric, verifies SHA-1 and SHA-512, and uses the `.tanlauncher-mod-menu-cache` cache.
- Mod Menu is licensed under MIT (Copyright 2018-2020 Prospector). The license notice was added to `THIRD_PARTY_LICENSES`; the jar is not bundled.
- Fixed 1.21.11 custom-font resource validation and fallback behavior. Invalid or missing custom resources fall back to Minecraft's default font and warnings are de-duplicated.
- Replaced non-ASCII bullet and separator text in the modified 1.21.11 changelog/credits and world label paths with ASCII alternatives. Arrow/star glyphs that remain in shared HUD code are covered by Unicode/default fallback and should be checked in-game.
- Fixed Performance Pack JAR validation: Modrinth compatibility remains authoritative, and Fabric metadata is now validated only when `minecraft` or `fabricloader` constraints are actually declared. Mods with no explicit dependency keys no longer become false "Partially Available" failures.
- Added wildcard Fabric Minecraft constraint support, including `1.21.x`, so Entity Culling is correctly accepted for Minecraft 1.21.11.
- Centered the 1.21.11 title and pause menu layouts with responsive sizes and the existing menu spacing helpers.
- Added one central Rust-supported-version setting: `SUPPORTED_MINECRAFT_VERSIONS = ["1.21.11"]`.
- Hidden all 26.2 and other launcher version choices. Existing unsupported saved profiles remain stored and are marked unsupported; they cannot launch.
- Removed the 26.2 embedded HTR client jar from Rust include paths and changed the embedded jar manifest/test to the 1.21.11 jar only.

## Verified

- Frontend build: passed.
- ESLint: passed.
- `cargo fmt --check`: passed after applying rustfmt.
- `htr-core`: 63 tests passed.
- Common Java build/tests: passed.
- 1.21.11 Java build/tests: passed.
- 1.21.11 font/layout targeted tests: passed.
- 26.2 compile and tests: passed without source changes to `mc26_2`.
- Worker tests: 3 passed.
- Fresh Tauri release build: executable and MSI/NSIS bundles produced. Signing completed only for unsigned artifacts because `TAURI_SIGNING_PRIVATE_KEY` was not available in this session.
- Release bypass scan: passed for 31 release/dist artifacts.
- Secret scan: only `.env.example` is committed; no additional env file or secret value was found in tracked branch files. The scan found only named environment/secret references in code and the release workflow.

## Installer Size

Fresh 1.0.44 release artifacts:

- MSI: 10.05 MiB
- NSIS setup: 7.63 MiB

The Tauri signing private key was not read or changed.

## Mod Menu License

The latest checked upstream Mod Menu license is MIT. Redistribution of a separately downloaded Mod Menu jar still requires preserving its upstream copyright and permission notice. The launcher only downloads the jar on explicit opt-in and does not bundle it.

## Profile-Directory Finding

The persisted profile store is `tans-launcher-profiles` in frontend local storage. `GameProfile.gameDir` is an explicit string and is not overwritten by normal 1.21.11 launch setup. The 1.21.11 directory helper returns the profile base directory rather than an instance subdirectory.

The observed NEW launcher profile pointing at `C:\Users\Admin\HTR-Benchmark\old-1.21.11` is consistent with a copied legacy profile or an explicit saved `gameDir`, not proof of automatic shared-directory migration. Because the old launcher executable and new Tauri app identifiers may differ, the exact old/new local-storage identity should be verified from installed application data only on the target PC.

## Re-enabling 26.2

Change `SUPPORTED_MINECRAFT_VERSIONS` in `htr-core/src/lib.rs` and the launcher/frontend version arrays to include `26.2`, restore the pinned 26.2 embedded jar and Java 25 resolver, add its Fabric API/Performance Pack metadata, and port the 1.21.11 client fallback/font/layout changes separately. Existing 26.2 code is preserved.

## Fixes Still to Port to 26.2

- Built-in Mods fallback.
- Mod Menu fallback behavior.
- Custom font validation and missing-font warning de-duplication.
- 1.21.11 title/pause position changes.
- 1.21.11 glyph replacements.
- 1.21.11-only launcher gate.

## Could Not Verify

- The game and HTR client screens could not be visually driven in this code-only pass.
- Mod Menu and missing-Mod-Menu behavior need real-game launch verification.
- GUI scales Auto and x1-x4 need in-game overlap/truncation checks.
- The exact old/new local-storage sharing identity needs a real installed-launcher inspection.

## In-Game and Launcher Checklist

- Launch title screen: click Mods with Mod Menu absent and with Mod Menu enabled.
- Pause menu: click Mods with Mod Menu absent and with Mod Menu enabled.
- Confirm missing Mod Menu always opens the HTR installed-mods screen.
- Confirm list search, name, version, enabled status, fallback icons, and hover-only Configure button.
- Confirm no crash when a mod config screen or icon is missing.
- Open every HTR screen at Auto, x1, x2, x3, x4; check overlap, truncation and oversized hover text.
- Check title and pause menu height/centering in small and fullscreen resolutions.
- Inspect the latest log for repeated font or glyph warnings.
- Confirm launcher Home, Versions, Browse, profile creation and edit options show only 1.21.11.
- Confirm unsupported saved profiles remain visible, are marked unsupported, and cannot launch.
- Confirm Fabric and Fabric API resolve for 1.21.11 and Performance Pack/MOD Menu toggles behave as saved.
