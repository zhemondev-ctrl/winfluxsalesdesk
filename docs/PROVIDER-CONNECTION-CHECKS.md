# Provider connection checks

The manager-only Android More screen uses the winflux-provider-check Edge Function. A valid signed-in user and active manager membership are checked using the caller's own RLS scope. No service role is used. Only the organization ID and requested check are sent. No customer records or prompts go to either provider. Requests have a small input limit, fixed provider endpoints, bounded fetch time, and no redirects.

Configure OPENAI_API_KEY or GEMINI_API_KEY only in Edge Function secrets through an authorized administrator. WINFLUX_PROVIDER_PROBES_ENABLED defaults to disabled unless explicitly set to true. Status checks report configured_not_verified rather than claiming successful connectivity. Explicit probes call model-list endpoints only; they do not generate text. A reachable result verifies that endpoint, not generation, quota, or full integration. No secrets, error bodies or provider response data are returned.

Google Calendar remains a user-reviewed Android handoff. Gmail/Drive/Calendar OAuth, AI generation with budget/rate limits, external CRM mapping, full authenticated runtime acceptance and production signing remain separate gates. Never include secrets in a public repository.
