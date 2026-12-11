# WinFlux Sales Desk 4.0.3 — pre-installation and handset checks

**Test only.** The verified installable artifact is the debug APK from the exact [4.0.3 source commit](https://github.com/zhemondev-ctrl/winfluxsalesdesk/commit/04ee61daa0c11d18be2eca803796d5e95103728e) and [run 48860793450](https://github.com/zhemondev-ctrl/winfluxsalesdesk/actions/runs/48860793450). The separate lint/unsigned release preflight does not publish, sign, or install a release APK.

## Before installing on the first phone
- Match package `space.trendflux.winflux.agent`, version **4.0.3 (50)**, min Android 8.0, and approved source commit. Verify downloaded APK checksum and certificate against its build's evidence.
- Use a spare managed company handset and approved synthetic test accounts. The Android app uses the new Sales Desk Supabase project; never substitute the earlier environment.
- Verify upgrade eligibility by installed package and certificate fingerprint. A debug-signed APK is not a company-signed update. On any mismatch **stop**; no uninstall, Clear storage or migration of pending data. Preserve a sync/export copy and the approved previous build. Do not downgrade the package as a rollback shortcut.
- For a company-signed candidate, IT must provision the approved signing key and independently confirm its certificate fingerprint in the protected GitHub environment. Never paste the key, passwords or API secrets into GitHub source, logs or chat.

## After installation (one managed test handset)
1. Launch, sign in as the test agent, and confirm only assigned test leads/tasks are visible. Check that a test manager can review the same team's report but not another team's data.
2. Open a synthetic assigned work lead and dial a company-controlled test endpoint. Test one answered and one unanswered call. This APK opens the dialer; it does not provide handset-verified call result or duration. Do not mark call verification passed based on a manual note.
3. Keep the agent session open, turn off data, enter a report, and verify it is saved with sync pending. Force-stop and restart the app; after reconnect, sign back into the same account, retry and verify exactly one manager receipt. Check that another account cannot see or send the queued report.
4. Confirm browser/phone versions and the test outcome; record redacted evidence. Do not roll out to the team until capability, signing, device and rollback gates pass.
