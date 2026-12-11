# Production release evidence and acceptance

## Current scope and limits (2026-12-11)
Native CRM, report filtering, analytics, aggregate CSV, consent-based foreground lead-specific call-log detection and synthetic booking tests are present in the integration branch. v3.0.12 debug APK passed; v3.0.13 initial compile failed (setter name collision), corrected in 6069059fbddd8e465a19fad392e38c5a7050a619. Current commit needs CI. This is not a deployment record. No production DB changes have been made. The authorized backend is jiltgrsdszzmnmfylkxe; the connected wfsnehebhvygwbtzteys is not interchangeable.

## Before approving a production rollout
- [ ] CI pass for exact release commit; review test results and Android lint.
- [ ] Intended Supabase project access, verified current schema/RPC contracts, RLS and negative cross-role tests on approved staging/test accounts.
- [ ] Company handset acceptance: install/update, employee PIN change/expiry, session refresh, assigned lead, dialler, grant/deny/revoke restricted permission, foreground return with matching/no matching record, explicit selection and report submission, duplicate report retry, AI unavailable and follow-up.
- [ ] Runtime network loss/reconnect; persistent offline queue is not implemented and must not be claimed.
- [ ] Web CRM publication/manager workflows, real property booking and new provider integrations remain open; synthetic booking is not production persistence.
- [ ] Confirm company consent/disclosure and supported handset installation policy. No hidden monitoring, full-history transfer or audio capture.
- [ ] Approved company signing identity and certificate fingerprint, install-over-existing upgrade test, secure distribution and rollback plan.
- [ ] Operations owner signs off on evidence and release scope. No real customer data in test logs or public artifacts.

## Signed candidate workflow
Configure the GitHub production environment with reviewers and deployment branch restrictions. Put WINFLUX_KEYSTORE_BASE64, WINFLUX_KEYSTORE_PASSWORD, WINFLUX_KEY_ALIAS, WINFLUX_KEY_PASSWORD in environment secrets, and WINFLUX_SIGNING_CERT_SHA256 (64 hex digits, no colons) in environment variables. Never publish private key material. Use the existing authorized company certificate, not a throwaway substitute. Ensure repository/artifact access is appropriate for internal company distribution. After reviewed PR merge, manually dispatch Company signed release candidate from main with the acceptance-evidence URL. The URL is recorded, not independently authenticated by CI; the reviewers must verify its contents. The workflow requires signing material, runs tests/lint, verifies expected certificate, permissions and checksum, and uploads a candidate. It does not install to handsets or declare the release deployed. Perform approved managed distribution and actual post-install smoke testing before marking production complete. Keep the previous signed APK and rollback plan.

No environment settings, credentials, production signing, distribution or acceptance sign-off were created by this commit.

## Verified baseline, 11 December 2026
Commit df1903135e003d4351b9029351773e9438f79971 passed Android run 48792872716 and foundation run 48792872634. Production target jiltgrsdszzmnmfylkxe denied project access during release preflight; only wfsnehebhvygwbtzteys is visible. Do not substitute projects. Draft PR #3 targets main and requires reviewed acceptance. No production dispatch or deployment is authorized by CI success alone.
