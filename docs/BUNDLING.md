# Performance Mod Bundling

The Minecraft 1.21.11 HTR Client uses Loom Jar-in-Jar packaging for license-cleared performance mods.
The pinned manifest is `gradle/bundled-mods.json`; no mod JAR is committed to Git.

## External bundled-mod duplicates

If a user manually places one of the nine bundled mod IDs in the profile `mods` folder,
the launcher moves that external copy to `disabled_mods` before launch. This prevents
duplicate mod IDs between the external jar and the HTR Client Jar-in-Jar copy. The
bundled copy remains authoritative. Incompatible copies are handled the same way.

Sodium, Iris, and the optional rendering pack are not placed inside the HTR Client jar.
They are installed separately through the launcher Performance Pack because several
redistribution/license constraints prevent bundling them, and they are independently
toggleable so users can choose rendering setup, compatibility, or no performance pack.

## License gate

Licenses and exact 1.21.11 releases were checked against Modrinth project metadata and version files.
Redistribution status is conservative: unclear or source-unavailable licenses are not bundled.

| Mod | License | Exact 1.21.11 build | Jar size | Status | Reason |
|---|---|---|---:|---|---|
| FerriteCore | MIT | `Ii0gP3D8` | 80,138 bytes | Bundled | Clear permissive license |
| Lithium | LGPL-3.0-only | `Ow7wA0kG` | 900,462 bytes | Bundled | Clear license; LGPL obligations preserved |
| ImmediatelyFast | LGPL-3.0-or-later | `4EwhsTu7` | 302,709 bytes | Bundled | Clear license |
| Cloth Config API | LGPL-3.0-only | `xuX40TN5` | 1,148,427 bytes | Bundled | Clear license; dependency support |
| BadOptimizations | ISC | `v0MMPMmh` | 130,191 bytes | Bundled | Clear permissive license |
| Language Reload | MIT | `rJRsdV10` | 77,177 bytes | Bundled | Clear license |
| FastQuit | MIT | `ip2tVKLp` | 61,123 bytes | Bundled | Clear license; requires Cloth Config and Fabric API |
| Fast IP Ping | LGPL-3.0-only | `d92wadxK` | 10203 bytes | Bundled | Clear license |
| Krypton | LGPL-3.0-only | `O9LmWYR7` | 270,195 bytes | Bundled | Clear license |
| Mod Menu | MIT | `cLkYaVuL` | 960,882 bytes | Bundled infrastructure | MIT license; required for the Mods entry point |
| Sodium | Polyform Shield 1.0.0 | Exact build exists | - | Optional / unclear | Redistribution terms require repository/license review |
| Iris | LGPL-3.0-only | `ka9PDlsN` | 2,807,718 bytes | Optional | Depends on rendering setup and Sodium licensing |
| Entity Culling | tr7zw Protective License | Exact build exists | - | Optional / unclear | Protective license redistribution terms unclear |
| Sodium Extra | LGPL-3.0-only | `efIKaD8Q` | 487,570 bytes | Optional | Requires Sodium |
| Reese's Sodium Options | MIT | Exact build exists | - | Optional | Requires Sodium |
| More Culling | GPL-3.0-only | `wOzykoLV` | 340,975 bytes | Optional | GPL redistribution allowed but kept separate; source text and notices need review |
| Enhanced Block Entities Reloaded | LGPL-3.0-only | `vpenrdOI` | - | Optional / derivative | Unofficial port and licensing/derivative disclosure |
| Particle Core | MIT | `kIlv5noY` | 141,221 bytes | Optional | Required library dependencies; kept launcher-installed |
| Dynamic FPS | MIT | `Fab7e5Th` | 219,961 bytes | Optional | Required Fabric API integration |
| Exordium | GPL-3.0-only | `IK5p5vrB` | - | Excluded | Known conflict with HTR HUD caching |
| Cull Leaves | MIT | `yrL6pwHZ` | 92,537 bytes | Optional | Requires MidnightLib and Fabric API |
| C2ME | LGPL-3.0-only | Exact build exists | - | Excluded | Server/chunk-engine side, not client-only |
| ScalableLux | LGPL-3.0-only | Exact build exists | - | Excluded | Lighting/server-side overlap |
| Noisium | - | Exact build exists | - | Excluded | Server-only |
| ModernFix/ModernFix-mVUS | LGPL-3.0-only | - | - | Excluded | No official exact build or derivative uncertainty |
| Memory Leak Fix | LGPL-2.1-only | - | - | Excluded | No exact 1.21.11 build |
| Smooth Boot | MIT | - | - | Excluded | No exact 1.21.11 build |
| DashLoader | LGPL-3.0-only | - | - | Excluded | No exact 1.21.11 build/risky |
| Saturn | LGPL-3.0-only | - | - | Excluded | No exact 1.21.11 Fabric build |
| Nvidium | LGPL-3.0-only | - | - | Excluded | No exact stable build; NVIDIA-only |

## Updating versions

Edit only `gradle/bundled-mods.json`. Keep the Modrinth version ID and SHA-512 primary-file hash for
the exact Minecraft 1.21.11/Fabric release. Run `./gradlew :mc1_21_11:verifyBundledModHashes`.
The build fails on any hash mismatch and does not commit or ship JAR files.

## Bundle behavior

Fabric API remains a launcher/user dependency. Bundled mods are included by Loom Jar-in-Jar into the
1.21.11 HTR Client jar, so they work from other launchers without separate launcher downloads.

Existing standalone copies of bundled mods are detected only from the old Performance Pack install
manifest. Removal is confirmed and removes only files whose SHA-512 matches the old pack entry.
User-added files are never deleted.

## Size

- Before: embedded HTR Client jar 2,078,851 bytes.
- After responsive Mods fix: remapped HTR Client jar 4,664,709 bytes; embedded copy 4,664,709 bytes.
- Fresh release MSI: 12.41 MiB.
- Fresh release NSIS installer: 10.05 MiB.
- Release smoke: unsigned executable remained running for the 10-second smoke interval and was stopped.

## Risks

- Jar-in-Jar loading may expose classloader or mixin compatibility issues.
- Pack removal from standalone profiles is hash-gated and cannot distinguish a separately restored
  copy with the same hash, but only the old pack manifest can trigger removal.
- Exordium remains excluded because it caches GUI rendering and may interfere with the HTR HUD.
- Some standalone extras require dependencies that may not be installed. This is left explicit rather
  than resolved automatically by the old launch-time Performance Pack.
