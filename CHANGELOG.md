# Remote Hub - what is new

**App**
- New adaptive launcher icon (vector) and Play Store icon (512x512).
- System splash screen, then a branded loading page with the app name and a progress bar (no more black screen).
- Single "Choose a TV" entry point (duplicate "Connect to any Smart TV" card removed).

**Pairing & device trust**
- "Pair your device" popup opens automatically when a TV needs pairing.
- Android TV / Google TV and Xiaomi / Mi TV: type the 6-character code shown on the TV.
- Sony Bravia: type the 4-digit PIN shown on the TV.
- Samsung / LG: approve with Allow on the TV.
- After the first pairing the phone is trusted - no code needed again.
- Stable connection: a TV that was paired before is retried quietly (3 tries) before asking to pair again, a dropped connection is re-opened and the key is re-sent automatically, TCP keep-alive is on, and picking a TV from the scan list keeps its saved pairing.

**Voice control**
- "Voice" button now sits in the top row (Power, Home, Back, Input, Voice). If the phone has no voice screen, the app listens by itself (asks for the microphone once).
- "Voice command" button: "volume up 5", "mute", "go back", "open YouTube", "channel 12", "pause", "search for funny cats".

**Everyday use**
- Phone volume buttons change the TV volume while the app is open (Settings: "Phone Volume Buttons" on/off).
- Short 3-step guide on first launch (shown once).
- One-time, neutral "Rate Remote Hub" request after about 80 successful key presses; never shown again.
- Settings > Help & Feedback: "Send feedback" (opens e-mail to the developer with app/phone info) and "Rate this app".

**Ads & unlock**
- Adaptive banner pinned to the bottom of the screen.
- Rewarded ad hides the banner for 30 minutes (stackable up to 2 hours).
- Optional feature lock (`AdMobConfig.LOCK_ENABLED`) for Up/Down/Left/Right/OK/Back/Home/Input, Type and Apps.

**Security**
- R8 obfuscation and resource shrinking for release builds.
- Anti-clone / anti-tamper check (`EXPECTED_CERT_SHA256`), backups disabled, TV certificate checks limited to the home network.

Note: this build was assembled without an Android SDK, so run the GitHub Actions build and test on a real phone and TV before publishing.
