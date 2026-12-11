# WinFlux Sales Desk — release gates
This Android-first CRM repository is a fresh implementation target. The audit kit is not application source or a release.
| Gate | Evidence required |
| --- | --- |
| Repository | exact source commit, complete tree, reviewed changes |
| Database | authenticated access to correct project, catalog audit, verified RLS and grants |
| Documents | authorized folder inventory and review of any documents present |
| IAM | real JWT tests for active membership, tenant and record scope, privilege escalation denial |
| Booking | concurrency and idempotency tests |
| Finance | transactional reconciliation and maker-checker tests |
| Android | exact-commit build, signed artifact, authenticated physical-device UAT |
| Recovery | tested restore and rollback |
| Production | approved release, deployment evidence and authenticated smoke tests |
Mark PASS only against observed evidence. Missing evidence is NOT TESTED or BLOCKED. Never upload credentials, audit outputs or customer data to this public repository. Keep legacy CRM separate until an explicit, reviewed migration plan exists.
