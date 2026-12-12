# WinFlux — native Android app (in-house)

Kotlin / Jetpack Compose / Material 3, Android 8.0+ (API 26). App id `space.trendflux.winflux.agent`.
For company staff only; installed from the APK, never from a store.

## What it does

- Sign-in with Employee ID + PIN through the WinFlux server (`/api/public/mobile/pin-sign-in`,
  the same check as the web sign-in page). The PIN is never stored; the session is kept encrypted
  with a key in the phone's secure key store, renewed when it expires and forgotten on sign-out.
- A starting PIN must be replaced before anything else; the database enforces that.
- Today / Leads / Calls / Intelligence / Profile, Bengali first with an English switch.
- Leads assigned to the signed-in agent, most urgent first; lead details and contact history.
- Call opens the phone's own dialler (`ACTION_DIAL`). The app never learns whether a call happened.
- After-call report with the same rules as the web app (`Rules.kt` mirrors `src/lib/call-report.ts`);
  saved by the database function `lead_report_contact`, one report id per opened form.
- "On a call" is only the agent's own tap (`call_signal_report`).
- Dictation opens the phone's speech-to-text screen on a tap and puts editable text in the note.
- AI guide before a call comes from the WinFlux server (`/api/public/mobile/call-brief`) under the
  agent's session.
- Every list says whether it is loading, current (and as of when) or could not be fetched.

Permissions: internet and optional READ_CALL_LOG. The report screen can explicitly request the device user's permission to view up to 20 exact-number matches for the current CRM lead over seven days. A user can select a record to add its time, direction and duration to an editable report note. Nothing is uploaded until normal report submission; no background collection, full history upload, or server-side verification. Android may deny this hard-restricted permission; manual reporting remains available. No phone state, contacts, microphone, location or storage.
The app holds only the public key every WinFlux browser receives; all access is the signed-in
person's own, decided by the database.

The Intelligence screen summarizes selected metadata already submitted in saved call report notes, deduplicated per lead, timestamp, direction and duration. This is editable, agent-submitted evidence, not independent verification or a complete call history. No new data collection, permission or database migration.

Guided interview in 3.0.4 asks outcome-specific questions with optional tap-to-dictate. Answers are merged into an editable report draft without removing existing notes. An explicit AI review uses the authenticated mobile call-brief API and existing gateway; an older or unavailable backend is shown as unavailable. The agent confirms result, next action and deadline and submits via the existing report RPC. No automatic audio recording, no schema change, no automatic stage transition.

Version 3.0.5 adds a persistent-in-session, dismissible post-dial review banner across the signed-in app. It links to the existing lead/report interview only after the lead has loaded successfully; a dialler launch never establishes a call, connection or duration. No new permissions, background monitoring or automatic reporting. Real live SIM call state is not implemented.

Version 3.0.6 narrows explicit post-dial call-log review to the selected lead's outgoing records within the current attempt window. Older attempts cannot silently expand to full history. Records remain local until the agent selects and submits a report. No connection, talking or live call state is inferred. No new permission or web change.

Version 3.0.7 refreshes native Today and Leads UI with a deadline-based next-best-action card, accessible lead initials, wrapping status labels, explicit filter chips and clearer connected-report counts. Blocked or closed leads are never recommended for outreach. No AI prediction, new permission, database or web changes.

## Not in this version

- Offline queue for reports (a report needs a connection; what was typed stays on screen to resend).
- Sign-in for the owner and Operators (they have no ID + PIN; they use the website).
- Creating, assigning or reopening leads (web app).

## Build

JDK 17, Gradle 8.9+, Android SDK platform 35 and build-tools 35.0.0. From the repository root:

    gradle -p android-direct :app:testDebugUnitTest :app:assembleDebug

APK: `android-direct/app/build/outputs/apk/debug/app-debug.apk`. GitHub builds it on every push to `main`
that touches `android-direct/` (`.github/workflows/android-native.yml`) and uploads the APK, its SHA-256
and the signature report as the artifact **WinFlux-Android-Native**.

Signing: set the GitHub secrets `WINFLUX_KEYSTORE_BASE64`, `WINFLUX_KEYSTORE_PASSWORD`,
`WINFLUX_KEY_ALIAS` and `WINFLUX_KEY_PASSWORD` to sign every build with one company key, so a new
build installs over the old one. Without them each build has a throwaway key and the previous app
must be uninstalled first.

## Tests

`RulesTest` (report and sign-in rules) and `ApiTest` (requests, session renewal, refusals) run
everywhere. `LiveCheck` runs the real client against a running WinFlux as one temporary test agent
and is skipped unless `WINFLUX_LIVE_STATE` is set; never point it at a real person's ID.


## Backend project boundary

The native client and repository Supabase config both target `jiltgrsdszzmnmfylkxe`. Run `python3 android-direct/scripts/check_backend.py` (Python 3.11+) before release. CI runs negative cases and checks both references without authenticating or querying production. The separately connected `wfsnehebhvygwbtzteys` has DakJog infrastructure but is not a drop-in replacement: read-only metadata inspection on 2026-12-09 found `lead_activities`, `org_members` and `organizations` absent. Reuse its architecture only after a separately approved compatibility and ownership review; no cross-project migration or endpoint switch is authorized. Never place PostgreSQL credentials in the APK. Runtime acceptance still requires a test session on the intended backend.


Version 3.0.8 fails closed when session verification is unavailable or unknown, shows a bilingual retry screen, and accepts only explicit saved/already_saved report receipts. Invalid JSON lists return a server error rather than crashing. Sign-in requires a successful HTTP response, UUID user ID and a refresh token. No new permissions, backend switching or database changes.


Version 3.0.9 adds bilingual first-install instructions for manager-issued Employee ID and temporary PIN, normalizes Bengali keyboard digits to the existing ASCII server contract, and keeps PIN input out of Compose saved-instance state. PIN fields clear after successful change. Existing server policy remains authoritative; no default or shared PIN, new database, direct OpenAI key, or permissions are embedded in the APK.


Version 3.0.10 adds tap-to-hear generic guided interview questions using an installed offline Android TTS voice, with text fallback and lifecycle shutdown. No customer text is read out and no microphone permission is added. Unfinished report drafts (including the same report UUID after a failed save) can be resumed from the same lead within the active app session. Drafts are memory-only, cleared at sign-out; not a persistent offline queue. Interview answers must first be added to the draft. Report opening requires a fresh lead and respects closed/do-not-contact state. No production database or web changes.
