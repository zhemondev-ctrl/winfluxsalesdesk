# Lean release matrix

One CRM database, one role-aware command interface, one reviewed AI path. Avoid duplicate dashboard modules, automated staff scoring, background monitoring, unreviewed messaging, speculative forecasts, and unnecessary services.

| Priority | Scope | Evidence or gate |
|---|---|---|
| P0 | Auth, central lead intake, validated assignment | Existing native assigned CRM; manual/CSV preview only. Target project access denied. Server persistence and RLS acceptance required. |
| P1 | Tasks, follow-up, dialer, reports | Native reports and follow-up available; command ledger synthetic. Live task API and device tests required. |
| P2 | AI summary, audit, automation | Existing reviewed AI coaching; synthetic audit and reminder preview. Trusted backend, durable events and outbox required. |
| P3 | Property, visits, verified sales | Local property draft, synthetic deal gate. Authoritative booking and receipt verification required. |
| P4 | Training, marketing, client portal | Figma prototype and operational SOP; live access controls and integration not verified. |
| P5 | Advanced intelligence | Deferred until verified event baseline; not a release dependency. |

Figma has 36 design screens; consolidate navigation into core manager and agent tabs and keep client access separate. Do not imply prototype links are authenticated or live.

Release gates: exact commit CI; approved backend identity; test tenant RLS/RBAC and auth; device acceptance; stable company signing; controlled rollout and rollback; post-install smoke tests. All unresolved gates block a production-ready claim.

Evidence: https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/48792872716 ; https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/48792872634 ; https://github.com/zhemondev-ctrl/winfluxsalesdesk/pull/3 ; https://www.figma.com/design/k9D4UxwaateMILOD4ZVLgl .

No live database migration, production merge, signing credential or deployment performed by this change.
