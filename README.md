<div align="center">

<br />

<img src="https://img.shields.io/badge/FamShare-Private%20Family%20Locator-2563EB?style=for-the-badge&logo=googlemaps&logoColor=white" height="36" alt="FamShare" />

<h1>FamShare</h1>

<p>
  <strong>Private, ad-free, map-first family location sharing for Android.</strong><br />
  Built with Kotlin, Jetpack Compose, MapLibre OpenFreeMap, Room, and Supabase Free Tier.
</p>

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-2563EB?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/MapLibre-OpenFreeMap-0EA5E9?style=flat-square&logo=openstreetmap&logoColor=white" alt="MapLibre" />
  <img src="https://img.shields.io/badge/Supabase-Postgres%20%2B%20RLS-22C55E?style=flat-square&logo=supabase&logoColor=white" alt="Supabase" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-0F172A?style=flat-square&logo=android&logoColor=3DDC84" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/APK%20Size-~8.8%20MB%20(arm64)-1E293B?style=flat-square" alt="APK Size" />
</p>

<p>
  <a href="#-highlights">Highlights</a> •
  <a href="#-architecture">Architecture</a> •
  <a href="#-privacy--security">Privacy & Security</a> •
  <a href="#-quick-setup">Quick Setup</a> •
  <a href="#-in-app-updates">In-App Updates</a>
</p>

</div>

---

> **Why FamShare?**
> Most family tracker apps lock basic features behind subscriptions, track users for ads, or bloat phones with 120+ MB APKs. **FamShare** is a lightweight (~8.8 MB), private, sideloaded Android app designed exclusively for your own family—running 100% within zero-cost quotas.

---

## ✨ Highlights

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🗺️ Map-First Live Experience</h3>
      <ul>
        <li>Edge-to-edge <strong>MapLibre Native Android</strong> vector maps with free <strong>OpenFreeMap</strong> tiles</li>
        <li>Switch live between <strong>Streets (Liberty)</strong>, <strong>Minimal (Positron)</strong>, and <strong>Dark Matter</strong></li>
        <li>Gliding avatar markers with live pulse rings, status badges, bearing arrows, and real reverse-geocoded street names</li>
        <li>Draggable 3-detent (<code>Peek / Half / Full</code>) spring bottom sheet</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>👨‍👩‍👧‍👦 Simple Family Pairing</h3>
      <ul>
        <li><strong>One app for everyone</strong> with <code>Admin</code> and <code>Member</code> roles</li>
        <li>Adults sign in with <strong>Google</strong> (Android Credential Manager)</li>
        <li>Young children join via <strong>Anonymous Auth</strong>—no Google account required</li>
        <li>10-minute <strong>ZXing QR invites</strong> scanned live with <strong>CameraX + ML Kit</strong>, plus 1-tap Copy & Share</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>📍 30-Day Route History & Replay</h3>
      <ul>
        <li>30-day horizontal date strip marking recorded days</li>
        <li>Routes colored segment-by-segment by speed (<code>Walk</code>, <code>City</code>, <code>Arterial</code>, <code>Highway</code>)</li>
        <li>Automatic <strong>Stops & Trips</strong> timeline segmentation</li>
        <li>Animated <strong>Play / Pause day replay</strong> scrubber with live speed, battery %, and camera follow</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🔋 Offline-First & Battery Smart</h3>
      <ul>
        <li>Saves every GPS fix locally in <strong>Room</strong> when offline; <strong>WorkManager</strong> drains the queue on reconnect</li>
        <li>Adaptive cadence: <code>12s</code> moving → <code>3m</code> still → <code>60s/5m</code> low-battery saver</li>
        <li>Stationary GPS jitter filter & automatic tracking recovery after reboot</li>
        <li>Built-in <strong>GitHub Releases</strong> auto-updater with animated in-app APK download</li>
      </ul>
    </td>
  </tr>
</table>

---

## 🏗️ Architecture

FamShare follows **MVVM + Repository** with offline-first local persistence, reactive `StateFlow` streams, and Hilt dependency injection:

```mermaid
flowchart LR
    GPS["FusedLocationProvider\n(Foreground Service)"] -->|Adaptive 12s / 3m| Room[("Room DB\npending_location_points\ncached_history_points")]
    Room -->|Online / WorkManager| Sync["LocationSyncManager\n(Batch Upload + 30d Prune)"]
    Sync -->|HTTPS + RLS| SB[("Supabase\nPostgres + Auth")]
    SB -->|Realtime WebSocket| Repo["SupabaseFamilyRepository"]
    Repo -->|StateFlow| UI["Jetpack Compose UI\nMapLibre + OpenFreeMap"]
```

### Adaptive Battery & Quota Cadence

| Device State | Update Interval | Accuracy Mode | Purpose |
| :--- | :---: | :---: | :--- |
| **Moving (`>= 5 km/h`)** | `12s` (`10m` min) | High Accuracy | Smooth live gliding & accurate route curves |
| **Stationary (`>= 2 min`)** | `3m` (`35m` min) | Balanced Power | Preserves phone battery & free-tier rows |
| **Low Battery (`<= 15%`)** | `60s` / `5m` | Balanced Power | Keeps phone alive longer while still reachable |
| **Still Jitter (`< 12m`)** | Skipped | Filtered | Eliminates redundant stationary GPS noise |

