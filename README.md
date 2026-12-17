<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/f8b1ce63-21e4-4e8c-be72-6d7125efcf70

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.

## Remote Hub – release & security notes

- **Launch screen:** system splash (logo on dark background) -> in-app loading page with logo,
  app name and progress bar -> remote screen. Edit `ui/screens/LoadingScreen.kt` and
  `res/drawable/ic_remote_logo.xml` to change it.
- **App icon:** adaptive icon uses `ic_remote_logo.xml`; `play_store_icon_512.png` (Play Console
  listing icon) is provided next to this project.
- **Anti-clone check (`security/AppIntegrity.kt`):** release builds refuse to run when re-signed,
  repackaged, made debuggable or attached to a debugger. To enable the signature check, add the
  SHA-256 certificate fingerprint(s) as the GitHub *repository variable* `EXPECTED_CERT_SHA256`
  (comma separated). Use **both**:
  1. Play Console -> Test and release -> App integrity -> *App signing key certificate* SHA-256
  2. your upload key: `keytool -list -v -keystore my-upload-key.jks -alias upload`
  Leave it empty to skip the check. A wrong value blocks every user, so test an internal-testing
  build from Google Play first.
- **R8:** release builds are minified/obfuscated (`app/proguard-rules.pro`). Always test the signed
  release APK once before uploading to Play.

## Ads policy (AdMob / Google Play)

- Only a **banner** and a **user-started rewarded ad** are used. There are no timer-based or
  tap-triggered interstitials (they count as "unexpected interstitials" and can disable ad serving).
- Watching a rewarded ad hides the banner for 30 minutes; it can be stacked up to 2 hours.

## Feature lock (rewarded-ad unlock)

- After a TV connects, the user gets a **10-minute free preview** (once every 24 hours).
- When the preview ends, these controls lock: **Up, Down, Left, Right, OK, Back, Home, Input,
  Type (keyboard) and Apps**. Pressing one shows "Unlock the remote" with a **Watch ad** button.
- **Power, Volume, Mute, Channel and 123 (numpad) always stay free.**
- Watching a rewarded ad unlocks everything and hides the banner for 30 minutes (stackable to 2 hours).
- Change what is locked in one place: `LOCKED_REMOTE_KEYS` in `model/TvModels.kt`.
- Timings: `FREE_PREVIEW_MS`, `FREE_PREVIEW_COOLDOWN_MS`, `AD_FREE_DURATION_MS` in `AdMobConfig`.
