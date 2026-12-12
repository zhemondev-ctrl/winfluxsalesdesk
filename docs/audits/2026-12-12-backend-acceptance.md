# WinFlux 4.0.2 backend acceptance — 2026-12-12

The fresh Android rebuild targets `mrenouavnsftksxoljvq`, as recorded in FRESH-ANDROID-REBUILD.md and Config.kt. Older project references in PRODUCTION-RELEASE.md describe the legacy integration, not the fresh rebuild. Do not point this build to a different project without a reviewed migration.

The tested Android source is preserved at f997fac6121583b03d3da227fad2b16534a7bcfd. [Android CI #41](https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/48859303996) and [foundation CI #28](https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/48859304007) succeeded. This is a debug artifact, not an approved company-signed release.

Live SQL acceptance passed: manager creates lead; manager assigns task; agent accepts and submits report; manager completes; audit events persist within the test transaction; stale version is rejected; unaffiliated identity cannot read task. Synthetic tenant and identities are rolled back. Reusable test: supabase/tests/rollback_workflow_acceptance.sql.

Release gates remain:
- Review and merge the intended fresh source to main; preserve historical tested refs.
- Provision approved employee accounts securely; do not publish credentials or personal data.
- Run actual handset login, task/report sync, permission and network tests.
- Enable or assess compromised-password protection.
- Finish required missing integrations and verify feature scope against acceptance criteria.
- Require approved company signing identity, reviewed evidence, controlled internal distribution and post-install verification. Repository is public; assess restricted distribution before uploading company-specific artifacts.

No production signing, distribution, employee provisioning, or production deployment has been performed by this audit. No live customer records were changed.