---

## 🔒 Privacy & Security

FamShare is built on transparent family consent—**never stealth tracking**:

- **Persistent Notification Always Visible:** Android displays an ongoing *"FamShare · Sharing location"* notification whenever tracking is active, with a 1-tap **Pause sharing** button for adults.
- **Never Forces GPS On:** If system location is turned off, the app reflects `"GPS off"` transparently without nagging or forcing settings.
- **Strict Postgres Row-Level Security ([`supabase/schema.sql`](supabase/schema.sql)):**
  - Only members of a family group can read its roster and `live_locations`.
  - Each user can write **only** their own `live_locations` and `location_history`.
  - Other members can read a user's `location_history` **only** when `history_visible = true`.
  - Only the family **Admin** can generate invite codes or remove members.
  - Joining requires an **unexpired 10-minute invite code** validated server-side via atomic RPC.

---

## 🚀 Quick Setup

### 1. Backend Setup (Supabase Free Tier — No Credit Card)
1. Create a free project at [supabase.com](https://supabase.com).
2. Open **SQL Editor → New Query**, paste and run [`supabase/schema.sql`](supabase/schema.sql).
3. Go to **Authentication → Sign In / Providers**:
   - Turn ON **Allow anonymous sign-ins** *(for young children)*.
   - Turn ON **Google** and add your Google Cloud OAuth **Web Client ID** & **Client Secret**.

### 2. Local Configuration
Copy [`local.properties.example`](local.properties.example) into `local.properties` *(gitignored)*:

```properties
SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
SUPABASE_ANON_KEY=YOUR_SUPABASE_PUBLISHABLE_KEY
GOOGLE_WEB_CLIENT_ID=YOUR_GOOGLE_WEB_CLIENT_ID.apps.googleusercontent.com
GITHUB_REPO=TharushaAkash/fam_share
DEVELOPER_NAME=Tharusha Akash
```

> ⚠️ **Security:** Never commit `local.properties` or your Supabase **Secret Key** (`sb_secret_...`). Only the **Publishable Key** is used in the APK.

### 3. Build & Sideload (`arm64-v8a`, ~8.8 MB)
```powershell
.\gradlew.bat testDebugUnitTest assembleRelease
```
Sideload `app/build/outputs/apk/release/app-release.apk` onto your family's Android devices.

---

## 🔄 In-App Updates

FamShare checks `https://api.github.com/repos/TharushaAkash/fam_share/releases/latest` automatically on launch and in **Settings → App Updates**:

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` (e.g., `1.0.1`).
2. Build `app-release.apk` and attach it to a new **GitHub Release** tagged `v1.0.1`.
3. Existing installs automatically show a dismissible update popup on Home, download the APK in-app with live progress animation, and launch the Android installer.

---

<details>
<summary><strong>📁 Project Structure & Tech Stack</strong></summary>

<br />

| Layer | Libraries |
| :--- | :--- |
| **UI** | Kotlin `2.4`, Jetpack Compose BOM `2026.12`, Material 3, Plus Jakarta Sans, Navigation Compose `2.10` |
| **Maps** | MapLibre Native Android `13.8.1`, OpenFreeMap (`Liberty`, `Positron`, `Dark Matter`) |
| **Data & Offline** | Room `2.8.5`, WorkManager `2.12.0`, DataStore `1.3.0`, Hilt `2.61` (KSP `2.3.16`) |
| **Cloud & Auth** | Supabase Kotlin `3.9.0` (`Auth`, `Postgrest`, `Realtime`), Ktor `3.6.3`, Credential Manager `1.6.0` |
| **QR & Camera** | CameraX `1.7.0`, Play Services ML Kit Barcode `18.3.1`, ZXing `3.6.0` |

```text
app/src/main/java/com/example/familytracker/
├── data/
│   ├── auth/         # Credential Manager Google Sign-In (GetSignInWithGoogleOption)
│   ├── device/       # Permissions, GPS/Battery monitor, Geocoder, ProfilePhotoProcessor
│   ├── local/        # Room database, pending queue & 30-day history cache DAOs
│   ├── remote/       # SupabaseClientHolder, DTOs, InviteQrParser
│   ├── repository/   # FamilyRepository, SupabaseFamilyRepository, FakeFamilyRepository
│   ├── sync/         # LocationSyncManager, WorkManager offline sync & 30-day cleanup
│   └── update/       # GitHub Releases AppUpdateManager & streaming APK downloader
├── di/               # Hilt DatabaseModule & RepositoryModule
├── domain/           # Domain models & RouteTimelineBuilder (Stop/Trip segmentation)
├── service/          # LocationTrackingService, LocationServiceController, BootCompletedReceiver
└── ui/
    ├── components/   # MemberAvatar, MemberCard, FamilyMapView, QrCameraScanner, Update banners
    ├── navigation/   # Type-safe Navigation Compose graph
    ├── screens/      # Onboarding, SignIn, FamilySetup, Permissions, Home, Detail, History, Family, Settings
    └── theme/        # Material 3 Cobalt & Slate light/dark design system
```

</details>

---

<div align="center">
  <sub>Built with ❤️ by <strong>Tharusha Akash</strong> · Private Family Safety, Zero Subscriptions.</sub>
</div>
