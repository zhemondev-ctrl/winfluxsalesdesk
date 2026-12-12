# WinFlux Sales Desk

Internal Android CRM based on WinFlux native 3.0.10, with report filtering and daily volume analytics added in 3.0.11.

## Source boundaries

- winflux-app commit 9607cc1a72ada9817bbc7976cf7d9fd6d7323738: native CRM and original Android workflow. Web CRM remains an external service at its existing endpoint; web source is not imported by this branch.
- winapp-calllog commit 4d7553cbc82f16d6ef98dbca7f81bdddd2d9db72: filtering and date-bucket concepts adapted to authenticated agent-submitted CRM reports, not the device's whole history. The separate hosted call insights app, raw-history export and full-history AI transfer are not included.
- WinApp-Logs: README only at audit time.

## Build

JDK 17, Gradle 8.9, Android platform/build tools 35.0.0.

```sh
python3 android-direct/scripts/check_backend.py
gradle -p android-direct --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

See [Android documentation](android-direct/README.md) and GitHub Actions. The workflow publishes a debug APK, signature report and SHA-256. Company signing is optional via repository secrets; without a stable key this is not a production release. No new permissions, backend credentials or migrations. The authorized backend remains jiltgrsdszzmnmfylkxe. Live API acceptance, manager roles, property booking, persistent offline queue and production release signing remain separate gates.

Tracking issue: #2.

## 3.0.12
Added explicit aggregate-only daily report CSV export using Android document picker. No raw call history or customer identifiers are exported. The existing synthetic booking and lead-domain foundation is available under `foundation/` with its own CI; it is a test model, not a live inventory API or production booking engine.

## 3.0.13 company phone detection
Explicit session opt-in in Calls; when the app is resumed, recent CRM-dialled lead metadata is checked with the already-granted Android call-log permission, bounded retries, a 30-minute automatic window, and manual fallback. Review/select before reporting; no new permissions, background monitoring, audio recording or full-history sync. Android hard-restricted permission eligibility and live company handset validation remain deployment gates.

### 3.0.13 build correction
Fixed the Kotlin/JVM setter collision (autoCallDetection property vs explicit setter) reported by Actions run 48771010840. New build must pass before release. No permission or scope expansion.

## Production release
See [production acceptance and release workflow](docs/PRODUCTION-RELEASE.md). Company signed candidate builds require configured signing credentials and reviewed acceptance; debug builds are not production deployments.

## Lean delivery scope (3.0.16)
Manual lead draft entry and CSV preview share validation. Central intake is manager-only in the Android UI, clears draft state when authorization is lost, and never creates server records. Agents use assigned leads, follow-up, reviewed voice notes and the system dialer. The sales-command foundation is synthetic; no live assignment, persistent audit or scheduler is implied. See [lean release matrix](docs/LEAN-RELEASE-MATRIX.md).
