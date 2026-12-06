# License decision notes

The owner has not selected a project license. Do not add one without approval.

Sensible choices include:

- **MIT License** - permissive and simple, allowing broad reuse with attribution and minimal
  warranty; it gives downstream users substantial freedom with little control.
- **PolyForm Noncommercial or another explicit source-available license** - lets people read
  and build the source while restricting commercial use; select exact terms with legal review.
- **All rights reserved** - keeps use, modification, and redistribution restricted unless
  separately licensed; this limits collaboration and redistribution unless explicit
  permissions are granted.

The selected project license must apply only to original HTR/stellqrys source. Dependencies
and downloaded assets keep their own licenses, including React, Tauri, Rust crates, Lucide,
Fabric/Loom dependencies, bundled fonts, LWJGL/tinyfd components, and Modrinth performance
mods. A top-level license choice does not relicense those projects.

When the owner chooses a license:

1. Add a root `LICENSE` with the complete selected text and correct copyright holder/year.
2. Keep `THIRD_PARTY_LICENSES` and source-local notices unchanged.
3. Re-check the locked dependencies and embedded/bundled assets before every release.
4. Do not claim compatibility of a selected license with third-party terms without review.
5. If substantial GPL code is ever copied, stop and document compatibility/attribution before
   merging it.

