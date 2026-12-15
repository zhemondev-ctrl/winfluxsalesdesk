import { test } from "node:test";
import assert from "node:assert/strict";
import { guidance } from "../src/lib/guidance.server.ts";

const org = "11111111-2222-3333-4444-555555555555";
const task = "22222222-2222-3333-4444-555555555555";
const user = "33333333-2222-3333-4444-555555555555";
const lead = "44444444-2222-3333-4444-555555555555";
const config = {
  url: "https://mrenouavnsftksxoljvq.supabase.co",
  publicKey: "test-public",
  providerKey: "test-provider",
  orgs: [org],
};
const base = { org, task, language: "en", reviewed: true, mode: "prepare" };
const report = { ...base, mode: "report", note: "Requested a visit.", outcome: "connected" };
function request(data: object = base, token = "Bearer test-agent") {
  return new Request("https://test.invalid/api/public/mobile/guidance", {
    method: "POST",
    headers: { Authorization: token, "Content-Type": "application/json" },
    body: JSON.stringify(data),
  });
}

function fixture(overrides: Record<string, unknown> = {}, settings = config) {
  const calls: Request[] = [];
  const routes: Record<string, unknown> = {
    "/auth/v1/user": { id: user, app_metadata: {} },
    "/rest/v1/wf_members": [{ role: "agent" }],
    "/rest/v1/wf_tasks": [{ lead_id: lead, kind: "contact" }],
    "/rest/v1/wf_leads": [{ stage: "assigned" }],
    "/v1/responses": {
      status: "completed",
      output: [{
        type: "message",
        content: [{
          type: "output_text",
          text: JSON.stringify({
            preparation: "Ask for permission.",
            summary: "Visit requested.",
            follow_up: "Check availability.",
          }),
        }],
      }],
    },
    ...overrides,
  };
  const handle = guidance(settings, (input, init) => {
    const call = new Request(input, init);
    calls.push(call);
    const reply = routes[new URL(call.url).pathname];
    if (reply instanceof Error) return Promise.reject(reply);
    return Promise.resolve(reply instanceof Response ? reply : Response.json(reply));
  });
  return { calls, handle };
}

test("prep is limited to workflow fields and each query uses caller authorization", async () => {
  const { handle, calls } = fixture();
  const response = await handle(request());
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(await response.json(), {
    review_required: true,
    preparation: "Ask for permission.",
  });
  assert.equal(calls.length, 5);
  for (const call of calls.slice(0, 4)) {
    assert.equal(call.method, "GET");
    assert.equal(new URL(call.url).origin, config.url);
    assert.equal(call.headers.get("authorization"), "Bearer test-agent");
    assert.equal(call.headers.get("apikey"), config.publicKey);
    assert.equal(call.redirect, "error");
  }
  for (const call of calls.slice(1, 4)) {
    assert.equal(new URL(call.url).searchParams.get("org_id"), "eq." + org);
  }
  assert.ok(calls[1].url.includes("active=eq.true") && calls[1].url.includes("user_id=eq." + user));
  assert.ok(calls[2].url.includes("id=eq." + task) && calls[2].url.includes("status=eq.accepted"));
  assert.ok(
    calls[3].url.includes("id=eq." + lead) && calls[3].url.includes("contact_permitted=eq.true"),
  );
  for (const call of calls.slice(2, 4)) assert.ok(call.url.includes("owner_id=eq." + user));
  const provider = calls[4];
  assert.equal(provider.url, "https://api.openai.com/v1/responses");
  assert.equal(provider.headers.get("authorization"), "Bearer test-provider");
  assert.equal(provider.redirect, "error");
  const payload = await provider.json();
  assert.deepEqual(JSON.parse(payload.input), { stage: "assigned", kind: "contact" });
  assert.equal(payload.store, false);
  assert.equal(payload.tools, undefined);
});

test("report returns drafts, honors refusals and never schedules contact", async () => {
  const { handle, calls } = fixture();
  const result = await handle(request({ ...report, outcome: "declined" }));
  assert.deepEqual(await result.json(), {
    review_required: true,
    summary: "Visit requested.",
    follow_up: "Respect the refusal. Do not contact again.",
  });
  assert.deepEqual(JSON.parse((await calls[4].json()).input), {
    stage: "assigned",
    kind: "contact",
    note: report.note,
    outcome: "declined",
  });
  assert.equal(calls.length, 5);
});

