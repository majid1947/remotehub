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

## Remotio – release & security notes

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

## Ads and rewarded ad-free mode

- **All features are always open** (`AdMobConfig.LOCK_ENABLED = false`). Nothing is locked behind an ad.
- **Banner** at the bottom while the user is not in ad-free mode.
- **Interstitial (pop-up) ad** only at natural breaks: closing the Apps / Type / Cast window or returning from Settings. Rules: >= 3 key presses since the last ad, no key pressed in the last 4 s, >= 2 min between ads, none in the first minute, never at app start/exit. Tune with `INTERSTITIAL_MIN_ACTIONS`, `INTERSTITIAL_QUIET_AFTER_KEY_MS`, `INTERSTITIAL_MIN_GAP_MS`, `INTERSTITIAL_START_GRACE_MS`.
- **Watch Ad (rewarded, user-started)**: after the ad is fully watched, **all ads (banner + pop-ups)
  are off for 30 minutes**, stackable up to 2 hours. If the ad is not ready, nothing is granted.
- **Interstitial ad unit id** is set in `AdMobManager.kt` (`REAL_INTERSTITIAL`). Debug builds use Google test ads.
- Set `LOCK_ENABLED = true` to bring back the old lock + 10-minute daily preview.

## Pairing & device trust

A **"Pair your device"** popup opens automatically when a TV needs pairing (on any control tap).

| TV | What the user does | What the app stores ("trust") |
|---|---|---|
| Android TV / Google TV, Xiaomi / Mi TV | types the 6-character code shown on the TV | phone certificate in the Android Keystore (TV remembers it) |
| Sony Bravia | types the 4-digit PIN shown on the TV | auth cookie (`auth=...`) saved with the TV |
| Samsung / LG | taps **Allow** on the TV | token / client key saved with the TV |

After the first pairing no code is needed again. Code: `data/tv/AndroidTvRemote.kt`
(Android TV Remote v2 over TLS, ports 6467 / 6466), `TvConnectionManager.startPairing/finishPairing`,
UI in `ui/sheets/PairingSheet.kt`.

## Voice control

The **Voice command** button opens the phone's speech recognizer. Examples: "volume up 5", "mute",
"go back", "open YouTube", "channel 12", "pause", "search for funny cats". Parser:
`voice/VoiceCommandParser.kt` (unit tested). Locked controls still follow the unlock rules.
