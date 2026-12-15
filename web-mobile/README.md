# WinFlux mobile guidance

Android sends an explicit POST to `https://trendflux.space/api/public/mobile/guidance`
with the employee bearer token. The Android app sends no API key to this endpoint.
The TanStack Start route and its server modules are supplied here for review in the
separately maintained web application. They are not deployed by Android CI.
There is no second Edge Function entry point. If the route is unavailable, manual
reports remain usable.

The web server checks the current user with Supabase Auth and reads only the
agent's accepted contact, follow-up, visit or proposal task and assigned lead
under the employee's own session. Both membership and contact permission
must be current. Preparation sends the task type and sales stage to OpenAI.
Report drafts also use the reviewed note and outcome. The endpoint excludes
CRM identifiers from model input. The pattern filter cannot recognize every
private detail in free text. Remove names and sensitive data before submission.

The agent checks a summary against the original and chooses whether to apply
it. The model has no tools or write access. The request sets `store: false`.
The administrator must review provider retention and processing terms separately.

## Rollout in the authorized web app

1. Confirm control of the configured web origin. Integrate the three files under
   `web-mobile/src/` at the corresponding paths under the web application's
   `src/`. Confirm that the path is available first. Regenerate the TanStack route
   tree via the web app build. Keep dynamic server imports to avoid bundling secrets.
2. Supply server environment variables `WINFLUX_SUPABASE_URL` (exactly
   `https://mrenouavnsftksxoljvq.supabase.co`), `WINFLUX_SUPABASE_PUBLIC_KEY`
   (publishable only), `OPENAI_API_KEY`, and `WINFLUX_AI_ORGS` (comma-separated
   approved organization UUIDs). Never substitute a privileged database key.
   Never send credentials to the Android build or commit them. Restart the server
   after configuration changes.
3. Reconcile the hosted CRM session rules, require HTTPS, disable request-body
   and Authorization logging, approve the model and data flow, and set gateway
   quotas and provider spend limits. The six-request guard is per warm process.
4. Run the synthetic tests below. Verify the actual route in staging using approved
   test identities, redacted notes, expiry, provider outages and denied tenants.
   Run the web build and device acceptance before enabling the organization.
5. Remove the organization from the allowlist and restart the server to disable
   assistance. Confirm denial and manual report availability.

```sh
node --experimental-strip-types --test web-mobile/tests/guidance.test.ts
deno check web-mobile/src/lib/mobile-guidance.server.ts web-mobile/tests/guidance.test.ts
```
