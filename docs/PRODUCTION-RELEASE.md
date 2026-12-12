# WinFlux Sales Desk 4.0.3 — current release procedure

Current authorized backend: mrenouavnsftksxoljvq. Do not substitute legacy projects. The active Android entry point uses FreshWinFlux; historical branches with other backend IDs or features are not the current release specification.

Verified baseline: commit 0972164be56cf74bd7dc7f13fedbdea44b2257ae, Android runs #58 and #59 and foundation #40 passed. Run #59 artifact is a debug-signed testing package, not the company release. Current live database checks on 2026-12-12: all 7 public tables have RLS, anonymous reads/writes and authenticated direct writes are denied, all 6 wf_* public RPCs deny anonymous execution, security/performance/health checks completed with no reported critical findings and one warning (leaked-password protection disabled). This is not a penetration test or complete role-based runtime acceptance.

The current patch distinguishes confirmed writes from failed refreshes, guides users to reconcile uncertain writes, clears workspace data on access failures, and preserves encrypted pending reports. It requires fresh CI and real-device validation.

## Core release acceptance

- Confirm the exact candidate commit passes CI and review test artifacts.
- Test provisioned manager and agent on an authorized handset: sign-in, lead creation, assignment, acceptance, consent-based dialer handoff, own after-call note, report submission/review, follow-up, refresh, logout and expired session. Test network loss, uncertain save, encrypted pending report retry and access denial. Use synthetic records. No background call monitoring, call log access, or customer audio capture.
- Verify role/tenant isolation and the scoped metrics RPC against approved test accounts. Check data migration consistency and the leaked-password protection setting.
- Optional provider probes are manager-only and default-disabled. They do not generate text. Verify server-side secrets and live provider connectivity before enabling any external AI features. Calendar is a native user-reviewed handoff, not Google Workspace OAuth. No customer data is sent to the provider checker. Full AI, Google OAuth and external CRM are separate unreleased scope.
- Review usability and onboarding; document support contact and approved pilot users without posting personal information or credentials to this public repository.
- Obtain reviewed acceptance evidence and operations approval before signing and controlled distribution.

## Company-signed candidate

Configure GitHub production environment with reviewers and deployment branch restrictions. Configure approved company signing credentials as environment secrets: WINFLUX_KEYSTORE_BASE64, WINFLUX_KEYSTORE_PASSWORD, WINFLUX_KEY_ALIAS, WINFLUX_KEY_PASSWORD. Set environment variable WINFLUX_SIGNING_CERT_SHA256 (64 hex digits). Never publish private key material. Verify existing signing identity and install-over-existing compatibility. Review and merge the release PR, then dispatch Company signed release candidate from main with the reviewed acceptance-evidence URL. The workflow verifies certificate, permissions and checksum, and uploads a signed candidate. It does not automatically distribute or install it. Use authorized restricted distribution, a pilot and verified post-install smoke tests. Retain rollback plan and last approved signed APK.

No signing secrets, credential values, runtime acceptance sign-off, rollout, or new production configuration were established by this source patch.
