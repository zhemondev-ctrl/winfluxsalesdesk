## Native Android app (`android-direct/`)

- The app reaches WinFlux only as the signed-in agent: sign-in and AI guidance through `/api/public/mobile/*` on the web app, everything else through the data service with the agent's session and the public key; never add a privileged key, a service account or a direct table write, because the database functions hold the rules.
- `Rules.kt` mirrors `src/lib/call-report.ts`, `next-action.ts` and `pin-login.ts`; change them together and keep `RulesTest` passing, or the phone accepts what the server refuses.
- The manifest asks for internet and optional READ_CALL_LOG for foreground, explicit current-lead review only. The workflow rejects other sensitive permissions. The user must select a matching record before attaching metadata to a normal report. Never collect in the background, upload full logs, or mark client-supplied data server verified. Calls open the system dialler; "on a call" is the agent's tap. No phone state or microphone access.
- Every screen shows a real sync state (`Sync`, `SaveState`); never show data as saved or current before the server confirmed it.
- All visible text goes through `tr(bengali, english)` or `Labels.kt`, Bengali first.
- `LiveCheck` writes to the database it is pointed at; run it only with a temporary test agent and remove what it created.
