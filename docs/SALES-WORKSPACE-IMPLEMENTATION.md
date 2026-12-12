# Sales workspace interface implementation

The active application entry point is FreshWinFlux, not the legacy WinFluxApp. Keep the existing navy/champagne palette and role-scoped Supabase workflow.

- Add searchable visible leads, open/due/all task queues and priority counters; all counters are limited to loaded authorized records, not total organization KPIs.
- Show deadlines in device local time and offer quick follow-up choices.
- Add explicit calendar handoff for future actionable task deadlines. The user chooses and saves the event in their calendar app; only a generic title and time are shared. No new permissions, customer details, automatic external writes or calendar-sync claim.
- Preserve current membership checks, encrypted report outbox, and reviewed report workflow.
- Unit tests cover overdue/24-hour boundary, excluded statuses, invalid timestamps and lead search.

Remaining: physical device UX/accessibility acceptance, verified revenue and full pipeline data model, paginated server analytics, provider-specific AI/Google/CRM OAuth adapters, production signing and controlled deployment. Do not claim a runtime integration from a ChatGPT connector alone.
