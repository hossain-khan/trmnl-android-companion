# Google Play Store Compliance & Submission Checklist

TRMNL Companion is intentionally separated from `trmnl-android-buddy` to keep sensitive permissions (`Health Connect`, `PACKAGE_USAGE_STATS`) isolated, transparent, and review-friendly.

---

## 1. Release Security & Permission Audit (Verified)

- [x] **Zero `CAMERA` permission**: QR pairing uses Google Code Scanner (`play-services-code-scanner`), delegating camera access to Google Play Services.
- [x] **Zero `QUERY_ALL_PACKAGES` permission**: Screen Time declares a narrow `<queries>` intent (`ACTION_MAIN` + `CATEGORY_LAUNCHER`) in `source/screen-time/src/main/AndroidManifest.xml` to resolve `ApplicationInfo.category` locally on Android 11+ (with `"Other"` fallback) and never stores or uploads raw package names or installed app inventories.
- [x] **Zero `AD_ID` / analytics / tracking SDKs**.
- [x] **Encrypted credentials at rest**: `deviceId` and `ingestToken` stored in Jetpack DataStore + Google Tink (`AES256_GCM`, Android Keystore master key) with `ReplaceFileCorruptionHandler`. No TRMNL `user_id` or `user_uuid` is stored on Android.
- [x] **Health Connect Rationale (Android ≤ 13 & Android 14+)**:
  - `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` wired to `MainActivity` → `PrivacyPolicyScreen`.
  - Mandatory Android 14+ `<activity-alias>` `ViewPermissionUsageActivity` (`VIEW_PERMISSION_USAGE` + `HEALTH_PERMISSIONS` + `START_VIEW_PERMISSION_USAGE`) wired to `PrivacyPolicyScreen`.
- [x] **Strict payload limits**: Health Connect `<= 4096 B`, Screen Time `<= 2048 B`, Pair `<= 1024 B`, `explicitNulls = false`.
- [x] **R8 release build verified**: `./gradlew assembleRelease` (`app-release.apk`, ~5.4 MB).

---

## 2. Play Console Declarations (Copy-Ready)

### A. Health Connect Declaration
- **Requested permissions (all read-only, opt-in)**:
  - `READ_STEPS`, `READ_SLEEP`, `READ_HEART_RATE`, `READ_ACTIVE_CALORIES_BURNED`, `READ_EXERCISE`, `READ_HEART_RATE_VARIABILITY`, `READ_HEALTH_DATA_IN_BACKGROUND`.
- **Use-case explanation**:
  > TRMNL Companion lets users optionally display a calm, daily personal wellness summary (steps, sleep stages, min/max/avg heart rate, active calories, workouts, and HRV) on their paired TRMNL e-paper display. All permissions are read-only and opt-in. Raw health records are aggregated locally on-device into a compact daily JSON summary (< 4 KB) and transmitted over HTTPS using a revocable device token. Optional background read access allows periodic WorkManager refreshes without opening the app. No health data is used for advertising, analytics, or third-party sharing.
- **Demo video checklist** (one single 45-60s screen recording on a real device covers all declared read permissions):
  1. Launch app -> show Dashboard ("Not Paired").
  2. Tap **Pair Display** -> pair with QR code or 8-char code.
  3. Tap **Health Connect** -> show the **Read-Only Health Disclosure** screen before tapping **Grant Health Permissions**.
  4. Grant read permissions in system Health Connect UI -> show live `Granted` pills and **Preview on this phone** under **What gets shared**.
  5. Tap **Sync Now** -> show `Last synced` timestamp and the resulting TRMNL e-paper display preview.

### B. `PACKAGE_USAGE_STATS` (Usage Access) Declaration
- **Use-case explanation**:
  > Usage Access is strictly opt-in and used solely to compute daily total screen time, device unlock count, 7-day rolling screen time and unlock trends, daily notification count (integer count only, zero text or sender info), first/last active timestamps, and best-effort high-level category summaries (e.g., Social, Video, Productivity, Other) for the user's paired TRMNL e-paper display. Notification contents, window titles, and raw app histories are never collected or transmitted.

### C. Play Console Data Safety Form
- **Data collected (only when user pairs & enables the source)**:
  - *Health & fitness* (Fitness info, Health info - aggregated daily totals only) → Purpose: **App functionality** (rendering user's paired e-paper display). Optional, encrypted in transit (HTTPS), not shared with third parties.
  - *App activity* (Aggregated daily screen time totals & high-level categories only - no raw app names) → Purpose: **App functionality**. Optional, encrypted in transit (HTTPS), not shared with third parties.
- **Data deletion**:
  - Rolling 30-day retention on `companion.trmnl.us`; instant full deletion via in-portal "Delete my data" or uninstalling the TRMNL plugin; instant local credential wipe via **Disconnect This Device**.

---

## 3. Pre-Rollout Steps

- [ ] Host public Privacy Policy URL (e.g. `https://companion.trmnl.us/docs` or repo privacy page) and enter it in Play Console **App content → Privacy policy**.
- [ ] Configure production release signing secrets (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`) per [`keystore/RELEASE.md`](../keystore/RELEASE.md).
- [ ] Upload signed AAB (`./gradlew bundleRelease`) to **Internal Testing** track first and verify Health Connect + Usage Access flows on a physical Android 14+ device.
