import { test } from 'node:test';
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { advanceLead, canAccess, summarize, type Actor, type Lead } from '../src/domain.ts';
import { buildDemoServer } from '../src/demo-server.ts';
const manager: Actor = { id: 'manager', orgId: 'org-a', role: 'manager', active: true };
const sales: Actor = { id: 'sales', orgId: 'org-a', role: 'sales', active: true };
const lead: Lead = { id: 'lead-a', orgId: 'org-a', ownerId: 'sales', name: 'Synthetic', stage: 'assigned', version: 1 };
test('manager can access organization lead', () => assert.equal(canAccess(manager, lead), true));
test('sales can access own lead', () => assert.equal(canAccess(sales, lead), true));
test('cross-organization access denied', () => assert.equal(canAccess(manager, { ...lead, orgId: 'org-b' }), false));
test('unassigned sales access denied', () => assert.equal(canAccess(sales, { ...lead, ownerId: 'someone-else' }), false));
test('inactive membership denied', () => assert.equal(canAccess({ ...manager, active: false }, lead), false));
test('valid transition increments version without mutation', () => { const result = advanceLead(sales, lead, 'contacted', 1); assert.equal(result.stage, 'contacted'); assert.equal(result.version, 2); assert.equal(lead.stage, 'assigned'); });
test('stale version rejected', () => assert.throws(() => advanceLead(sales, lead, 'contacted', 0), { code: 'CONFLICT' }));
test('invalid transition rejected', () => assert.throws(() => advanceLead(sales, lead, 'qualified', 1), { code: 'INVALID_TRANSITION' }));
test('unauthorized mutation rejected', () => assert.throws(() => advanceLead({ ...sales, orgId: 'org-b' }, lead, 'contacted', 1), { code: 'FORBIDDEN' }));
test('summary excludes foreign organization', () => assert.deepEqual(summarize(manager, [lead, { ...lead, orgId: 'org-b' }]), { total: 1, qualified: 0, lost: 0 }));
test('local API smoke tests', async () => {
  const server = buildDemoServer();
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  try {
    const address = server.address();
    assert.ok(address && typeof address !== 'string');
    const url = `http://127.0.0.1:${address.port}`;
    const health = await fetch(`${url}/health`);
    assert.equal(health.status, 200);
    assert.deepEqual(await health.json(), { status: 'ok', mode: 'synthetic-demo', database: 'not-connected', productionReady: false });
    const summary = await fetch(`${url}/api/demo/summary`);
    assert.deepEqual(await summary.json(), { total: 2, qualified: 1, lost: 0 });
    assert.equal((await fetch(`${url}/missing`)).status, 404);
    assert.equal((await fetch(`${url}/api/demo/summary`, { method: 'POST' })).status, 405);
    assert.match(await (await fetch(url)).text(), /Local synthetic demo/);
  } finally { await new Promise<void>((resolve, reject) => server.close(err => err ? reject(err) : resolve())); }
});

import { BookingLedger } from '../src/booking.ts';
const makeLedger = () => new BookingLedger([
  { id: 'unit-a', orgId: 'org-a', version: 0, status: 'available' },
  { id: 'unit-b', orgId: 'org-b', version: 0, status: 'available' },
  { id: 'unit-c', orgId: 'org-a', version: 0, status: 'available' },
]);
test('booking reserves an available unit and increments version', () => {
  const result = makeLedger().reserve(manager, 'unit-a', 0, 'request-1');
  assert.equal(result.version, 1); assert.equal(result.orgId, 'org-a');
});
test('booking rejects foreign organization without exposing unit', () => {
  assert.throws(() => makeLedger().reserve(manager, 'unit-b', 0, 'request-1'), { code: 'NOT_FOUND' });
});
test('booking rejects inactive actor', () => {
  assert.throws(() => makeLedger().reserve({ ...sales, active: false }, 'unit-a', 0, 'request-1'), { code: 'FORBIDDEN' });
});
test('booking duplicate request returns same immutable result', () => {
  const ledger = makeLedger(); const first = ledger.reserve(sales, 'unit-a', 0, 'request-1');
  assert.equal(ledger.reserve(sales, 'unit-a', 0, 'request-1'), first);
  assert.equal(Object.isFrozen(first), true);
});
test('booking rejects conflicting idempotency payload', () => {
  const ledger = makeLedger(); ledger.reserve(sales, 'unit-a', 0, 'request-1');
  assert.throws(() => ledger.reserve(sales, 'unit-c', 0, 'request-1'), { code: 'IDEMPOTENCY_MISMATCH' });
});
test('booking rejects stale version and invalid request key', () => {
  const ledger = makeLedger();
  assert.throws(() => ledger.reserve(sales, 'unit-a', 1, 'request-1'), { code: 'CONFLICT' });
  assert.throws(() => ledger.reserve(sales, 'unit-a', 0, ''), { code: 'INVALID_REQUEST' });
});
test('competing process-local reservations permit only one success', async () => {
  const ledger = makeLedger();
  const outcomes = await Promise.allSettled([
    Promise.resolve().then(() => ledger.reserve(manager, 'unit-a', 0, 'request-1')),
    Promise.resolve().then(() => ledger.reserve(sales, 'unit-a', 0, 'request-2')),
  ]);
  assert.equal(outcomes.filter(x => x.status === 'fulfilled').length, 1);
  const failures = outcomes.filter(x => x.status === 'rejected');
  assert.equal(failures.length, 1); assert.equal(failures[0].reason.code, 'CONFLICT');
});

import './sales-command.test.ts';
