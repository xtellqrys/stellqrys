# Performance Pack Research

Research source: Modrinth project and version APIs, queried on 2026-12-05. Stable means a release
build whose Modrinth metadata lists exactly Minecraft `1.21.11` and Fabric. The launcher always
re-resolves and verifies exact compatibility at install time; this document is informational and
does not assert that every included mod is safe on every hardware/world.

| Mod | Slug | Category | Preset | Default | License | Project updated | 1.21.11 stable | Included / excluded |
|---|---|---|---|---|---|---|---|---|
| Sodium | `sodium` | Rendering | Recommended, Max FPS, Low RAM, Minimal | On | Polyform Shield 1.0.0 | 2026-11-28 | Yes | Included: original pack |
| Iris | `iris` | Rendering | Recommended, Max FPS, Minimal | On | LGPL-3.0-only | 2026-09-30 | Yes | Included: original pack |
| Entity Culling | `entityculling` | Rendering | Recommended, Max FPS, Low RAM, Minimal | On | tr7zw Protective License | 2026-11-22 | Yes | Included: original pack |
| FerriteCore | `ferrite-core` | Memory/loading | Recommended, Max FPS, Low RAM, Minimal | On | MIT | 2026-03-24 | Yes | Included: original pack |
| Lithium | `lithium` | World/chunks | Recommended, Max FPS, Low RAM, Minimal | On | LGPL-3.0-only | 2026-11-19 | Yes | Included: original pack |
| ImmediatelyFast | `immediatelyfast` | Rendering | Recommended, Max FPS, Low RAM, Minimal | On | LGPL-3.0-or-later | 2026-10-13 | Yes | Included: original pack |
| Cloth Config API | `cloth-config` | Dependency | Recommended, Max FPS, Low RAM, Minimal | On | LGPL-3.0-only | 2026-11-25 | Yes | Included: original pack, required dependency for some options |
| Sodium Extra | `sodium-extra` | Rendering | Recommended, Max FPS | On | LGPL-3.0-only | 2026-11-29 | Yes | Included |
| Reese's Sodium Options | `reeses-sodium-options` | Rendering | Recommended, Max FPS | On | MIT | 2026-11-30 | Yes | Included |
| More Culling | `moreculling` | Rendering | Recommended, Max FPS | On | GPL-3.0-only | 2026-11-29 | Yes | Included |
| Enhanced Block Entities Reloaded | `ebe-reloaded` | Rendering | Custom only | Off | LGPL-3.0-only | 2026-10-22 | Yes | Included: opt-in unofficial port; listed as risky |
| Particle Core | `particle-core` | Rendering | Recommended, Max FPS | On | MIT | 2026-10-10 | Yes | Included |
| Dynamic FPS | `dynamic-fps` | Rendering | Recommended, Max FPS, Low RAM | On | MIT | 2026-09-16 | Yes | Included |
| Exordium | `exordium` | Rendering | Custom only | Off | GPL-3.0-only | 2026-04-20 | Yes | Included: opt-in but blocked with HTR HUD caching |
| BadOptimizations | `badoptimizations` | Memory/loading | Max FPS | Off | ISC | 2026-11-28 | Yes | Included: opt-in/risky |
| Language Reload | `language-reload` | Memory/loading | Recommended, Max FPS, Low RAM | On | MIT | 2026-10-04 | Yes | Included |
| FastQuit | `fastquit` | Memory/loading | Recommended, Max FPS | On | MIT | 2026-07-30 | Yes | Included |
| Fast IP Ping | `fast-ip-ping` | Network | Recommended, Max FPS | On | LGPL-3.0-only | 2026-09-17 | Yes | Included |
| Krypton | `krypton` | Network | Max FPS | Off | LGPL-3.0-only | 2026-09-30 | Yes | Included: opt-in |
| Cull Leaves | `cull-leaves` | Rendering | Max FPS | Off | MIT | 2026-10-10 | Yes | Included: opt-in/risky |
| C2ME Fabric | `c2me-fabric` | World/chunks | None | Off | LGPL-3.0-only | 2026-12-03 | Yes | Excluded: server/environment side, outside the client-only pack |
| ScalableLux | `scalablelux` | Lighting | None | Off | LGPL-3.0-only | 2026-11-27 | Yes | Excluded: server/environment-side overlap with Starlight |
| NoisiumForked | `noisiumforked` | Worldgen | None | Off | LGPL-3.0-only | 2026-05-30 | Yes | Excluded: server-only; skip server-only mods |
| ModernFix | `modernfix` | Memory/loading | None | Off | LGPL-3.0-only | 2026-11-28 | No exact 1.21.11 release | Excluded |
| ModernFix-mVUS | `modernfix-mvus` | Memory/loading | None | Off | LGPL-3.0-only | 2026-10-13 | Yes | Excluded: unofficial derivative/fork |
| Memory Leak Fix | `memoryleakfix` | Memory/loading | None | Off | LGPL-2.1-only | 2024-01-06 | No exact 1.21.11 release | Excluded |
| Saturn | `saturn` | Memory/loading | None | Off | LGPL-3.0-only | 2025-01-30 | No exact 1.21.11 Fabric release | Excluded |
| Smooth Boot Fabric | `smoothboot-fabric` | Loading | None | Off | MIT | 2023-03-16 | No exact 1.21.11 release | Excluded: abandoned/risky |
| DashLoader | `dashloader` | Loading | None | Off | LGPL-3.0-only | 2025-08-16 | No exact 1.21.11 release | Excluded: risky/archive compatibility |
| DashLoader Unofficial Continuation | `dashloader-unofficial-continuation` | Loading | None | Off | LGPL-3.0-only | 2026-10-05 | No exact 1.21.11 release in API filter | Excluded: unofficial continuation |
| Nvidium | `nvidium` | Rendering | None | Off | LGPL-3.0-only | 2026-11-22 | No exact 1.21.11 release in API filter | Excluded: no exact stable build, also NVIDIA-only |
| Cull Less Leaves | `iG6ZHsUV` | Rendering | None | Off | LGPL-3.0-only | 2024-10-25 | No exact 1.21.11 release | Excluded |
| Cull Fewer Leaves | `cull-fewer-leaves` | Rendering | None | Off | LGPL-3.0-only | 2026-11-28 | Yes | Excluded: unofficial continuation/derivative |

