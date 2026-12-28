# FamShare — Private Family Location Sharing

A private, sideloaded Android app (built for families, not the Play Store) where adults and children share their live location, speed, battery level, and 30-day route history with each other.

**Zero ads · Zero subscriptions · Zero locked features · 100% Free-Tier Backend**

---

## Features

- **Live Vector Map (MapLibre + OpenFreeMap):** Edge-to-edge OpenStreetMap vector tiles with **Streets (Liberty)**, **Minimal (Positron)**, and **Dark Matter** styles, gliding avatar markers, status rings, direction arrows while moving, reverse-geocoded street names, and a 3-detent (`Peek / Half / Full`) draggable bottom sheet.
- **Role-Based Family Pairing:** Adults sign in with Google (Android Credential Manager) and create a family as **Admin**; young children join via Anonymous Auth by scanning a 10-minute ZXing invite QR code with CameraX + ML Kit. Admins can regenerate invites and remove members.
- **30-Day Route History & Replay:** Date strip, speed-colored route polylines with legend, automatic Stops & Trips timeline segmentation, and an animated day-replay scrubber. Cached locally in Room to minimize downloads.
- **Offline-First Architecture:** Captures GPS points in Room (`pending_location_points`) and syncs automatically via WorkManager (`NetworkType.CONNECTED`) as soon as connectivity returns.
- **Battery & Privacy First:**
  - Always displays a persistent Android notification while location is shared (no hidden mode, never forces GPS on).
  - Adults can pause sharing (even directly from the notification) and hide their 30-day route history.
  - Adaptive tracking cadence: `12s` moving -> `3m` still -> `60s / 5m` low-battery saver (`<= 15%`), plus stationary jitter filtering and automatic restart after device reboot.
- **In-App GitHub Releases Auto-Updater:** Checks GitHub Releases on launch, displays a dismissible update banner on Home (and in Settings), downloads the `.apk` in-app with live progress animation, and opens the Android installer via `FileProvider`.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **UI & Design** | Kotlin, Jetpack Compose, Material 3, Plus Jakarta Sans, Navigation Compose |
| **Architecture** | MVVM + Repository Pattern, Coroutines + Flow, Hilt (KSP) |
| **Maps** | MapLibre Native Android (`13.8.1`) + OpenFreeMap vector tiles |
| **Location & Offline** | `FusedLocationProviderClient` Foreground Service, Room (`2.8.5`), WorkManager (`2.12.0`), DataStore |
| **Backend (Free Tier)** | Supabase (Auth, Postgres, Realtime WebSockets, Row-Level Security) |
| **QR & Auth** | CameraX (`1.7.0`), Play Services ML Kit Barcode (`18.3.1`), ZXing (`3.6.0`), Android Credential Manager |
| **Build** | AGP `9.1.0`, Gradle `9.3.1`, R8 + Resource Shrinking, `arm64-v8a` (~8.8 MB release APK) |

---

## Setup Guide

### 1. Configure Supabase (Free Tier, No Credit Card)
1. Create a free project at [supabase.com](https://supabase.com).
2. Open **SQL Editor -> New Query**, paste and run [`supabase/schema.sql`](supabase/schema.sql). This creates all tables, atomic invite RPCs, Row-Level Security policies, and Realtime publications.
3. Under **Authentication -> Sign In / Providers**:
   - Enable **Allow anonymous sign-ins** (for young children).
   - Enable **Google** and add your Google OAuth **Web Client ID** & **Client Secret**.

### 2. Configure `local.properties`
Copy the keys from [`local.properties.example`](local.properties.example) into your local `local.properties` file (already listed in `.gitignore`):

```properties
SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
SUPABASE_ANON_KEY=YOUR_SUPABASE_PUBLISHABLE_KEY
GOOGLE_WEB_CLIENT_ID=YOUR_GOOGLE_WEB_OAUTH_CLIENT_ID.apps.googleusercontent.com
GITHUB_REPO=TharushaAkash/fam_share
DEVELOPER_NAME=Tharusha Akash
```

> **Security Note:** Never commit `local.properties` or your Supabase **Secret Key** (`sb_secret_...`). Only the **Publishable Key** (`sb_publishable_...`) is used by the Android app; Row-Level Security protects all family data.

### 3. Build Release APK (`arm64-v8a`, ~8.8 MB)
```powershell
.\gradlew.bat testDebugUnitTest assembleRelease
```
Output APK: `app/build/outputs/apk/release/app-release.apk`

---

## Publishing In-App Updates via GitHub Releases
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` (e.g. `1.0.1`).
2. Build `app/build/outputs/apk/release/app-release.apk`.
3. Create a GitHub Release tagged `v1.0.1` and attach `app-release.apk` as an asset.
4. Existing installs will automatically detect the new version on launch and offer in-app download & install.

---

## Project Structure

```text
app/src/main/java/com/example/familytracker/
├── data/
│   ├── auth/         # Credential Manager Google Sign-In
│   ├── device/       # Permissions, GPS/Battery monitor, Geocoder, Photo processor
│   ├── local/        # Room database, entities, DAOs
│   ├── remote/       # Supabase client, DTOs, QR invite parser
│   ├── repository/   # FamilyRepository, SupabaseFamilyRepository, FakeFamilyRepository
│   ├── sync/         # LocationSyncManager, WorkManager offline sync & 30-day cleanup
│   └── update/       # GitHub Releases checker & streaming in-app APK downloader
├── di/               # Hilt modules (DatabaseModule, RepositoryModule)
├── domain/           # Domain models & RouteTimelineBuilder (Stop/Trip segmentation)
├── service/          # LocationTrackingService, LocationServiceController, BootCompletedReceiver
└── ui/
    ├── components/   # MemberAvatar, MemberCard, FamilyMapView, QrCameraScanner, Update banners
    ├── navigation/   # Type-safe Navigation Compose graph
    ├── screens/      # Onboarding, SignIn, FamilySetup, Permissions, Home, Detail, History, Family, Settings
    └── theme/        # Material 3 Cobalt/Slate light & dark palettes, typography, motion
supabase/
└── schema.sql        # Postgres schema, RPCs, RLS security policies & Realtime config
```

---

## Privacy & Security Guarantees
- **No hidden tracking:** Android always displays an ongoing notification while location is being shared.
- **Never forces location on:** If system GPS is turned off, the app shows a transparent status banner instead of forcing GPS on.
- **Strict Row-Level Security:** Only members of a family can read its data; each user can write only their own location; route history is readable by others only when `history_visible = true`; only Admins can create invites or remove members; joining requires an unexpired invite code.
