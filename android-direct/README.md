# WinFlux AI · native Android

The active entry point is MainActivity → FreshWinFlux. Kotlin, Jetpack Compose, API 26–35. The release package is `space.trendflux.winflux.agent`. Builds for test use the suffix `.debug` and a local debug certificate. Only the manually approved production workflow handles company signing.

The app uses Supabase Auth and public-key requests with the current user's JWT for `mrenouavnsftksxoljvq`. See [employee onboarding](EMPLOYEE_LOGIN.md). Sessions and drafts are held in memory. The signed-in workspace reads up to 100 records per list. After an unknown write result, refresh and check records before retrying. No automatic offline resubmission.

Managers create and assign leads, review submitted reports, advance sales stages, list inventory and inspect audit entries. Agents accept tasks, open the system dialer for permitted leads, dictate their own notes using an external speech activity and confirm reports. Follow-up scheduling requires the reviewed database migration. [Optional AI](../supabase/functions/README.md) drafts require human review. The manifest requests INTERNET only, with a separate library-generated receiver permission. Legacy 3.x screens and LiveCheck are not the active client.

## Checks from the repository root

Use JDK 17, Gradle 8.9, Android SDK 35, build tools 34.0.0 and 35.0.0, Node 22.16+, Python 3.11+ and Docker. Leave WINFLUX_LIVE_STATE unset. The legacy test can change a PIN and write reports if explicitly enabled.

```sh
python3 android-direct/scripts/check_backend.py
node --experimental-strip-types --test foundation/tests/foundation.test.ts supabase/functions/tests/guidance.test.ts
bash supabase/tests/run-local.sh
python3 supabase/tests/postgrest.py
gradle -p android-direct --no-daemon :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:assembleDebug :app:assembleRelease :app:bundleRelease
```

Outputs are under app/build/outputs. Android bundle readiness uploads packages and evidence for seven days. See [production gates, test matrix and rollback](../docs/PRODUCTION-RELEASE.md).
