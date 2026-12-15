# WinFlux AI 4.0.3 (50) · internal release controls

**Hold distribution.** Target Winstone Properties Ltd. employees. PR [#9](https://github.com/zhemondev-ctrl/winfluxsalesdesk/pull/9) integrates `ci/android-bundle-readiness` into `feat/unified-salesdesk`. The reviewed starting point was 50db91e, two commits ahead of 0ac94eb. Its successful [bundle run](https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/49039209648) only covers the original CI change. Consult the PR checks for the exact revision under review.

## Implementation and acceptance matrix

| Area | Implemented in this tree | Remaining proof |
|---|---|---|
| Identity | Supabase password grant, employee alias or work email, admin flag for mandatory rotation, sign in again, active organization selection, session expiry and local sign-out | Verify real onboarding status, approval and alias ownership with administrator. Test revoked and expired sessions in hosted Auth. |
| Workspace | Bengali and English, role navigation, themed launcher and launch screen, inset handling, loading, empty, retry, read failures separate from write receipts | Check TalkBack, font scaling, rotation, background, no network and low memory on API 26 and 35. Drafts are memory only. |
| Leads and calls | Manager lead intake, explicit contact permission, active agent roster, versioned assignments, ownership and permission recheck before ACTION_DIAL | Authorized handset test with synthetic number. No background or private call collection. |
| Work | Agent acceptance, editable self-dictation, reviewed report, explicit manager approval or revision, follow-up created atomically on approval in proposed migration | Verify speech service disclosure, consent withdrawal, delayed approval, retry and reconnect in staging. |
| Inventory and reporting | Available property creation, visible inventory, guarded stage changes, visible pipeline and report counts, manager audit events | Verify new RPCs on compatible schema. Lists limited to 100. No financial close, payment or booking verification implemented. |
| AI | Server-only provider key, current employee and task checks, explicit redaction confirmation, editable drafts, optional manual path | [Enablement checklist](../web-mobile/README.md), provider approval, gateway limits and live controlled tenant test. No bulk export or automatic write. |
| Packaging | Isolated debug package, unsigned release APK and AAB, checksum and permission checks, protected signing workflow | Exact-commit CI, protected reviewer settings, authorized signing identity, device acceptance and internal release authorization. |

## Security review and database rollout

On 2026-12-14 the project metadata for `mrenouavnsftksxoljvq` showed RLS on all seven public wf_* tables, no anonymous table SELECT or public wf_* RPC execution by anon, and no direct authenticated INSERT, UPDATE or DELETE on those tables. One private bucket had one owner-read policy for employee profiles with active membership. These checks do not exercise user sessions or uploads. Security Advisor flagged leaked password protection and an RLS table without a policy. Confirm the former with the Auth administrator and review intended deny-by-default access before rollout.

The hosted history had seven additional migration versions after the checked-in December 11 roster, including onboarding approval, service-only provisioning, metrics and private storage. **Do not push the local migration history onto production.** The new property and stage RPCs were absent from the authenticated catalog during review. The local employee flag never grants membership or completes the service-only approval workflow.

1. Have the project administrator reconcile the seven intervening migrations with the protected staging copy and compare helper signatures and grants. Review Auth trigger compatibility and existing approval flow. Confirm backup and restore before any application. No password data, customer rows or signing keys belong in evidence.
2. Apply both December 14 files in order in an approved staging transaction. Stop on drift. Reload PostgREST schema. Verify active session checks with hosted JWT claims and database grants, the report relationship, employee roster and supervisor approval. Test two tenants with manager, agent, inactive and client fixtures. Verify denial of direct writes, unauthorized storage access and stale session reuse.
3. Test the approved tenant's temporary password, real password change, sign-out and fresh sign-in. Verify that unapproved employees still cannot read CRM data. Check the same account on two devices after rotation and revocation. Do not provision staff from test fixtures.
4. Verify the exact approved schema before enabling clients. Do not enable AI until the separate approvals and provider tests pass.

## Build and release

The original PR only validated a debug APK and unsigned AAB. The companion native workflow could use the company key in a debug job. This revision isolates debug identity, removes signing credentials from Gradle and PR jobs, tests SQL and AI contracts, and verifies APK metadata, permissions and signing separately. Never distribute a debug or unsigned artifact to staff.

- Run the [build and tests](../android-direct/README.md). Require successful checks for the exact integrated source, independent code review, and reviewed runtime evidence. Do not treat a successful older run as coverage of a new commit.
- Configure the GitHub production environment with required company reviewers, prevent self-review, restrict deployments to main and restrict artifact readers. Use only environment secrets WINFLUX_KEYSTORE_BASE64, WINFLUX_KEYSTORE_PASSWORD, WINFLUX_KEY_ALIAS and WINFLUX_KEY_PASSWORD and environment variable WINFLUX_SIGNING_CERT_SHA256 (64 hex digits, no colons). Remove any obsolete repository-level signing secrets through the administrator.
- After approved integration to main and authorized signing approval, manually run Company signed release candidate from main with an internal HTTPS evidence URL free of secrets. Reviewers must validate the contents. CI checks the input format only. The signing job checks source, hashes and pinned certificate, signs both formats, verifies APK and JAR signatures and compares APK metadata. No automatic deployment or Play upload.
- Verify the recorded SHA-256 and certificate before installing the approved APK on a managed pilot handset. Test clean install, upgrade over the last company release, manager and agent cases above, invalid credentials, duplicate submissions, network loss and logout. Record exact artifact, OS and handset, date, operator and results. Obtain separate distribution approval before a staged internal rollout.
- Stop rollout on access leaks, signature mismatch, crash loops, lost or duplicated reports or failed login. Disable AI routing separately if necessary. Preserve audit evidence and the last known-good signed package. Prefer a same-key, higher-version rebuild of known-good code over uninstall or forced downgrade. Retest compatibility with the retained database, reconcile writes, and require DBA approval for any restore. Never reset live data as a client rollback.

## Follow-up decision · hold

The repository is public and GitHub listed no environments at the follow-up check.
The default branch did not contain the candidate workflow. Neither an open PR
nor a successful build authorizes a release. The GitHub artifact workflow now
requires a private release repository to prevent public access to signed packages.
No visibility or admin settings were changed. An administrator may instead
choose an approved private signing and distribution system with equivalent
controls. Do not place production secrets on the public repository.

The candidate job checks the production reviewer rule, prevention of self-review,
current main revision, a successful native emulator step for that same revision,
and independent approval for the workflow run. Missing metadata or API permissions
stop the workflow. Verify the repository plan supports environment protection
and the token can read it. Run `python3 android-direct/scripts/test-release-gates.py`
to exercise synthetic approval cases without using any signing keys.

Only the default Supabase branch was visible. The proposed stage and inventory
RPCs, session policy and latest report column were absent in hosted metadata.
The client's first-login change cannot serve as administrator approval. Confirm
that rehashing or administrator password resets cannot clear a temporary flag
prematurely. Confirm the credential flow for the active Supabase password client
separately from the legacy six-digit PIN route. The AI route now targets the
[web mobile API](../web-mobile/README.md). The web route requires separate
integration and live verification before enabling it.

## Physical pilot evidence

After independent signing and controlled installation, use one authorized
USB phone with Android SDK platform tools and build tools 35.0.0. Obtain
the artifact SHA-256 and company fingerprint through a trusted channel.
This check reads the installed base APK and compares its hash. It does not
install, launch, change permissions or read employee data.

```sh
bash android-direct/scripts/verify-handset.sh "$COMPANY_APK" "$APPROVED_APK_SHA256" "$PINNED_CERT_SHA256"
```

Record the following privately. Never put phone identifiers, credentials or
employee records into the PR. Every item starts pending.

| Acceptance item | Evidence needed |
|---|---|
| Device identity and build | Operator, date, managed device model, OS, approved SHA-256, certificate, verified fresh install and upgrade |
| Employee access | Approved manager and agent access, password change, old session denial, pending and other-tenant denial |
| CRM | Consent recheck, dialer return, own dictation, reviewed AI or fallback, report revision, supervisor approval and follow-up |
| Resilience | Expiry, network loss during a write, refresh without duplicate, background and restart |
| Pilot decision | Any defects, rollback rehearsal, independent operations approval and distribution scope |
