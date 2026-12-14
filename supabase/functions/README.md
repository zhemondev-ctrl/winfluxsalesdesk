# WinFlux mobile guidance

The Android client explicitly requests a draft from the `api` Edge Function at
`/functions/v1/api/public/mobile/guidance`. The function only reads the signed-in
agent's accepted contact, follow-up, visit or proposal task and assigned lead.
Both the member and contact permissions must be current. A preparation request
sends the task type and sales stage to OpenAI. Report requests also include the
agent's manually approved, de-identified note and outcome. No lead name, phone,
record identifier, access token, or CRM history field is selected for model input.
The pattern filter catches common identifiers, but cannot recognize every name or
private detail in free text. Remove them before authorizing disclosure.

Responses are drafts. The agent compares a summary against the original and
explicitly chooses whether to replace the editable note. CRM submission, manager
approval and scheduling use the existing workflow. The model has no tools or
write path. The request disables response storage with `store: false`.
The administrator must review provider retention and processing terms separately.

## Before enabling an organization

1. Confirm the project is `mrenouavnsftksxoljvq`, verify employee session and RLS
   migrations, and obtain approval for the data flow and model. Check for a
   pre-existing function named `api` before deployment to avoid overwriting routes.
2. Configure `OPENAI_API_KEY` and `WINFLUX_AI_ORGS` (comma-separated approved
   organization UUIDs) only in Edge Function secrets. Supabase provides
   `SUPABASE_URL` and `SUPABASE_ANON_KEY`. No privileged database key is needed.
   Keep gateway JWT verification enabled. Verify gateway compatibility with the
   project's JWT signing algorithm before any rollout.
3. Configure gateway quotas and provider cost controls. Six attempts per user
   per minute in a warm isolate is a local burst guard, not a distributed limit.
4. Run the synthetic checks below. An authorized administrator can then deploy
   the function and verify a controlled tenant with synthetic notes. Check denied
   sessions, expired credentials, provider outages and review controls on a device.
   No company deployment or live provider test is implied by these checks.
5. To disable assistance, remove the organization from `WINFLUX_AI_ORGS`,
   verify the route denies requests and confirm manual reports still work.

```sh
deno check supabase/functions/api/index.ts
deno lint supabase/functions
node --experimental-strip-types --test supabase/functions/tests/guidance.test.ts
```
