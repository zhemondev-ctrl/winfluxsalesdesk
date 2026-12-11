import { createServer } from 'node:http';
import { pathToFileURL } from 'node:url';
import { summarize, type Actor, type Lead } from './domain.ts';

// Synthetic-only demonstration. This is not authentication or a production API.
const actor: Actor = { id: 'demo-manager', orgId: 'demo-org', role: 'manager', active: true };
const leads: readonly Lead[] = [
  { id: 'l1', orgId: 'demo-org', ownerId: 'demo-sales', name: 'Sample lead A', stage: 'new', version: 1 },
  { id: 'l2', orgId: 'demo-org', ownerId: 'demo-sales', name: 'Sample lead B', stage: 'qualified', version: 1 },
  { id: 'l3', orgId: 'other-demo-org', ownerId: 'demo-sales', name: 'Excluded sample', stage: 'lost', version: 1 },
];
export function buildDemoServer() {
  return createServer((req, res) => {
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Content-Security-Policy', "default-src 'none'; frame-ancestors 'none'");
    const send = (status: number, data: unknown) => {
      res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify(data));
    };
    if (req.method !== 'GET') { res.setHeader('Allow', 'GET'); return send(405, { error: 'METHOD_NOT_ALLOWED' }); }
    if (req.url === '/health') return send(200, { status: 'ok', mode: 'synthetic-demo', database: 'not-connected', productionReady: false });
    if (req.url === '/api/demo/summary') return send(200, summarize(actor, leads));
    if (req.url === '/') {
      const stats = summarize(actor, leads);
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
      return res.end(`<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>WinFlux Sales Desk</title></head><body><main><h1>WinFlux Sales Desk</h1><p>Local synthetic demo. Not connected to production.</p><h2>Sales overview</h2><dl><dt>Leads</dt><dd>${stats.total}</dd><dt>Qualified</dt><dd>${stats.qualified}</dd><dt>Lost</dt><dd>${stats.lost}</dd></dl><p><a href="/health">Health status</a> | <a href="/api/demo/summary">Summary API</a></p></main></body></html>`);
    }
    return send(404, { error: 'NOT_FOUND' });
  });
}
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const server = buildDemoServer();
  server.on('error', err => { console.error(err.message); process.exitCode = 1; });
  server.listen(3000, '127.0.0.1', () => console.log('Synthetic demo: http://127.0.0.1:3000'));
}
