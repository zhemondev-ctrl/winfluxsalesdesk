import { env } from "node:process";
import { guidance } from "./guidance.server.ts";

// Reuse the handler so its burst limiter spans requests in each server instance.
// Never fall back to the web application's default database or a service key.
export const handleGuidance = guidance({
  url: env["WINFLUX_SUPABASE_URL"] ?? "",
  publicKey: env["WINFLUX_SUPABASE_PUBLIC_KEY"] ?? "",
  providerKey: env["OPENAI_API_KEY"] ?? "",
  orgs: (env["WINFLUX_AI_ORGS"] ?? "").split(",").map((value) => value.trim()),
});