## Presets

- **Recommended:** original seven plus Sodium Extra, Reese's Sodium Options, More Culling, Particle Core,
  Dynamic FPS, Language Reload, FastQuit, and Fast IP Ping.
- **Max FPS:** Recommended plus BadOptimizations, Krypton, and Cull Leaves.
- **Low RAM:** FerriteCore-led set: Sodium, FerriteCore, Lithium, Entity Culling, ImmediatelyFast,
  Cloth Config, Language Reload, and Dynamic FPS.
- **Minimal:** the original seven only.
- **Custom:** any combination, subject to installer and UI conflict checks.
- **Safe mode:** Minimal preset.

## Conflict and safety rules

- Exordium is blocked because it caches GUI rendering and is incompatible with the HTR Client HUD.
- Nvidium, DashLoader, and Saturn-style risky candidates are not in the manifest unless a later
  exact 1.21.11 check proves they meet the safety rules.
- C2ME, ScalableLux, and NoisiumForked are not client-pack entries because they are server/environment
  mods. The pack is for the Minecraft 1.21.11 Fabric client.
- Existing profiles keep their saved mod choices until the user accepts a new preset or changes
  Custom selection. A "New performance mods available" prompt is shown only for profiles without a
  saved preset.

## License and redistribution

The launcher does not redistribute or bundle mod JARs. It resolves primary files from Modrinth,
verifies SHA-1/SHA-512 metadata and Fabric/1.21.11 metadata, and installs approved files. Mod licenses
remain with their respective projects. This document is not a redistribution license grant.
