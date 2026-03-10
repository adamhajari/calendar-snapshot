# Setting up your Android development environment

This guide assumes you have little or no experience with Android development. Follow these steps so you can open, build, and run the Calendar Snapshot app.

## 1. Install Android Studio

Android Studio is the official IDE for Android and includes the SDK and emulator.

1. Go to [developer.android.com/studio](https://developer.android.com/studio).
2. Download **Android Studio** for your OS.
3. Run the installer and follow the steps.
4. When the setup wizard asks, install:
   - **Android SDK**
   - **Android SDK Platform** (latest stable, e.g. API 34)
   - **Android Virtual Device** (emulator) – optional but useful if you don’t have a physical device

## 2. Install the right SDK pieces

1. Open Android Studio.
2. Go to **File → Settings** (on Mac: **Android Studio → Preferences**).
3. Open **Languages & Frameworks → Android SDK** (or **Appearance & Behavior → System Settings → Android SDK**).
4. In the **SDK Platforms** tab, ensure you have at least one platform installed (e.g. **Android 14.0 (API 34)**).
5. In the **SDK Tools** tab, ensure these are checked:
   - Android SDK Build-Tools
   - Android SDK Command-line Tools
   - Android SDK Platform-Tools
   - Android Emulator
   - Google Play services (needed for Google Sign-In)
6. Click **Apply** and wait for installation to finish.

## 3. Open the project

1. In Android Studio, choose **File → Open**.
2. Select the **calendar-snapshot** folder (the one that contains `build.gradle.kts` and `settings.gradle.kts`).
3. Click **Open**.
4. If you see “Gradle sync” or “Sync Project with Gradle Files”, wait for it to finish. The first time can take a few minutes while dependencies download.

## 4. Gradle wrapper (optional – for command-line builds)

**You can skip this section.** To run and build the app you only need Android Studio: open the project and use the Run button. The wrapper is only needed if you want to build from the terminal (e.g. `./gradlew assembleDebug`).

Macs don’t ship with the `gradle` command, so `gradle wrapper` often gives “command not found”. You have two options:

**Option A – Create the wrapper from Android Studio (no Gradle install):**

1. Open the project in Android Studio and wait for the first Gradle sync to finish.
2. Open the **Gradle** tool window (e.g. **View → Tool Windows → Gradle**, or the elephant icon on the right).
3. Expand the project → **calendar-snapshot** → **Tasks**.
4. Right‑click **calendar-snapshot** and choose **Create Gradle Wrapper** (or go to **File → Settings → Build, Execution, Deployment → Build Tools → Gradle** and use the “Create” or “Regenerate” wrapper option if shown).

That creates `gradlew` and the wrapper files. After that you can use in a terminal:

- **Mac/Linux:** `./gradlew assembleDebug`
- **Windows:** `gradlew.bat assembleDebug`

**Option B – Install Gradle, then create the wrapper:**

If you use Homebrew: `brew install gradle`. Then in the project folder run `gradle wrapper` once. After that, `./gradlew` will work even if you uninstall the `gradle` command.

## 5. Run the app on a device or emulator

### Physical device

1. On your phone/tablet: **Settings → About phone** → tap **Build number** 7 times to enable Developer options.
2. **Settings → Developer options** → turn on **USB debugging**.
3. Connect the device with USB.
4. In Android Studio, select your device in the device dropdown next to the Run button.
5. Click the green **Run** button (or **Run → Run 'app'**).
6. The first time, you may need to allow USB debugging on the device.

### Emulator

1. **Tools → Device Manager** (or the device dropdown → **Device Manager**).
2. Click **Create Device**, pick a phone (e.g. Pixel 6), click **Next**.
3. Choose a system image (e.g. API 34) and download if needed, then **Next** → **Finish**.
4. Start the virtual device with the Play button.
5. In Android Studio, select this device and click **Run**.

## 6. Fixing common issues

- **“SDK location not found”**  
  Set `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) to your SDK path. In Android Studio: **File → Settings → Android SDK** and copy the “Android SDK Location” path. Add it to your environment (e.g. in `~/.zshrc` or `~/.bashrc`):
  ```bash
  export ANDROID_HOME=/path/to/Android/Sdk
  ```

- **Gradle sync failed / dependency errors**  
  Use **File → Invalidate Caches / Restart**. If it still fails, check your internet connection and try **File → Sync Project with Gradle Files** again.

- **“Minimum supported Gradle version…”**  
  Open **File → Project Structure → Project** and set the Gradle version to the one suggested in the error (or the one in `gradle/wrapper/gradle-wrapper.properties`).

- **App won’t install on device**  
  Ensure USB debugging is on and you’ve accepted the debugging prompt on the device. For an emulator, ensure the system image matches an API level the app supports (e.g. API 24+).

## 7. Next steps

- See the main [README.md](README.md) for how to configure Google Sign-In and Google Calendar so the app can add events.
- To change the app name or icon, edit `app/src/main/res/values/strings.xml` and add launcher icons under `app/src/main/res/mipmap-*`.
