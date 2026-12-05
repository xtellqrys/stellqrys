# Releasing HTR Launcher

## Do not replace the updater key

The updater public key in `src-tauri/tauri.conf.json` is paired with the existing
`TAURI_SIGNING_PRIVATE_KEY` private key. Back that private key up in an encrypted,
owner-controlled location before every release workflow change.

**Never generate a replacement Tauri updater key for a new release.** Installed launchers
trust the public key already embedded in their updater configuration. Replacing the private
key makes new updater artifacts unverifiable and can strand installed copies on the old
version.

Do not commit the private key, password, exported key files, or Action secret values. If the
private key is lost, stop and make an explicit migration/reinstall plan before publishing.

## GitHub Actions secrets

In `xtellqrys/stellqrys`:

1. Open **Settings → Secrets and variables → Actions**.
2. Confirm or add `TAURI_SIGNING_PRIVATE_KEY` with the existing Tauri updater private key.
3. Confirm or add `TAURI_SIGNING_PRIVATE_KEY_PASSWORD` if that existing key is password
   protected; leave this secret unset/empty only when the key is known to be unencrypted.
4. Keep `GITHUB_TOKEN` as GitHub's automatically provided token. Do not create a custom
   token unless the workflow is intentionally changed.
5. Never print the secret values in a workflow, shell command, issue, or log.

The release workflow reads the private key from Actions secrets and signs updater artifacts
at build time. No private key is stored in the repository.

## Before tagging

1. Switch to `main` and pull the reviewed branch.
2. Run:
   - `npm run build`
   - `npm run lint`
   - `cargo fmt --manifest-path src-tauri/Cargo.toml -- --check`
   - `cargo test --manifest-path src-tauri/crates/htr-core/Cargo.toml`
   - `.\gradlew.bat :common:test :mc1_21_11:test :mc26_2:test :mc1_21_11:build :mc26_2:build`
   - `npm run tauri:build -- --no-bundle`
3. Set the same version in:
   - `package.json`
   - `package-lock.json`
   - `src-tauri/Cargo.toml`
   - `src-tauri/Cargo.lock` (`htr-launcher`)
   - `src-tauri/crates/htr-core/Cargo.toml`
   - `src-tauri/crates/htr-core/Cargo.lock` is not separate; workspace lock is `src-tauri/Cargo.lock`
   - `src-tauri/tauri.conf.json`
4. Confirm the updater endpoint in `src-tauri/tauri.conf.json` is:
   `https://github.com/xtellqrys/stellqrys/releases/latest/download/latest.json`.
5. Rebuild after changing versions so the embedded client hashes and installer metadata are
   fresh.

## Tag and publish

For version `1.0.44`, for example:

```powershell
git switch main
git pull --ff-only origin main
git tag -a v1.0.44 -m "Release HTR Launcher 1.0.44"
git push origin v1.0.44
```

The `v*` tag triggers `.github/workflows/release.yml`, which creates a draft release with
signed Windows updater metadata. Wait for Actions to succeed, inspect the draft artifacts,
and then publish the draft. Do not delete or recreate an updater-signing key if the workflow
fails; repair the secret/version/dependency issue instead.

## Roll back a release

Do not delete a signed artifact that installed clients may still query without a plan.

1. Do not rewrite or force-push tags.
2. If a release is unpublished, fix forward and create a higher version/tag.
3. If a published release is bad, mark the GitHub release clearly, unpublish or mark it as
   not current only after deciding how existing updater clients will resolve `latest.json`.
4. Build and sign a fixed higher version with the same key pair.

