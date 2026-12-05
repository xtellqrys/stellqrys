import assert from 'node:assert/strict';
import { generateKeyPairSync, randomBytes, webcrypto } from 'node:crypto';
import { test } from 'node:test';
import worker from '../src/index.js';

class MockD1 {
  devices = new Map();

  prepare(query) {
    let values = [];
    return {
      bind: (...args) => {
        values = args;
        return this.prepareBound(query, values);
      },
      all: async () => ({ results: [...this.devices.values()] }),
    };
  }

  prepareBound(query, values) {
    return {
      run: async () => {
        if (query.startsWith('INSERT OR IGNORE')) {
          const [machineId, name] = values;
          if (!this.devices.has(machineId)) {
            this.devices.set(machineId, { machine_id: machineId, name, status: 'pending' });
          }
          return { meta: { changes: 1 } };
        }
        if (query.startsWith('UPDATE devices')) {
          const [status, machineId] = values;
          const device = this.devices.get(machineId);
          if (!device) return { meta: { changes: 0 } };
          device.status = status;
          return { meta: { changes: 1 } };
        }
      },
      first: async () => {
        const [machineId] = values;
        const device = this.devices.get(machineId);
        if (!device) return null;
        return query.includes('SELECT status') ? { status: device.status } : device;
      },
    };
  }
}

function request(path, method = 'GET', body) {
  return new Request('https://access.test' + path, {
    method,
    headers: body ? { 'Content-Type': 'application/json' } : {},
    body: body ? JSON.stringify(body) : undefined,
  });
}

test('rejects malformed device IDs and names', async () => {
  const env = { DB: new MockD1() };
  const badId = await worker.fetch(
    request('/api/request', 'POST', { machine_id: 'not-an-id', name: 'Friend' }),
    env,
  );
  assert.equal(badId.status, 400);

  const badName = await worker.fetch(
    request('/api/request', 'POST', { machine_id: 'a'.repeat(64), name: 'x'.repeat(41) }),
    env,
  );
  assert.equal(badName.status, 400);
});

test('creates pending requests and signs approved status tokens', async () => {
  const database = new MockD1();
  const { privateKey, publicKey } = generateKeyPairSync('ed25519');
  const privateDer = privateKey.export({ format: 'der', type: 'pkcs8' });
  const publicDer = publicKey.export({ format: 'der', type: 'spki' });
  const env = {
    DB: database,
    TOKEN_PRIVATE_KEY: privateDer.toString('base64'),
  };
  const machineId = 'a'.repeat(64);

  const requestResult = await worker.fetch(
    request('/api/request', 'POST', { machine_id: machineId, name: 'Friend' }),
    env,
  );
  assert.equal(requestResult.status, 200);
  assert.deepEqual(await requestResult.json(), { status: 'pending' });

  database.devices.get(machineId).status = 'approved';
  const statusResult = await worker.fetch(
    request('/api/status?machine_id=' + machineId),
    env,
  );
  const status = await statusResult.json();
  assert.equal(status.status, 'approved');
  assert.equal(status.token.payload.machine_id, machineId);
  assert.equal(status.token.payload.expires_at - status.token.payload.issued_at, 10 * 24 * 60 * 60);
  const verificationKey = await webcrypto.subtle.importKey(
    'raw',
    publicDer.subarray(publicDer.length - 32),
    'Ed25519',
    false,
    ['verify'],
  );
  const signature = Uint8Array.from(
    Buffer.from(status.token.signature, 'base64url'),
  );
  assert.equal(
    await webcrypto.subtle.verify(
      'Ed25519',
      verificationKey,
      signature,
      new TextEncoder().encode(JSON.stringify(status.token.payload)),
    ),
    true,
  );
});

test('protects admin routes and allows the Tauri app CORS origin', async () => {
  const password = randomBytes(32).toString('base64url');
  const env = {
    DB: new MockD1(),
    ADMIN_PASSWORD: password,
  };
  const page = await worker.fetch(request('/admin'), env);
  assert.equal(page.status, 401);

  const adminHeader = 'Basic ' + Buffer.from('admin:' + password).toString('base64');
  const authenticatedPage = await worker.fetch(
    new Request('https://access.test/admin', {
      headers: { Authorization: adminHeader },
    }),
    env,
  );
  assert.equal(authenticatedPage.status, 200);
  assert.match(authenticatedPage.headers.get('Content-Security-Policy'), /frame-ancestors 'none'/);

  const status = await worker.fetch(
    new Request('https://access.test/api/status?machine_id=' + 'd'.repeat(64), {
      headers: { Origin: 'http://tauri.localhost' },
    }),
    env,
  );
  assert.equal(status.headers.get('Access-Control-Allow-Origin'), 'http://tauri.localhost');
});
