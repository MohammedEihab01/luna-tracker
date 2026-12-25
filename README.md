# Luna

**A private, free, open-source Android menstrual cycle tracker that stores your data in your own Google Calendar — never on someone else's server.**

Built with **Kotlin**, **Jetpack Compose**, and **Material 3** in a calm, soft, papery aesthetic (*Cotton Paper* light mode and *Night Journal* dark mode).

> [!NOTE]
> **Status: Testing (Google Calendar Sync Not Yet Public)**
> The **Google Calendar sync** and **Partner View-Only Sharing** features are currently in **private testing** — Google OAuth sign-in on the pre-built APK is limited to developer-approved test users and is not yet open to the general public.
>
> **Luna still works 100% locally without signing in:** you can log periods, add historical data, view predictions & cycle phases, browse the calendar, switch between Light/Dark modes, and receive OTA updates completely offline/locally. If you'd like Google Calendar sync right now, you can build the app with your own Google Cloud OAuth Client ID using [SETUP.md](SETUP.md).

## Screenshots

| Today (Cotton Paper) | Today (Night Journal) | Calendar (Cotton Paper) | Forecast (Night Journal) |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/today-light.png" width="210" alt="Today screen in Cotton Paper light mode" /> | <img src="docs/screenshots/today-dark.png" width="210" alt="Today screen in Night Journal dark mode" /> | <img src="docs/screenshots/calendar-light.png" width="210" alt="Calendar & History in Cotton Paper light mode" /> | <img src="docs/screenshots/calendar-dark.png" width="210" alt="Forecast calendar in Night Journal dark mode" /> |

---

## Why Luna Is Different from Mainstream Period Trackers

Most mainstream cycle-tracking apps are free *on the surface*, but monetize sensitive reproductive health data through subscriptions, paywalled insights, ad networks, or cloud servers you don't control.

| | Mainstream Apps | Luna |
|---|---|---|
| **Price** | Freemium / expensive subscriptions & paywalled forecasts | **100% free** — no subscriptions, no paywalls, no ads |
| **Where your data lives** | Vendor-owned cloud databases | **On your phone & your own Google Calendar** |
| **Third-party servers / trackers** | Analytics, SDKs, or accounts required | **None** — zero backend, zero analytics, zero ads |
| **Sensitive details privacy** | Stored with vendor alongside profile | Stored in `extendedProperties.private` (hidden even from read-only partners in Google Calendar) |
| **Android Auto Backup** | Often enabled silently | Disabled (`android:allowBackup="false"`) |
| **Distribution & updates** | Tied to app store lock-in | Direct **GitHub Releases OTA** self-updater |

> **Luna is completely free and always will be.** There are no locked features, no premium tiers, and no hidden monetization.

---

## Features

### Research-Grounded Cycle & Phase Predictions
Instead of a rigid 28-day assumption, Luna uses all of your available historical logs with:
- **Empirical Bayes shrinkage + EWMA (`λ = 0.85`)** — every historical period contributes, while recent shifts naturally carry more weight.
- **Population priors from Bull et al. (2019, *npj Digital Medicine*, 600k+ cycles)** — mean cycle length `29.3d`, calibrated luteal phase (`12d`), and bleeding duration `~5d`.
- **Adaptive missed-log detection** — excludes probable skipped cycles relative to your personal median (not just a hard cutoff) so one forgotten log doesn't skew your forecast.
- **Irregular / high-variability awareness** — widens confidence windows and displays a gentle *High variability* indicator when cycle SD is elevated.
- **Conditional late-period forecasting (Li & Urteaga et al., *JAMIA* 2022)** — when a period is past usual, Luna computes an updated forward window instead of leaving dates frozen in the past.
- **Probabilistic phase wording (Soumpasis et al. 2020)** — frames the ovulatory window honestly as a calendar-based estimate.

*Disclaimer: Luna is for personal informational tracking only and is not a contraceptive or medical diagnostic tool.*

### Logging & Historical Data
- Quick one-tap **Period Started Today** / **Period Ended Today** buttons on the Today screen.
- Add or edit **historical periods** going back as far as you like (start/end dates, ongoing toggle, flow intensity, symptoms, and optional notes).
- Interactive monthly **Calendar & History** view with multi-cycle projections (6 cycles ahead), cycle summary metrics, and chronological entry list.

### Google Calendar as Your Database
- Sign in with Google to **create a dedicated calendar** or **link an existing calendar** (using a configurable title keyword like `Period`).
- Handles Google Calendar's exclusive all-day `end.date` cleanly.
- **Local-first offline sync queue**: logs, edits, and deletions work offline immediately and sync cleanly when back online (tracking `pendingDeleteEventIds` and `dirtyEntryIds`).

