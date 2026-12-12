# WinFlux Growth Command Hub — delivery roadmap

## North star
Verified next actions on eligible assigned leads, timely follow-up completion and confirmed site visits. Track submitted business activity only, not personal phone usage.

## Current increment (3.0.15)
- Hub shortcuts to assigned leads, properties, business dialer and analytics.
- Bounded UTF-8 CSV import preview, consent acknowledgement, visible-lead deduplication, masked preview and manager-only equal-share allocation simulation.
- Reuse existing after-call voice dictation and server-backed AI coaching; make transcript review explicit, guard delayed results and cap note size.
- In-app assigned-lead chooser opens the system dialer with user confirmation; no new recording, call or surveillance permissions.
- Existing property draft workspace remains session-only.

## Next increments (not implemented)
1. Secure backend: resolve configured project mismatch; inventory tenant roles, session enforcement and existing schema. Build staging import jobs with private storage, validated MIME, file size limits, parser sandbox, source provenance, per-row errors, duplicate candidates, consent and expiry. Support CSV, XLSX, PDF text and images with OCR; human confirmation before creating contacts. No personal contacts by default.
2. Distribution: server-side authorized manager commit, eligibility/capacity, tenant isolation, transactional row locks, idempotency, audit and reversible reassignment; no automatic outbound calls.
3. AI summary: source-linked draft from authorized CRM notes, explicit review, no invented facts, redaction, model access controls, per-tenant retention; voice notes are post-call user dictation, not covert capture.
4. UI redesign: Figma command hub, central lead import/mapping/review, manager allocation, dialer and voice-note review, property and marketing approvals, separate invite-only client portal. Accessible contrast, Bengali/English, loading/empty/error and stale states.
5. Growth: listing catalog, visits/deal milestones, attribution by authorized channel, human-approved marketing, Calendar and Ciarem adapters, portal access expiry/revoke. Aggregate metrics and avoid exposing internal notes.
6. Release: tests for parser limits, duplicate imports, tenant isolation, role escalation, stale sessions, device flows, Android signature, rollback and backup. No production certification until all gates pass.

## Proposed release metrics
- Follow-up completion: completed due tasks / eligible due tasks.
- Lead progression: unique eligible leads advancing stage / unique eligible leads contacted.
- Visit conversion: completed confirmed visits / confirmed scheduled visits.
- Guardrails: duplicate committed imports, unauthorized access tests, unreviewed AI drafts, failed sync events.
Use verified server events, define timezone and deduplication, report denominators and missingness. Targets require measured baseline.
