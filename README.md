# VitalAI — Health & Fitness AI Companion

VitalAI is a fully on-device Android health companion built with Kotlin, Jetpack Compose
(Material 3), MVVM + Clean Architecture, Hilt, Coroutines/Flow, and an encrypted Room database.
It combines four AI features around a single shared, encrypted health data layer and a unified
weekly insight engine.

> **Health responsibility first.** Every AI output shows its confidence, carries a medical
> disclaimer, and recommends professional consultation for anything medically significant.
> All health data stays on the device by default and is deleted after 90 days. Every AI feature
> has a kill switch.

---

## Features

| # | Feature | Tech | What it does |
|---|---------|------|--------------|
| 1 | **Pose correction** | MediaPipe Pose Landmarker + CameraX | Real-time squat/push-up/lunge form checking with a colour-coded skeleton overlay, live rep counting, and a 0–100 form score. |
| 2 | **Food recognition** | ML Kit Image Labeling + Gemini (Firebase AI Logic) | Instant on-capture "food detected" tag, then a background Gemini pass returns portion + macros with confidence. |
| 3 | **Anomaly detection** | TensorFlow Lite (on-device LSTM) | Learns each user's *personal* baseline over 14 days, then flags deviations with cautious, severity-tiered alerts. |
| 4 | **Wearables** | Health Connect | Single API for Wear OS / Fitbit / Garmin / Samsung. Reads HR, steps, sleep, SpO₂, HRV; writes workouts back. |
| ★ | **Unified insight engine** | Gemini (Firebase AI Logic) | Weekly cross-domain synthesis of exercise + nutrition + sleep + vitals into 3–5 actionable insights. |

Bottom navigation: **Dashboard · Workout · Food · Insights** (plus a Privacy & AI settings screen
with the kill switches and cloud-backup opt-in).

---

## Architecture

```
com.anandgaur.healthfitnessai
├── core/                 AiFeatureFlags (kill switch), Constants
├── data/
│   ├── local/            Room: entities, DAOs, VitalAIDatabase, Converters
│   ├── crypto/           DatabaseKeyProvider (SQLCipher key via Keystore)
│   └── repository/       HealthRepositoryImpl
├── domain/repository/    HealthRepository (the single shared contract)
├── privacy/              AIDataEncryption, AIDataRetentionManager, RetentionWorker
├── di/                   DatabaseModule, RepositoryModule (Hilt)
├── feature/
│   ├── pose/             PoseLandmarkerManager, BiomechanicsCalculator, form checkers, UI
│   ├── food/             ImmediateTagger, FoodAnalyser, FoodAnalysisWorker, UI
│   ├── anomaly/          BaselineCollector, AnomalyDetector, ReservoirSampler, AnomalyAlertCard
│   ├── wearables/        HealthConnectManager, HealthDataReader, WorkoutSaver
│   ├── dashboard/        Unified dashboard
│   ├── insights/         HealthInsightEngine, WeeklyInsightWorker, InsightScheduler, UI
│   └── settings/         Privacy & AI kill-switch screen
└── ui/                   VitalAIApp shell, navigation, theme, shared components
```

**The shared encrypted data layer is the foundation.** All four features read and write through
`HealthRepository`, which is what lets pose insights inform anomaly detection, food data combine
with wearable calorie data, and the insight engine synthesise across every stream.

### Data security
- The Room database is transparently encrypted with **SQLCipher (AES-256)**.
- The database passphrase is generated once and sealed behind an **Android Keystore** master key
  via `EncryptedSharedPreferences` (`DatabaseKeyProvider`).
- Any *derived* data stored outside the DB can be encrypted with `AIDataEncryption`
  (AES-256-GCM, Keystore).
- `RetentionWorker` runs daily and deletes anything older than **90 days**.
- Nothing is uploaded unless the user explicitly enables cloud backup in Settings.

---

## Setup — full step-by-step

Follow these in order. Steps 1–2 and 5 get the app compiling and running; steps 3–4 light up the
Gemini-powered features (Food + Insights); step 6 is for wearables.

### 1. Prerequisites
- **Android Studio** matching the AGP in `gradle/libs.versions.toml` (this project targets a very
  recent AGP 9.x / Kotlin 2.2 toolchain — use a current Android Studio, e.g. the latest Canary if
  needed).
- **Android SDK Platform 37** installed (the project compiles against API 37). In Android Studio:
  *Settings → Languages & Frameworks → Android SDK → SDK Platforms → tick API 37 → Apply*.
