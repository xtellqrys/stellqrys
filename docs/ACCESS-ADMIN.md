# Access Worker admin backup, deploy, and rollback

`tools/access-worker/admin-restyled.html` is a review artifact. It is not wired into
`access-server/src/index.js` and the live Worker has not been deployed.

## Back up first

Run from `access-server`:

```powershell
npx wrangler whoami
npx wrangler deployments list
npx wrangler d1 export htr-launcher-access --remote --output "..\access-server-backup-YYYYMMDD.sql"
git show HEAD:access-server/src/index.js | Set-Content -Encoding UTF8 ..\access-server-current-YYYYMMDD.js
```

Also record the latest deployment version shown by `wrangler deployments list` and confirm
the existing `ADMIN_PASSWORD` and `TOKEN_PRIVATE_KEY` Worker secrets in the owner-controlled
secret manager. Never download, print, or commit those secret values.

The D1 export is data backup. The checked-out source snapshot is code backup. Keep both out of
Git if they contain production data.

## Deploy after approval

1. Diff the standalone restyled file against the existing inline `ADMIN_PAGE`.
2. Replace only the `ADMIN_PAGE` HTML/CSS/front-end JavaScript template in
   `access-server/src/index.js`.
3. Do not alter `isAdmin`, `adminUnauthorized`, `/api/admin/*`, `createToken`, D1 statements,
   status transitions, or request parsing.
4. Run `node --test access-server/test/worker.test.mjs` and manually test the page against a
   non-production Worker.
5. Commit and review the deployment diff.
6. From `access-server`, deploy the same project:

```powershell
npx wrangler deploy
npx wrangler deployments list
```

No secret command is required because deployment preserves existing Worker secrets.

## Roll back

Use the saved deployment list if the restyle causes a problem:

```powershell
npx wrangler deployments list
npx wrangler rollback <previous-version-id>
```

Rollback the Worker code only. Do not restore the D1 database unless device data itself was
corrupted; the restyle should not modify D1 schema or records.

If both code and data need recovery, stop using the admin page first, restore the Worker code,
and restore the D1 export only after reviewing exactly what data would be replaced.
