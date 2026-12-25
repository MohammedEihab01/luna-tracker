# Luna Setup Guide

Luna is a private, local-first native Android menstrual cycle tracker that can optionally sync to **Google Calendar** (as its database), share a strictly **view-only** link with a partner using a `LUNA-...` share code, and self-update via **GitHub Releases** (no Google Play Store required).

---

## 1. Installing the APK on Your Phone
1. Copy `app/build/outputs/apk/debug/app-debug.apk` to your Android phone.
2. Tap it to install (allow *Install unknown apps* if prompted).
3. Luna works **100% locally** out of the box even before setting up Google Calendar or GitHub OTA.

---

## 2. Enabling Google Calendar Sync & Partner Sharing
To let the app sign in with Google and read/write a Google Calendar:

1. Go to [Google Cloud Console](https://console.cloud.google.com/) and create a project (e.g. `Luna Cycle Tracker`).
2. Enable the **Google Calendar API** under *APIs & Services → Library*.
3. Configure the **OAuth consent screen** (External → add your Google email and your partner's Google email as Test Users if keeping it in Testing mode).
4. Under *APIs & Services → Credentials*, click **Create Credentials → OAuth client ID**:
   - Application type: **Android**
   - Package name: `com.luna.cycletracker`
   - SHA-1 certificate fingerprint: run this command in PowerShell to print your debug SHA-1:
     ```powershell
     keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
     ```
5. Rebuild if needed, open Luna → **Settings → Google Calendar Database → Sign in with Google**, then tap **Create New** (or **Link Existing** with an event keyword like `Period`).

### How Partner View-Only Sharing Works
1. **Owner**: In **Settings → Partner Sharing (View Only)**, enter your display name and your partner's Google email.
2. Choose whether to **Share flow, symptoms & notes**:
   - **OFF (default, strictly private)**: Flow, symptoms, and notes are stored only in `extendedProperties.private` and omitted from the event description — your partner cannot see them even if they open the shared calendar directly inside Google Calendar.
   - **ON**: Flow, symptoms, and notes are included in the shared calendar event for Luna's Partner View.
3. Tap **Generate Share Code**. Luna grants your partner Google Calendar `reader` (view-only) ACL access and produces a `LUNA-...` code.
4. **Partner**: Install Luna, sign in with their Google account, go to **Settings → Have a Partner Code? Switch to Partner View**, and paste the code. Luna requests least-privilege `calendar.readonly` scope and disables all edit/add/delete controls.
5. **Revoke anytime**: The owner can tap **Revoke** next to any viewer email in **Settings → Active Viewers**.

---

## 3. Setting Up GitHub Releases OTA Updates
1. Push this project to a **public** GitHub repository (or configure tokens if private).
2. In Luna → **Settings → App Updates (GitHub OTA)**, enter `owner/repo` and tap **Save Repo**.
3. For updates to install smoothly over an existing install on Android, **use the same signing keystore** every time:
   - Generate a release keystore once:
     ```powershell
     keytool -genkeypair -v -keystore luna-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias luna
     ```
   - Base64-encode it and add these **GitHub Actions Secrets** in your repo (*Settings → Secrets and variables → Actions*):
     - `RELEASE_KEYSTORE_BASE64`
     - `RELEASE_STORE_PASSWORD`
     - `RELEASE_KEY_ALIAS`
     - `RELEASE_KEY_PASSWORD`
4. To ship a new version:
   1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` (e.g., `2` and `"1.1.0"`).
   2. Commit, tag, and push:
      ```powershell
      git tag v1.1.0
      git push origin main --tags
      ```
   3. `.github/workflows/release.yml` automatically runs tests, builds the APK, and attaches it to a GitHub Release.
   4. Luna checks for new releases in the background on startup (throttled to every 6 hours) and offers an in-app download & install banner.