- A device/emulator on **API 26+**. The **camera** (pose, food) and **Health Connect** (wearables)
  need a **physical device** for full functionality; the emulator is fine for the rest.
- `local.properties` must point at your SDK: `sdk.dir=/absolute/path/to/Android/sdk`
  (Android Studio writes this automatically when you open the project).

### 2. Model files (on-device AI)
Two model files live in `app/src/main/assets/` (see `app/src/main/assets/PLACE_MODEL_FILES_HERE.txt`):

- **`pose_landmarker_full.task`** — **you must add this** (Feature 1). Download and drop it into
  `app/src/main/assets/`:
  <https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_full/float16/latest/pose_landmarker_full.task>
  Without it the Workout screen shows a graceful "model unavailable" notice (no crash).
- **`health_anomaly_lstm.tflite`** — **already included** (Feature 3). A working unrolled-LSTM,
  produced by `tools/anomaly_model/train_anomaly_lstm.py`. Input `[1, 7, 8]` → output `[1, 4]`
  (resting HR, HRV, SpO₂, sleep). It converts to pure TFLite built-ins, so it loads with the
  app's existing `org.tensorflow:tensorflow-lite` dependency (CPU only) — no Flex/`select-tf-ops`
  needed. Retrain on your own de-identified data by editing and re-running that script; if the
  file is missing, the detector falls back to an on-device statistical detector so the feature
  still runs.

