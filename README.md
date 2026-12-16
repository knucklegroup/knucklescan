<p align="center">
  <img src="docs/images/knucklescan-banner.svg" alt="KnuckleScan — a private, on-device document scanner for Android." />
</p>

<p align="center">
  Your documents never leave your phone.<br />
  Free software. No accounts. Cloud only if you bring your own.
</p>

<p align="center">
  It captures pages with the camera and corrects perspective.
  It exports multi-page PDFs and JPEGs.
  It also includes OCR, annotations, semantic search, and self-hosted sync.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue" alt="License: AGPL-3.0" /></a>
  <img src="https://img.shields.io/badge/platform-Android%209%2B-green" alt="Platform: Android 9 and up" />
  <img src="https://img.shields.io/badge/language-Kotlin-purple" alt="Language: Kotlin" />
  <img src="https://img.shields.io/badge/processing-100%25%20on--device-black" alt="Processing: 100 percent on-device" />
</p>

---

## Privacy first

Your documents never leave your phone. Detection, warping, OCR, embeddings,
and export all run on the device. Only the files you choose to move leave it:

- Language models and translation data you explicitly download
- Backups you send to your own WebDAV or S3 server
- Files you share or upload somewhere else

It ships with no analytics, crash-reporting, or advertising SDKs.
Credentials stay in app-private storage.

## What it does

### Capture

- Live document detection with auto-shutter after a 2.5 s steady hold
- Volume-button capture, keep-scanning batch mode, portrait pipeline
- Manual quad adjustment with pinch zoom and 90° rotation

### Process

- FairScan perspective warp, automatic cropping and enhancement filters
- Text-line deskew with a per-page Deskew / Undeskew toggle
- Color, gray and high-contrast black & white pipelines
- Spot cleanup (eyedropper, zoom, opacity) and ink annotations with a custom color wheel

### Organize and export

- Multi-page batches with swipe-to-delete and 10 s undo, tags and folders
- Lossless-quality PDF and JPEG 100 export, searchable PDFs
- Password protection, annotations and signatures

### Understand, still offline

- On-device OCR with downloadable language packs
- Semantic search ("related by meaning"), summarization, translation, comparison
- Receipt extraction, smart naming, automated rules

### Back up, only if you ask

- WebDAV and S3-compatible remote backup with a connection status badge
- There is no account and no vendor cloud. Backups go to your own server.

## How a page flows

Every page passes through the FairScan segmentation order:

1. `DocumentSegmentation.findDocumentCorners` (CETR decoder, NumPy path on JVM)
2. `DocumentDetection.extractDocument` (warp to `EstimatedDimensions`)
3. `SkewCorrection.correctSkew` (Hough text-line deskew, ±10° cap)
4. `Enhancement` (CLAHE Lab, white balance, flattening)
5. `Ocr` / `BitonalPacking` / `PdfExporter`

## Install

Get the APK from the [releases page](https://github.com/itsmeadarsh2008/knucklescan/releases).
There are two builds, and they differ only in processor support:

- `app-arm64-v8a-release.apk` for any modern phone. This covers everything
  bought after 2019.
- `app-armeabi-v7a-release.apk` for old 32-bit phones.

Not sure which one fits? Install the arm64 build first. Android refuses an
APK with the wrong native code, so a failed install harms nothing. Then use
the other build.

## Build it yourself

You need JDK 21, the Android SDK, and a device or emulator on Android 9 or later.

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-21-amd64-linux.2  # JDK 21
./gradlew :scanner:test :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Code layout

- `:scanner` is a pure-JVM port of the FairScan core (`DocumentSegmentation`,
  `Perspective`, `PostProcessing`, `SkewCorrection`). It is published to
  `mavenLocal` as `com.knucklescan:scanner:0.1.0` with a documented surface.
  An Android (`Aar`) variant exists for app use.
- `:app` is the Android application (camera, library, export, sync UI).

```
scanner/src/main/kotlin/com/knucklescan/scanner/ # SDK surface
scanner/src/test/kotlin/...                      # JVM contract tests
app/src/main/java/com/knucklescan/app/           # Android app
```

## Project status

Phases 1 and 2 are fully shipped. Phase 3 is shipped except PDF chat.
Phase 4 is still planned. The full per-phase list lives in
[planning/ROADMAP.md](planning/ROADMAP.md).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for setup and rules and
[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) for conduct.
[docs/](docs) holds notes on architecture and privacy.

## Credits

- [FairScan](https://github.com/pynicolas/FairScan) for the segmentation, edge detection and filtration pipeline (GPL-3.0, see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md))
- [sbrunner/deskew](https://github.com/sbrunner/deskew) for the Hough text-line deskew approach behind `SkewCorrection` (MIT)
- [Iconoir](https://github.com/iconoir-icons/iconoir) for the outline icon set used across the UI
- [OpenCV](https://opencv.org/) for on-device vision primitives
- [fairscan-segmentation-model](https://github.com/pynicolas/fairscan-segmentation-model) for the on-device segmentation weights (`fairscan-segmentation-model.tflite`), downloaded at build time (see `THIRD_PARTY_NOTICES.md`)
- [tesseract-ocr/tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) for per-language OCR trained data downloaded at runtime (see `THIRD_PARTY_NOTICES.md`)

## License

[AGPL-3.0-or-later](LICENSE). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
for bundled third-party code and model weights.