test("rejects unapproved tenant, unreviewed input, identifiers, oversized payloads and forged roles before egress", async () => {
  const { handle, calls } = fixture();
  assert.equal((await handle(request(base, ""))).status, 401);
  assert.equal((await handle(request({ ...base, org: user }))).status, 403);
  for (
    const data of [
      { ...base, role: "agent" },
      { ...base, note: "unexpected" },
      { ...report, reviewed: false },
      { ...report, note: "x".repeat(18000) },
      { ...report, note: "test@example.invalid" },
      { ...report, note: "+৮৮ ০১২৩৪৫৬৭৮৯" },
      { ...report, note: "https://test.invalid" },
      { ...report, outcome: "approved" },
      { ...base, task: task + "&org_id=eq." + org },
    ]
  ) assert.equal((await handle(request(data))).status, 400);
  assert.equal(calls.length, 0);
});

test("wrong project or missing provider key disables guidance", async () => {
  for (
    const settings of [{ ...config, url: "https://other.invalid" }, { ...config, providerKey: "" }]
  ) {
    const { handle, calls } = fixture({}, settings);
    assert.equal((await handle(request())).status, 503);
    assert.equal(calls.length, 0);
  }
});

test("expired, anonymous, restricted, non-agent, cross-tenant, reassigned or closed records never reach provider", async () => {
  for (
    const [route, data] of [
      ["/auth/v1/user", new Response("", { status: 401 })],
      ["/auth/v1/user", { id: user, is_anonymous: true }],
      ["/auth/v1/user", { id: user, app_metadata: { wf_must_change_password: true } }],
      ["/rest/v1/wf_members", []],
      ["/rest/v1/wf_members", [{ role: "client" }]],
      ["/rest/v1/wf_members", [{ role: "manager" }]],
      ["/rest/v1/wf_tasks", []],
      ["/rest/v1/wf_tasks", [{ lead_id: lead, kind: "training" }]],
      ["/rest/v1/wf_leads", []],
      ["/rest/v1/wf_leads", [{ stage: "closed" }]],
    ] as const
  ) {
    const { handle, calls } = fixture({ [route]: data });
    assert.equal((await handle(request(report))).status, data instanceof Response ? 401 : 403);
    assert.ok(calls.every((call) => call.method === "GET"));
  }
});

test("provider refusal, incomplete replies, network and malformed responses fail without exposing details", async () => {
  for (
    const failure of [
      new Error("private"),
      new Response("private", { status: 500 }),
      { status: "incomplete" },
      { status: "completed", output: [{ type: "message", content: [{ type: "refusal" }] }] },
      {
        status: "completed",
        output: [{ type: "message", content: [{ type: "output_text", text: "{}" }] }],
      },
    ]
  ) {
    const { handle } = fixture({ "/v1/responses": failure });
    const response = await handle(request());
    assert.equal(response.status, 502);
    assert.deepEqual(await response.json(), {});
  }
});

test("per-isolate burst throttle stops duplicate provider requests", async () => {
  const { handle, calls } = fixture();
  for (let i = 0; i < 6; i++) assert.equal((await handle(request())).status, 200);
  assert.equal((await handle(request())).status, 429);
  assert.equal(calls.filter((call) => call.method === "POST").length, 6);
});

test("a direct Edge Function route cannot invoke the web guidance handler", async () => {
  const { handle, calls } = fixture();
  const oldRoute = new Request(config.url + "/functions/v1/api/public/mobile/guidance", {
    method: "POST",
    headers: { Authorization: "Bearer synthetic", "Content-Type": "application/json" },
    body: JSON.stringify(base),
  });
  assert.equal((await handle(oldRoute)).status, 404);
  assert.equal(calls.length, 0);
});

test("server entry point does not use the web app default database when unconfigured", async () => {
  const { env } = await import("node:process");
  const previous = env["WINFLUX_SUPABASE_URL"];
  delete env["WINFLUX_SUPABASE_URL"];
  try {
    const { handleGuidance } = await import("../src/lib/mobile-guidance.server.ts");
    const response = await handleGuidance(request());
    assert.equal(response.status, 503);
    assert.deepEqual(await response.json(), {});
  } finally {
    if (previous !== undefined) env["WINFLUX_SUPABASE_URL"] = previous;
  }
});
