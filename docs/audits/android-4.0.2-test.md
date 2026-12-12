# WinFlux Sales Desk 4.0.2 — Android test build audit

**Status: CI-verified debug APK, not a production release.** Audited 12 December 2026, Asia/Dhaka.

| Evidence | Verified value |
| --- | --- |
| APK source commit | [e79da8ec6cbbc27610a0c47a4fb9aa7bc6a1c0a4](https://github.com/zhemondev-ctrl/winfluxsalesdesk/commit/e79da8ec6cbbc27610a0c47a4fb9aa7bc6a1c0a4) |
| Build branch | `apk/brand-salesdesk-402` |
| Android CI | [Run 48858361614](https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/48858361614) — unit tests, debug build, signature/permissions/checksum and artifact upload passed |
| Download | [WinFlux-Android-Native](https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/48858361614/artifacts/16561911933), expires 11 March 2027, 19:27 UTC |
| APK inside ZIP | `WinFlux-4.0.2.apk` |
| APK SHA-256 | `c9756a9f0b5b98059ed719ecc91ae4c718b1a58d1cc0e870e85528d17dd096c2` |
| Artifact ZIP SHA-256 | `5773d147ea611f5a5b719b120445e36db5ff85374b5fbc40d36a7a2aa3fd5450` |
| Debug signer SHA-256 | `39e4456ccd4b9003cba2a3681ee6993f5ae081fae3898b1fb3dade737478a1e0`; APK signature v2 verified in CI; company key skipped |

## Preserve this evidence
- Codex and human contributors: start with this audit and the exact commit above. Do not reset, force-push, delete, or overwrite the tested ref or evidence. Preserve existing Codex changes, including work you did not author.
- Make later changes on a fresh branch. Run Actions for the new commit and record the new checksums in a new dated audit. An APK from another commit does not replace this one.
- Keep a verified copy in approved internal storage before artifact expiry. Do not place credentials, customer records or screenshots containing private data in this repository.

## Protection and release boundary
- The active [Protect Main](https://github.com/zhemondev-ctrl/winfluxsalesdesk/rules/29313564) ruleset covered the default branch. At audit time it blocked force-push and deletion; it did not require a pull request or CI and did not cover the tested branch.
- To freeze this tested branch, target only `apk/brand-salesdesk-402` in a separate active branch ruleset with Restrict updates, Restrict deletions and Block force pushes; no bypass. Keep new work on new branches. For integration and main use PRs and appropriate CI checks rather than freezing development branches.
- No production installation, company signing, live Supabase login, or report sync on a managed handset was verified. Do not use this test artifact as an approved rollout.
