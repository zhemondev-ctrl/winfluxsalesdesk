// Read-only provider checks; never send customer data, generate text, or return credentials.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), {
  status, headers: { "content-type": "application/json", "cache-control": "no-store" }
});
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const providerConfig = {
  openai: { secret: "OPENAI_API_KEY", endpoint: "https://api.openai.com/v1/models" },
  gemini: { secret: "GEMINI_API_KEY", endpoint: "https://generativelanguage.googleapis.com/v1beta/models?pageSize=1" },
} as const;
type Provider = keyof typeof providerConfig;
type Check = "not_configured" | "configured_not_verified" | "probe_disabled" | "reachable" | "rejected" | "rate_limited" | "unavailable";
async function readSmall(req: Request): Promise<Record<string, unknown>> {
  const reader = req.body?.getReader();
  if (!reader) throw new Error("missing body");
  const chunks: Uint8Array[] = [];
  let size = 0;
  try {
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      size += value.length;
      if (size > 1024) { await reader.cancel(); throw new Error("body too large"); }
      chunks.push(value);
    }
  } finally { reader.releaseLock(); }
  const bytes = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.length; }
  const body = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes));
  if (!body || typeof body !== "object" || Array.isArray(body)) throw new Error("invalid body");
  return body;
}
function hasSecret(provider: Provider): boolean {
  return Boolean(Deno.env.get(providerConfig[provider].secret)?.trim());
}
async function probe(provider: Provider): Promise<Check> {
  const config = providerConfig[provider];
  const key = Deno.env.get(config.secret)?.trim();
  if (!key) return "not_configured";
  if (Deno.env.get("WINFLUX_PROVIDER_PROBES_ENABLED") !== "true") return "probe_disabled";
  try {
    const headers: Record<string, string> = provider === "openai"
      ? { authorization: "Bearer " + key } : { "x-goog-api-key": key };
    const res = await fetch(config.endpoint, { method: "GET", headers, redirect: "error", signal: AbortSignal.timeout(8000) });
    await res.body?.cancel();
    if (res.ok) return "reachable";
    if (res.status === 429) return "rate_limited";
    if ([400,401,403].includes(res.status)) return "rejected";
    return "unavailable";
  } catch { return "unavailable"; }
}
Deno.serve(async (req) => {
  if (req.method !== "POST") return reply(405, { error: "method_not_allowed" });
  const authorization = req.headers.get("authorization") || "";
  if (!/^Bearer [A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(authorization) || authorization.length > 8192) return reply(401, { error: "authentication_required" });
  let body: Record<string, unknown>;
  try { body = await readSmall(req); } catch { return reply(400, { error: "invalid_body" }); }
  const { org_id, action, provider } = body;
  if (typeof org_id !== "string" || !uuid.test(org_id) ||
      (action !== "status" && action !== "probe") ||
      (action === "probe" && provider !== "openai" && provider !== "gemini")) return reply(400, { error: "invalid_request" });
  const url = Deno.env.get("SUPABASE_URL"), key = Deno.env.get("SUPABASE_ANON_KEY") || Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  if (!url || !key) return reply(503, { error: "backend_unavailable" });
  try {
    const headers = { apikey: key, authorization, accept: "application/json" };
    const auth = await fetch(url + "/auth/v1/user", { headers, redirect: "error", signal: AbortSignal.timeout(8000) });
    if (!auth.ok) { await auth.body?.cancel(); return reply(auth.status >= 500 ? 503 : 401, { error: "authentication_unavailable" }); }
    const user = await auth.json();
    if (typeof user.id !== "string" || !uuid.test(user.id)) return reply(401, { error: "authentication_required" });
    const query = new URLSearchParams({ select: "role", org_id: "eq." + org_id, user_id: "eq." + user.id, active: "eq.true", role: "eq.manager", limit: "1" });
    const member = await fetch(url + "/rest/v1/wf_members?" + query.toString(), { headers, redirect: "error", signal: AbortSignal.timeout(8000) });
    if (!member.ok) { await member.body?.cancel(); return reply(503, { error: "membership_unavailable" }); }
    const rows = await member.json();
    if (!Array.isArray(rows) || rows.length !== 1 || rows[0]?.role !== "manager") return reply(403, { error: "access_denied" });
    const status = (p: Provider): Check => hasSecret(p) ? "configured_not_verified" : "not_configured";
    if (action === "status") return reply(200, { openai: status("openai"), gemini: status("gemini"), probes_enabled: Deno.env.get("WINFLUX_PROVIDER_PROBES_ENABLED") === "true" });
    const selected = provider as Provider;
    return reply(200, { provider: selected, status: await probe(selected) });
  } catch { return reply(503, { error: "backend_unavailable" }); }
});
