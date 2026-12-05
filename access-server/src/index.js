const DEVICE_ID_PATTERN = /^[0-9a-f]{64}$/i;
const ALLOWED_STATUSES = new Set(['pending', 'approved', 'denied', 'revoked']);
const WINDOW_MS = 60_000;
const rateLimits = new Map();
const ADMIN_PAGE = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <title>HTR Launcher access</title>
  <style>
    :root{color-scheme:dark;font:15px system-ui,sans-serif;background:#111318;color:#f3f4f6}
    body{margin:0;padding:32px;max-width:1100px;margin-inline:auto}
    h1{font-size:1.6rem;margin:0 0 8px}p{color:#b7c0cd}
    button{border:1px solid #4b5360;border-radius:8px;padding:8px 12px;color:#f3f4f6;background:#222630;cursor:pointer}
    button:hover{border-color:#b69cff}button:disabled{opacity:.5;cursor:default}
    table{width:100%;border-collapse:collapse;margin-top:24px}
    th,td{text-align:left;padding:12px 10px;border-bottom:1px solid #343a46;vertical-align:middle}
    th{color:#b7c0cd;font-size:.8rem;text-transform:uppercase}
    .actions{display:flex;flex-wrap:wrap;gap:8px}.status{font-weight:600}
    .error{color:#ff9292}.empty{padding:24px 0}
    @media(max-width:700px){body{padding:20px}table,tbody,tr,td{display:block}thead{display:none}tr{padding:12px 0;border-bottom:1px solid #343a46}td{border:0;padding:4px 0}.actions{margin-top:8px}}
  </style>
</head>
<body>
  <h1>HTR Launcher access</h1>
  <p>Approve trusted friends, or revoke access for a device. This page requires the Worker admin password.</p>
  <p id="message" role="status"></p>
  <table>
    <thead><tr><th>Name</th><th>Machine ID</th><th>Status</th><th>Created</th><th>Actions</th></tr></thead>
    <tbody id="devices"></tbody>
  </table>
  <script>
    const body = document.querySelector('#devices');
    const message = document.querySelector('#message');
    const statuses = ['pending', 'approved', 'denied', 'revoked'];
    function cell(row, text, className) {
      const element = document.createElement('td');
      element.textContent = text;
      if (className) element.className = className;
      row.append(element);
      return element;
    }
    async function action(machineId, command) {
      message.textContent = '';
      try {
        const response = await fetch('/api/admin/devices/' + encodeURIComponent(machineId), {
          method: command === 'delete' ? 'DELETE' : 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: command === 'delete' ? undefined : JSON.stringify({ action: command })
        });
        if (!response.ok) throw new Error('Request failed (' + response.status + ').');
        await load();
      } catch (error) {
        message.className = 'error';
        message.textContent = error.message;
      }
    }
    async function load() {
      message.className = '';
      message.textContent = 'Loading devices…';
      try {
        const response = await fetch('/api/admin/devices');
        if (!response.ok) throw new Error('Could not load devices (' + response.status + ').');
        const devices = await response.json();
        body.replaceChildren();
        for (const device of devices) {
          const row = document.createElement('tr');
          cell(row, device.name);
          cell(row, device.machine_id);
          cell(row, device.status, 'status');
          cell(row, new Date(device.created_at).toLocaleString());
          const actions = document.createElement('td');
          actions.className = 'actions';
          for (const status of statuses) {
            const button = document.createElement('button');
            button.textContent = status[0].toUpperCase() + status.slice(1);
            button.disabled = status === device.status;
            button.addEventListener('click', () => action(device.machine_id, status));
            actions.append(button);
          }
          const remove = document.createElement('button');
          remove.textContent = 'Delete';
          remove.addEventListener('click', () => {
            if (confirm('Delete this device request?')) action(device.machine_id, 'delete');
          });
          actions.append(remove);
          row.append(actions);
          body.append(row);
        }
        message.textContent = devices.length ? devices.length + ' device(s)' : 'No devices have requested access.';
        if (!devices.length) {
          const row = document.createElement('tr');
          const empty = cell(row, 'Device requests will appear here.', 'empty');
          empty.colSpan = 5;
          body.append(row);
        }
      } catch (error) {
        message.className = 'error';
        message.textContent = error.message;
      }
    }
    load();
    setInterval(load, 15000);
  </script>
</body>
</html>`;

function corsHeaders(request) {
  const origin = request.headers.get('Origin') || '';
  const allowedOrigins = new Set([
    'http://tauri.localhost',
    'https://tauri.localhost',
    'http://localhost:1420',
    'http://127.0.0.1:1420',
  ]);
  const headers = new Headers({
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type',
    'Access-Control-Max-Age': '86400',
    Vary: 'Origin',
  });
  if (allowedOrigins.has(origin)) headers.set('Access-Control-Allow-Origin', origin);
  return headers;
}

function jsonResponse(request, data, status = 200) {
  const headers = corsHeaders(request);
  headers.set('Content-Type', 'application/json; charset=utf-8');
  headers.set('Cache-Control', 'no-store');
  return new Response(JSON.stringify(data), { status, headers });
}

function sameSecret(left, right) {
  const encoder = new TextEncoder();
  const a = encoder.encode(left);
  const b = encoder.encode(right);
  let difference = a.length ^ b.length;
  for (let i = 0; i < Math.max(a.length, b.length); i += 1) {
    difference |= (a[i] || 0) ^ (b[i] || 0);
  }
  return difference === 0;
}

function isAdmin(request, env) {
  const header = request.headers.get('Authorization') || '';
  if (!header.startsWith('Basic ') || !env.ADMIN_PASSWORD) return false;
  let decoded;
  try {
    decoded = atob(header.slice(6));
  } catch {
    return false;
  }
  const separator = decoded.indexOf(':');
  return separator >= 0
    && decoded.slice(0, separator) === 'admin'
    && sameSecret(decoded.slice(separator + 1), env.ADMIN_PASSWORD);
}

function adminUnauthorized() {
  return new Response('Authentication required.', {
    status: 401,
    headers: {
      'WWW-Authenticate': 'Basic realm="HTR Launcher admin", charset="UTF-8"',
      'Cache-Control': 'no-store',
      'Content-Type': 'text/plain; charset=utf-8',
    },
  });
}

function rateLimited(request, key, limit) {
  const now = Date.now();
  const ip = request.headers.get('CF-Connecting-IP') || 'unknown';
  const bucketKey = ip + ':' + key;
  let entry = rateLimits.get(bucketKey);
  if (!entry || now >= entry.expiresAt) {
    entry = { count: 0, expiresAt: now + WINDOW_MS };
  }
  entry.count += 1;
  rateLimits.set(bucketKey, entry);
  if (rateLimits.size > 10_000) {
    for (const [candidate, value] of rateLimits) {
      if (now >= value.expiresAt) rateLimits.delete(candidate);
    }
    while (rateLimits.size > 10_000) rateLimits.delete(rateLimits.keys().next().value);
  }
  return entry.count > limit;
}

function validateMachineId(value) {
  return typeof value === 'string' && DEVICE_ID_PATTERN.test(value);
}

async function parseJson(request) {
  try {
    const value = await request.json();
    return value && typeof value === 'object' && !Array.isArray(value) ? value : null;
  } catch {
    return null;
  }
}

async function createToken(machineId, env) {
  if (!env.TOKEN_PRIVATE_KEY) throw new Error('Token signing key is not configured.');
  const privateKey = await crypto.subtle.importKey(
    'pkcs8',
    Uint8Array.from(atob(env.TOKEN_PRIVATE_KEY), (character) => character.charCodeAt(0)),
    { name: 'Ed25519' },
    false,
    ['sign'],
  );
  const issuedAt = Math.floor(Date.now() / 1000);
  const payload = {
    machine_id: machineId,
    issued_at: issuedAt,
    expires_at: issuedAt + 10 * 24 * 60 * 60,
  };
  const signature = await crypto.subtle.sign(
    'Ed25519',
    privateKey,
    new TextEncoder().encode(JSON.stringify(payload)),
  );
  const signatureBase64 = btoa(String.fromCharCode(...new Uint8Array(signature)))
    .replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_');
  return { payload, signature: signatureBase64 };
}

async function requestAccess(request, env) {
  if (rateLimited(request, 'request', 10)) {
    return jsonResponse(request, { error: 'Too many requests. Please wait a minute.' }, 429);
  }
  const body = await parseJson(request);
  const machineId = body?.machine_id;
  const name = typeof body?.name === 'string' ? body.name.trim() : '';
  if (!validateMachineId(machineId)) {
    return jsonResponse(request, { error: 'machine_id must be 64 hexadecimal characters.' }, 400);
  }
  if (!name || name.length > 40 || /[\u0000-\u001f\u007f]/.test(name)) {
    return jsonResponse(request, { error: 'name must be between 1 and 40 characters.' }, 400);
  }
  await env.DB.prepare(
    "INSERT OR IGNORE INTO devices (machine_id, name, status) VALUES (?, ?, 'pending')",
  ).bind(machineId.toLowerCase(), name).run();
  const device = await env.DB.prepare(
    'SELECT status FROM devices WHERE machine_id = ?',
  ).bind(machineId.toLowerCase()).first();
  if (!device) return jsonResponse(request, { error: 'Could not save the access request.' }, 500);
  return jsonResponse(request, { status: device.status });
}

async function checkStatus(request, env, url) {
  if (rateLimited(request, 'status', 30)) {
    return jsonResponse(request, { error: 'Too many status checks. Please wait a minute.' }, 429);
  }
  const machineId = url.searchParams.get('machine_id');
  if (!validateMachineId(machineId)) {
    return jsonResponse(request, { error: 'machine_id must be 64 hexadecimal characters.' }, 400);
  }
  const device = await env.DB.prepare(
    'SELECT status FROM devices WHERE machine_id = ?',
  ).bind(machineId.toLowerCase()).first();
  if (!device) return jsonResponse(request, { status: 'not_found' }, 404);
  if (device.status !== 'approved') return jsonResponse(request, { status: device.status });
  const token = await createToken(machineId.toLowerCase(), env);
  return jsonResponse(request, { status: device.status, token });
}

async function adminDevices(request, env, url) {
  if (rateLimited(request, 'admin', 20)) {
    return new Response('Too many admin requests.', { status: 429 });
  }
  if (!isAdmin(request, env)) return adminUnauthorized();
  if (url.pathname === '/api/admin/devices' && request.method === 'GET') {
    const { results } = await env.DB.prepare(
      'SELECT machine_id, name, status, created_at, updated_at FROM devices ORDER BY created_at DESC',
    ).all();
    return Response.json(results, { headers: { 'Cache-Control': 'no-store' } });
  }
  const match = url.pathname.match(/^\/api\/admin\/devices\/([0-9a-f]{64})$/i);
  if (!match) return new Response('Not found.', { status: 404 });
  const machineId = match[1].toLowerCase();
  if (request.method === 'DELETE') {
    await env.DB.prepare('DELETE FROM devices WHERE machine_id = ?').bind(machineId).run();
    return Response.json({ ok: true }, { headers: { 'Cache-Control': 'no-store' } });
  }
  if (request.method !== 'POST') return new Response('Method not allowed.', { status: 405 });
  if (request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    return Response.json({ error: 'Content-Type must be application/json.' }, { status: 415 });
  }
  const body = await parseJson(request);
  if (typeof body?.action !== 'string' || !ALLOWED_STATUSES.has(body.action)) {
    return Response.json({ error: 'Action must be pending, approved, denied, or revoked.' }, { status: 400 });
  }
  const result = await env.DB.prepare(
    'UPDATE devices SET status = ?, updated_at = strftime(\'%Y-%m-%dT%H:%M:%fZ\', \'now\') WHERE machine_id = ?',
  ).bind(body.action, machineId).run();
  if (!result.meta.changes) return Response.json({ error: 'Device not found.' }, { status: 404 });
  return Response.json({ ok: true }, { headers: { 'Cache-Control': 'no-store' } });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname.startsWith('/admin')) {
      if (rateLimited(request, 'admin', 20)) {
        return new Response('Too many admin requests.', { status: 429 });
      }
      if (!isAdmin(request, env)) return adminUnauthorized();
      if (request.method !== 'GET') return new Response('Method not allowed.', { status: 405 });
      return new Response(ADMIN_PAGE, {
        headers: {
          'Content-Type': 'text/html; charset=utf-8',
          'Cache-Control': 'no-store',
          'Content-Security-Policy': "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'",
          'X-Content-Type-Options': 'nosniff',
          'Referrer-Policy': 'no-referrer',
        },
      });
    }
    if (url.pathname.startsWith('/api/admin/')) return adminDevices(request, env, url);
    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(request) });
    }
    if (url.pathname === '/api/request' && request.method === 'POST') return requestAccess(request, env);
    if (url.pathname === '/api/status' && request.method === 'GET') return checkStatus(request, env, url);
    if (url.pathname.startsWith('/api/')) return jsonResponse(request, { error: 'Not found.' }, 404);
    return new Response('Not found.', { status: 404 });
  },
};
