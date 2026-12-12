# Integration readiness and optimization

## Verified scope
- Canonical candidate: release/402-backend-acceptance, Android 4.0.3, Supabase project mrenouavnsftksxoljvq.
- Database inventory: seven public tables with RLS; no deployed Edge Functions. RLS enablement is not a substitute for tenant-isolation runtime tests.
- Advisor: compromised-password protection disabled; one missing foreign-key index on wf_audit_events.actor_id; five unused indexes (retain until workload evidence supports removal).
- Native HTTPS responses bounded at 4 MiB with regression tests; large datasets need explicit pagination, not a larger arbitrary response cap.

## Integration boundaries
| Integration | Role | Release evidence needed |
|---|---|---|
| GitHub | Canonical source, CI and review | Exact commit tests and approved merge |
| Supabase | Auth, CRM, task and reporting backend | Scoped user acceptance, migration history, password protection |
| Figma | UI design reference | Design-to-implementation comparison and device accessibility |
| OpenAI / Gemini | Optional assisted summaries | Server-side adapter, minimized inputs, consent, cost limits and reviewed output |
| Google Drive / Gmail / Calendar | Optional workflow actions | Scoped OAuth, explicit action review, per-tenant credentials and sandbox acceptance |
| CRM / real estate / sales tools | Optional lead and property adapters | Deduplication, provenance, authorized data scope and reconciliation |
| Lovable / app builders | Optional development tooling | No duplicate application or database; reviewed source changes only |
| Plugin Creator | Optional reusable ChatGPT workflow | Separate plugin permission and deployment review; not native app runtime |
| Remote desktop / certificate tooling | Optional controlled verification | Authorized environment, signing certificate and physical-device acceptance |
| Analytics / Ads | Optional business analytics | Aggregate metrics and reviewed external actions; not a core runtime dependency |

Keep all optional integrations disabled by default until their server-side contracts and acceptance tests exist. Never copy connector OAuth tokens, provider secrets, employee data, or signing material into the public repository. Avoid automatic staff monitoring and unreviewed messaging. No integration is declared active merely because a ChatGPT plugin is available.

## Outstanding gates
Production source merge, exact-commit Android CI, handset acceptance, stable company signature, controlled artifact distribution, pagination and realistic workload benchmarking. No production signing or deployment is claimed by this document.
