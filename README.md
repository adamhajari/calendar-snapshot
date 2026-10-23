# Calendar Snapshot

An Android app that lets you take a photo of a wall calendar, detects events from the image using OCR, and adds them to your Google Calendar.

## What it does

1. **Capture or choose** a photo of your wall calendar (camera or gallery).
2. **Process** the image with on-device OCR (ML Kit) to read text.
3. **Parse** the text into events (dates + titles) using simple patterns (e.g. “3 Doctor”, “Mon 5 Meeting”).
4. **Review** the list of detected events and toggle which ones to add.
5. **Sign in** with Google and **add** the selected events to a Google Calendar of your choice (primary or any other calendar you have).

## Prerequisites

- Android Studio (see [SETUP_ANDROID_DEV.md](SETUP_ANDROID_DEV.md) if you’re new to Android).
- A Google Cloud project with **Google Calendar API** enabled and **Google Sign-In** configured for Android (see below).
- A Gemini API Key (see below)

## Google Cloud setup (required for Google Calendar)

1. Open [Google Cloud Console](https://console.cloud.google.com/).
2. Create a project or select one.
3. **Enable APIs**: go to “APIs & Services” → “Library” and enable:
   - **Google Calendar API**
4. **Configure OAuth consent screen** (if not done):
   - “APIs & Services” → “OAuth consent screen”.
   - Choose “External” (or “Internal” for testing only), fill in app name and support email, add your email as test user if External.
5. **Create Android OAuth client**:
   - “APIs & Services” → “Credentials” → “Create credentials” → “OAuth client ID”.
   - Application type: **Android**.
   - Name: e.g. “Calendar Snapshot Android”.
   - Package name: `com.calendarsnapshot.app`.
   - SHA-1: from your debug keystore (see below).
6. **SHA-1 (debug)** for a Mac/Linux machine:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
   ```
   Copy the SHA-1 and paste it into the Android OAuth client.

After this, “Sign in with Google” in the app will request access to add events to your calendar.

### Sign-in troubleshooting ("Sign-in failed")

If you see "Sign-in failed" after choosing your Google account, the app will show a short error (e.g. a status code). Common causes:

- **DEVELOPER_ERROR (code 10)** – The app's signing key doesn't match the Android OAuth client.
  - For **debug** builds you must add the **debug** keystore SHA-1 to the OAuth client in Cloud Console.
  - Get your debug SHA-1: in Android Studio run **Gradle → app → Tasks → android → signingReport**, or run:
    ```bash
    keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
    ```
  - In [Cloud Console](https://console.cloud.google.com/) → **APIs & Services → Credentials**, edit your **Android** OAuth client and add this SHA-1. Package name must be exactly `com.calendarsnapshot.app`.
  - Wait a few minutes after saving, then try again.
- **Sign-in cancelled** – You closed the account picker without choosing an account.
- **Internal error (12500)** – Temporary Google issue; try again later, or create a new OAuth client.

Check **Logcat** in Android Studio (filter by "MainActivity") for the full error and status code.

## Secrets and configuration

These files are required but are intentionally **not committed** to git. Each developer must create them locally:

- `local.properties` (root): Android SDK location and your **Gemini API key**. See below for instruction on getting a Gemini API key.
- `google-services.json` and/or `app/google-services.json`: Google project / Firebase config.

### `local.properties` example

```properties
sdk.dir=/path/to/Android/Sdk
GEMINI_API_KEY=your-gemini-api-key-here
```


You must also download your own `google-services.json` from your Google project and place it in the locations referenced above.

---

## Getting a Gemini API key 

1. Go to [Google AI Studio](https://makersuite.google.com/) (or search for “Google AI Studio Gemini API”).
2. Sign in with your Google account.
3. Create or select a project if prompted.
4. In the **API keys** section, click **Create API key** (for the Gemini API).
5. Copy the key value and paste it into your local `local.properties`:

   ```properties
   GEMINI_API_KEY=your-gemini-api-key-here
   ```

6. Keep this key secret – do **not** commit `local.properties` to git.

You may need to enable billing or accept terms depending on Google’s current Gemini API requirements.

---

## Building and running

1. Clone or open this project in Android Studio.
2. Create `local.properties` as shown above (at minimum, set `sdk.dir` and `GEMINI_API_KEY`).
3. Open the project (the root folder containing `build.gradle.kts`).
4. Wait for Gradle sync to finish.
5. Connect an Android device (with USB debugging) or start an emulator.
6. Run the app (green Run button or **Run → Run 'app'**).

From the command line (with [Gradle wrapper](SETUP_ANDROID_DEV.md#gradle-wrapper) in place):

```bash
./gradlew assembleDebug
```

The APK will be at `app/build/outputs/apk/debug/app-debug.apk`. Install it on a device or run with:

```bash
./gradlew installDebug
```

## Project structure

- **app/** – Android application module.
  - **kotlin/.../ui/** – Compose UI (Home, ImagePreview, EventsList).
  - **ocr/** – ML Kit OCR and simple event parsing from text.
  - **calendar/** – Google Sign-In and Google Calendar API helper.
- **SETUP_ANDROID_DEV.md** – Basic Android development environment setup.

## Event parsing

The app looks for lines that look like:

- `3 Doctor` or `5 - Meeting`
- `Mon 5 Team standup` or `Friday 12 Lunch`
- `15/3 Meeting` or `3/15/25 Event`

It assumes the current month/year for numeric dates when no year is given. Results depend on photo quality and calendar layout; you can uncheck any wrong events before adding to Google Calendar.

## License

Use and modify as you like.