### 3. Firebase setup (Gemini via Firebase AI Logic — Features 2 "Food" & ★ "Insights")
1. Go to the [Firebase Console](https://console.firebase.google.com) and **create a project**
   (or reuse one). The free **Spark** plan is enough.
2. **Add an Android app** to the project with **package name exactly** `com.anandgaur.healthfitnessai`.
3. In the console open **Build → AI Logic**, run the setup flow, and choose the
   **Gemini Developer API** provider (NOT Vertex AI — the code uses
   `Firebase.ai(backend = GenerativeBackend.googleAI())`). This auto-enables the required APIs.
4. **Download `google-services.json`** and place it at **`app/google-services.json`**
   (the app *module* folder, NOT the project root — a common mistake).
5. The `com.google.gms.google-services` Gradle plugin is **already enabled** in
   `app/build.gradle.kts`, so Firebase auto-initializes on launch. Nothing else to wire up.

> If Firebase is not configured, the app still runs and degrades gracefully: the instant ML Kit
> food tag works, but Gemini-backed macros/insights won't be returned.

### 4. Firebase App Check (REQUIRED for Gemini as of July 2026)
Firebase now **auto-enforces App Check** for AI Logic, so Gemini calls are rejected
("`Firebase App Check token is invalid`") unless App Check is set up. The app already installs the
right provider (debug provider for debug builds, Play Integrity for release) in
`VitalAIApplication`. You just need to register your device.

**For development (debug builds):**
1. Run the app once on your device/emulator.
2. Open **Logcat** and filter for `DebugAppCheckProvider` (or search `debug secret`). You'll see:
   `Enter this debug secret into the allow list ... : xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx`
3. Copy that token → Firebase Console → **App Check** → your Android app → **⋮ → Manage debug
   tokens → Add debug token** → paste → **Save**.
4. Restart the app. Gemini now works.
   *(The debug token is per device/emulator — register a new one for each.)*

**For release / production builds:**
- App Check uses **Play Integrity**. In the Firebase Console App Check page, register the app with
  the **Play Integrity** provider, and add your app's **SHA-256** fingerprint (see step 4a). If you
  publish via Google Play, also add the **Play App Signing** SHA-256 from
  *Play Console → Test and release → App integrity → App signing*.

#### 4a. How to get the SHA-256 fingerprint
Needed for App Check (Play Integrity) and generally for Firebase Android setup.

```bash
# Easiest — shows SHA-1 and SHA-256 for both debug and release variants:
./gradlew signingReport
```
Or with keytool for the debug keystore:
```bash
keytool -list -v -keystore ~/.android/debug.keystore \
  -alias androiddebugkey -storepass android -keypass android
```
Add the printed **SHA-256** in *Firebase Console → Project settings → Your apps → Android app →
Add fingerprint*, then **re-download `google-services.json`** and replace the one in `app/`.

### 5. Build & run
```bash
./gradlew assembleDebug        # build the debug APK
./gradlew installDebug         # install on a connected device/emulator
# or just press ▶ Run in Android Studio
```

### 6. Health Connect setup (Feature 4 — wearables)
1. Install **Health Connect** (built into Android 14+, otherwise from the Play Store) and connect
   your wearable's app (Fitbit / Garmin / Samsung Health / Wear OS, etc.) to it.
2. Launch VitalAI → **Dashboard → Connect Health Connect** and grant the requested scopes
   (HR, steps, sleep, SpO₂, HRV read; exercise write). Only those scopes are requested.
3. The manifest already declares the matching `android.permission.health.*` permissions and the
   permission-rationale entry points, so nothing else is needed.

---

## Troubleshooting (errors seen during setup & their fixes)

These are already fixed in the committed project — this table is here so anyone re-configuring
from scratch knows *why* each setting exists.

| Error | Cause | Fix (already applied) |
|-------|-------|-----------------------|
| `Cannot add extension with name 'kotlin' … plugin 'org.jetbrains.kotlin.android'` | AGP 9 bundles Kotlin and registers the `kotlin` extension itself. | The standalone `kotlin-android` plugin is **not** applied (removed from root + app `build.gradle.kts`). |
| `Failed to apply plugin 'com.google.dagger.hilt.android' … Android BaseExtension not found` | Hilt's Gradle plugin (2.57) predates AGP 9's new hidden DSL. | `android.newDsl=false` in `gradle.properties`. |
| `Using kotlin.sourceSets DSL … is not allowed with built-in Kotlin` | KSP (Room/Hilt codegen) registers generated sources via `kotlin.sourceSets`, which AGP 9 blocks. | `android.disallowKotlinSourceSets=false` in `gradle.properties`. |
| `Could not find com.google.mediapipe:tasks-vision:0.10.24` | Guessed version didn't exist on Maven. | Pinned to a real version (`0.10.29`) in `gradle/libs.versions.toml`. |
| `Dependency 'androidx.core:core:1.19.0' requires … compile against version 37 or later` | `compileSdk` was 36. | `compileSdk = release(37)` in `app/build.gradle.kts`. |
| `Cannot access 'val RowColumnParentData?.weight': it is internal` | A stray `import androidx.compose.foundation.layout.weight` (it's a `RowScope`/`ColumnScope` extension, no import needed). | Import removed from `FoodScreen.kt` / `WorkoutScreen.kt`. |
| `Default FirebaseApp is not initialized` | `google-services.json` missing/misplaced and the google-services plugin was disabled. | Put `google-services.json` in **`app/`** and enable `alias(libs.plugins.google.services)`. |
| `Firebase App Check token is invalid` | AI Logic enforces App Check; device not registered. | App installs the App Check provider; register the **debug token** from Logcat in the console (step 4). |

If Gradle complains about any other dependency version, it's because this project targets a very
recent toolchain — bump/lower that single version in `gradle/libs.versions.toml` to one that exists
for your installed AGP/SDK.

---

## Design principles (non-negotiable)
1. **Confidence shown prominently** — every AI output pairs its number with a confidence badge.
2. **Professional consultation** recommended for anything medically significant.
3. **On-device by default** — no server transmission unless cloud backup is explicitly enabled.
4. **Personal baselines**, not population averages — the anomaly detector learns each user.
5. **Medical disclaimers** on all health-related AI outputs.
6. **14-day baseline** before any anomaly alert — never alert on insufficient data.
7. **Kill switch** — every AI feature checks a flag (`AiFeatureFlags`) and can be disabled instantly.
8. **Graceful degradation** — missing camera, wearable, model file, or Firebase config is handled
   cleanly with an on-screen notice, never a crash.

---

## Notes & TODOs
- The only asset you must add yourself is `pose_landmarker_full.task` (step 2). The anomaly
  `.tflite` model ships with the repo.
- `// TODO:` markers in the code mark exactly where a model file or Firebase config is required.
- Dependency versions in `gradle/libs.versions.toml` target a modern toolchain; adjust to match
  your installed AGP/Kotlin/SDK if Gradle reports a mismatch (see Troubleshooting).
- The shipped anomaly LSTM is trained on synthetic personal-baseline data; retrain on your own
  de-identified data via `tools/anomaly_model/train_anomaly_lstm.py`. The statistical fallback
  keeps the feature working if the model is ever removed.
- This app is a wellbeing tool and provides AI estimates, **not medical advice**.
