# Contributing

## Setup

You need JDK 21, the Android SDK, and a device or emulator on Android 9 or later.

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-21-amd64-linux.2  # JDK 21
./gradlew :scanner:test :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Run the full test suite before you open a pull request. Add tests next to the
code you change. Green tests are required for a merge.

## Where things live

- `scanner/` is a pure-JVM port of the FairScan core. Keep it free of Android
  imports so the JVM contract tests keep running on any machine.
- `app/` holds the Android application: camera, library, export and sync UI.
- `planning/ROADMAP.md` tracks what each phase covers.
- `docs/` holds longer notes on architecture and privacy.

## Commit style

Keep commits small and group them by feature. Use Conventional Commits
(`feat:`, `fix:`, `docs:`, `test:`, `refactor:`). One feature per commit.
Never commit credentials, keystores, or files from `Download/knucklescan`.

## UI rules

The app is monochrome (black and white only) and portrait locked. Use outline
icons from the Iconoir set in `app/src/main/java/com/knucklescan/app/ui/icons`.
Camera UX stays simple. Do not move buttons between orientations.

## Privacy rules

These are hard requirements, not preferences:

- No analytics, crash-reporting, or advertising SDKs. Ever.
- No new network use except downloads the user explicitly taps and backups
  the user explicitly configures. See [docs/PRIVACY.md](docs/PRIVACY.md).
- Processing stays on the device. A feature that needs a server does not
  belong in this app unless the server is the user's own.
- Batch pages must survive process death. Test rotation and background kills
  for every screen you touch.
