# Access verification manual checklist

## Development-only visual bypass

Local UI development can explicitly set `HTR_DEV_SKIP_ACCESS=1` in the ignored `.env` file.
Leave its value empty in `.env.example` and never enable it in a release environment.

Gating:

- Rust bypass branches and the environment-variable name are inside `cfg(debug_assertions)`.
- Vite exposes only a compile-time boolean while building in development mode and no longer
  exposes the variable name to application code.
- The bypass never requests a machine ID, contacts the Worker, or writes a token/device row.
- A `DEV: access check skipped` banner and one backend warning make the state explicit.

Release verification:

```powershell
npm run tauri:build -- --no-bundle
.\tools\ci\Verify-Release-No-DevAccess.ps1
```

The CI workflow runs the same scan against `dist` and the release executable and fails if the
environment-variable name, dev label, or debug helper symbols are present. Do not use this
bypass for access-flow tests or performance measurements; use a normal build for both.

Use a test device and the existing Cloudflare admin page. Do not deploy or change the Worker
while following this checklist.

## Before testing

- Keep a backup of the existing approved device row and token.
- Record the test device's launcher version and shortened machine ID without posting the full
  ID publicly.
- Confirm the Worker hostname and signing public key were not changed.
- Leave the access machine-ID algorithm unchanged.

## Approved device

- [ ] Open the launcher on a device whose Worker status is `approved`.
- [ ] Confirm authorization succeeds and the Home page becomes usable.
- [ ] Launch Minecraft and confirm the startup access check succeeds.
- [ ] Restart the launcher and confirm it uses the same machine ID and remains approved.

## Pending, Denied, and Revoked

For each `pending`, `denied`, and `revoked` status:

- [ ] Set the test device to that status in the existing admin page.
- [ ] Fully close and reopen the launcher.
- [ ] Confirm the access gate blocks the launcher and does not allow launch commands.
- [ ] Attempt an offline account launch and confirm it is also blocked.
- [ ] Restore `approved` and confirm the next complete restart succeeds.

## Worker unreachable

Test with a controlled local network restriction, then restore connectivity immediately.

- [ ] Use an already approved device that has a recent successful server check.
- [ ] Block access to the Worker hostname at the test machine's firewall or DNS.
- [ ] Restart the launcher.
- [ ] Confirm a valid saved token inside the 24-hour grace period allows access without crashing.
- [ ] Launch Minecraft and confirm the same bounded offline grace applies.
- [ ] Restore connectivity, restart, and confirm a fresh server check succeeds.
- [ ] To test expiry, use an isolated test build with a shortened named constant or test data;
  do not shorten production approval without owner approval.
- [ ] Confirm that outside the grace period, a missing/invalid saved token, or an unreachable
  Worker leaves the launcher blocked and reports a useful error.

## Existing approved devices after update

- [ ] Keep one previously approved device unchanged.
- [ ] Install the new build over the old build or run it with the same app-data identity.
- [ ] Confirm the machine ID shown/registered is unchanged.
- [ ] Confirm the device is still `approved`; it must not return to Pending.
- [ ] Confirm old signed tokens are accepted only while valid and server-unreachable grace is
  permitted.
- [ ] Restore the live network and confirm the next startup refreshes the token.

## Negative checks

- [ ] Revoke the test device after a recent successful check.
- [ ] Keep networking available and restart; revocation must override the saved token.
- [ ] Delete the test device and confirm it becomes `not_found`/blocked on the next check.
- [ ] Verify that no access decision is weakened to make offline accounts bypass the Worker.
