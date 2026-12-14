import { guidance } from "./guidance.ts";

Deno.serve(guidance({
  url: Deno.env.get("SUPABASE_URL") ?? "",
  publicKey: Deno.env.get("SUPABASE_ANON_KEY") ?? "",
  providerKey: Deno.env.get("OPENAI_API_KEY") ?? "",
  orgs: (Deno.env.get("WINFLUX_AI_ORGS") ?? "").split(",").map((value) => value.trim()),
}));
