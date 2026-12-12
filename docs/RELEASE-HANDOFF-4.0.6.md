# WinFlux Sales Desk 4.0.6 — controlled release handoff

## Verified build
- Source commit: 45607540ec4cebb800a9782edba5997290258fb7
- Version code 53; target API 36; min API 26; application ID space.trendflux.winflux.agent.
- Android #72: https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/49023065593 — success, including unit tests, release lint, unsigned assembly, debug signature/permission/checksum verification and unsigned AAB preflight.
- Foundation #50: https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/49023065596 — success.
- Unsigned AAB ZIP: https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/49023065593/artifacts/16638300153
- Debug APK ZIP: https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/49023065593/artifacts/16637922559
- These are test/preflight artifacts, not a company-signed or Play-distributed release.

## Review and release gates (not completed by this document)
1. Company reviewer approves code, data handling and internal-test plan. Keep the repository PR unmerged until appropriate review.
2. Authorized adult company representative verifies Play organization, upload key custody and GitHub protected release environment. Never send private keys or passwords in chat or commit them. Existing upload certificate must be reused where applicable.
3. Resolve runtime acceptance/signing sequence with company reviewer: initial internal test candidate authorization is distinct from final rollout approval. The existing company-release workflow requires reviewed runtime acceptance evidence and main; do not fabricate acceptance to run it.
4. Produce company-signed AAB and verify the approved upload-certificate fingerprint. Google Play app-signing certificate may differ. Publish only to approved internal test track.
5. Verify on an authorized physical device through Play with security protections intact: install/update, login, create roster-approved test employee, first-login password change, refusal before approval, approved login, tenant isolation, dialer and reviewed report, logout and session invalidation, private photo upload/read and no cross-account access. Use test records, not customer data.
6. Confirm actual employee onboarding, private profile mapping, password protection settings, privacy policy and accurate Play declarations. Record retention/deletion and approved support channel.
7. Obtain company sign-off, monitor errors, and publish only to authorized organization. Roll back by halting rollout and publishing a tested corrective build with higher version code where needed; don't disable device protections.

## Privacy and Data Safety review worksheet (draft, not a published policy)
- Account IDs, authentication credentials (handled by Supabase Auth), employee names/roles and onboarding status: authentication and access control.
- Leads/contact information, property records, assignments, reviewed notes/reports, follow-up schedules and audit events: authorized business workflow.
- Portraits: intended private profile bucket; actual upload and profile UI are not yet verified.
- On-device report outbox: verify encryption, deletion and logout behavior.
- Dialer and calendar are user-initiated; device speech service may process audio when the employee chooses dictation. Verify provider behavior and disclosure before publishing.
- AI provider checks are not equivalent to enabled AI processing. Reassess declarations before enabling additional integrations.
- Company must verify all collection, sharing, processors, actual retention, deletion/access requests, security measures and contact details. Do not assert no collection or sharing without evidence. Publish approved policy and complete applicable declarations in Play Console.
- Official references: https://support.google.com/googleplay/android-developer/answer/10787469 ; https://support.google.com/googleplay/android-developer/answer/9859455 ; https://support.google.com/googleplay/android-developer/answer/9842756 ; https://support.google.com/googleplay/android-developer/answer/9845334

## Release decision
CI passed. Production readiness is not certified. No signing credentials, employee secrets, portraits or personal contact data are included here. Do not mark outstanding gates as passed until there is evidence.