### Partner View-Only Sharing
- Generate a compact, typo-resistant **`LUNA-...` share code** (with CRC32 checksum) and grant your partner **Google Calendar `reader` ACL access**.
- Enforced as strictly view-only at **three layers**: OAuth scope (`calendar.readonly`), repository guards, and UI (no add/edit/delete controls).
- **Strict privacy toggle**: when *Share flow, symptoms & notes* is turned **off**, sensitive details stay strictly inside `extendedProperties.private` and out of the event description — your partner cannot see them even if they open the shared calendar directly inside Google Calendar.
- Revoke any partner's access anytime with one tap from **Settings**.

### Direct OTA Updates via GitHub Releases
- Checks GitHub Releases in the background on app start (throttled every 6 hours to respect rate limits) and on demand via **Settings → Check Now**.
- Downloads APKs atomically, checks `canRequestPackageInstalls()`, and launches the Android installer via `FileProvider`.
- Includes `.github/workflows/release.yml` to build, test, sign, and publish APKs automatically whenever a `v*` tag is pushed.

### Soft, Papery Material 3 Design
- **Cotton Paper** (light mode): warm off-white cotton paper surfaces (`#F7F3EC` / `#FDFBF7`), hairline borders, muted terracotta (`#B85D5B`), sage (`#6E8375`), and ochre (`#C48F5A`) accents.
- **Night Journal** (dark mode): soft warm charcoal (`#1C1A18` / `#262320`) that stays gentle on the eyes at night.
- Dynamic light/dark status bar and navigation bar icon contrast.
- Quick one-tap theme toggle in the top app bar.

---

## Installation & Setup

### Option 1: Install the APK (Recommended)
1. Download the latest `luna-v*.apk` from the [Releases](https://github.com/MohammedEihab01/luna-tracker/releases) page.
2. Open the APK on your Android phone (Android 8.0 / API 26 or higher) and allow *Install unknown apps* if prompted.
3. Luna works **100% locally right away**.

> **Enabling Google Calendar Sync, Partner Sharing & Your Own OTA Builds:**
> See [SETUP.md](SETUP.md) for step-by-step instructions on creating a Google Cloud OAuth 2.0 Android Client ID, setting up your signing keystore, and shipping your own OTA releases.

### Option 2: Build from Source
Requirements: **JDK 17** and **Android SDK 35**.

```bash
git clone https://github.com/MohammedEihab01/luna-tracker.git
cd luna-tracker
./gradlew testDebugUnitTest assembleDebug
```

The built APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

---

## Tech Stack & Project Structure

- **Language**: Kotlin 2.1.0
- **UI**: Jetpack Compose + Material 3 (Compose BOM `2025.01.00`)
- **Persistence**: Jetpack DataStore Preferences + `kotlinx.serialization`
- **Networking**: OkHttp 4.12 (Google Calendar REST API v3 & GitHub Releases API)
- **Auth**: Google Play Services Auth + Identity `AuthorizationClient` (`calendar` / `calendar.readonly`)
- **CI/CD**: GitHub Actions (`.github/workflows/release.yml`)

```text
app/src/main/java/com/luna/cycletracker/
├── data/       # LocalCycleStore, CalendarEventMapper, GoogleCalendarApi, GoogleAuthManager, OtaUpdateManager, CycleRepository
├── domain/     # CyclePredictor, PartnerCodeCodec, VersionComparator
├── model/      # PeriodEntry, CyclePhase, CyclePrediction, PartnerSharePayload, etc.
├── ui/
│   ├── screens/ # HomeScreen, HistoryScreen, PeriodEditorSheet, SettingsScreen
│   ├── theme/   # Cotton Paper & Night Journal Material 3 theme + PaperCard
│   └── MainViewModel.kt
└── MainActivity.kt
```

---

## Support Luna (Optional Donations)

**Luna is completely free, open-source, and built for privacy.** You never have to pay a cent to use every feature.

If Luna has been helpful and you'd like to support ongoing development, optional donations are welcome:

- **PayPal**: [paypal.me/eihab01](https://paypal.me/eihab01)
- **USDT**: `TUFCgugSPdZpVgF3ZsdVDkWDZby9e5YPBD` *(Network: Tron (TRC20))*

*(No pressure at all — sharing the project or reporting bugs helps just as much!)*

---

## Research References

1. Bull, J. R., et al. (2019). *Real-world menstrual cycle characteristics of more than 600,000 menstrual cycles.* npj Digital Medicine, 2, 83.
2. Soumpasis, I., Grace, B., & Johnson, S. (2020). *Real-life insights on menstrual cycles and ovulation using big data.* Human Reproduction Open, 2020(2).
3. Li, K., Urteaga, I., Wiggins, C. H., Druet, A., Shea, A., Vitzthum, V. J., & Elhadad, N. (2022). *Characterizing physiological and symptomatic variation in menstrual cycles using self-tracked mobile-health data.* JAMIA / npj Digital Medicine.
