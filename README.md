<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="120" alt="KnuckleScan logo" />
</p>

<h1 align="center">KnuckleScan</h1>

<p align="center">
  <strong>A private, on-device document scanner for Android.</strong><br />
  Camera capture, perspective correction, enhancement, multi-page PDF/JPEG export,
  OCR, searchable documents, annotations, semantic search and self-hosted sync.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue" alt="License: AGPL-3.0" /></a>
  <img src="https://img.shields.io/badge/platform-Android%209%2B-green" alt="Platform: Android 9 and up" />
  <img src="https://img.shields.io/badge/language-Kotlin-purple" alt="Language: Kotlin" />
  <img src="https://img.shields.io/badge/processing-100%25%20on--device-black" alt="Processing: 100 percent on-device" />
</p>

---

## ✨ Features

### 📷 Capture

- Live document detection with auto-shutter after a 2.5&nbsp;s steady hold
- Volume-button capture, keep-scanning batch mode, portrait pipeline
- Manual quad adjustment with pinch zoom and 90&deg; rotation

### 🧹 Page processing

- FairScan perspective warp, automatic cropping and enhancement filters
- Text-line deskew with a per-page Deskew&nbsp;/&nbsp;Undeskew toggle
- Color, gray and high-contrast black&nbsp;&amp;&nbsp;white pipelines
- Spot cleanup (eyedropper, zoom, opacity), ink annotations with a custom color wheel

### 📚 Library &amp; export

- Multi-page batches, swipe-to-delete with 10&nbsp;s undo, tags and folders
- Lossless-quality PDF and JPEG&nbsp;100 export, searchable PDFs
- Password protection, annotations and signatures

### 🧠 Intelligence, fully offline

- On-device OCR with downloadable language packs
- Semantic search ("related by meaning"), summarization, translation, comparison
- Receipt extraction, smart naming, automated rules

### ☁️ Self-hosted sync (opt-in)

- WebDAV and S3-compatible remote backup with a connection status badge
- No account, no vendor cloud: your server, your keys

## 🔒 Privacy

Everything runs on the device: detection, warping, OCR, embeddings and export.
Nothing leaves the phone except:

- OCR language models and translation data, only when you explicitly download them
- Files you send to your own configured WebDAV or S3 backup
- Files you explicitly share or upload somewhere else

No analytics, crash-reporting or advertising SDKs. Credentials stay in
app-private storage.

## 🧭 Pipeline

FairScan segmentation order, preserved for every page:

1. `DocumentSegmentation.findDocumentCorners` (CETR decoder, NumPy path on JVM)
2. `DocumentDetection.extractDocument` (warp to `EstimatedDimensions`)
3. `SkewCorrection.correctSkew` (Hough text-line deskew, ±10&deg; cap)
4. `Enhancement` (CLAHE Lab, white balance, flattening)
5. `Ocr` / `BitonalPacking` / `PdfExporter`

## 🧩 Modules &amp; SDK

- `:scanner` — pure-JVM port of the FairScan core (`DocumentSegmentation`,
  `Perspective`, `PostProcessing`, `SkewCorrection`). Published to `mavenLocal`
  as `com.knucklescan:scanner:0.1.0` with a documented surface; an Android
  (`Aar`) variant exists for app use.
- `:app` — the Android application (camera, library, export, sync UI).

```
scanner/src/main/kotlin/com/knucklescan/scanner/ # SDK surface
scanner/src/test/kotlin/...                      # JVM contract tests
app/src/main/java/com/knucklescan/app/           # Android app
```

## 🔨 Local build

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-21-amd64-linux.2  # JDK 21
./gradlew :scanner:test :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 🗺️ Roadmap

- [x] Phase 1 — core scanner: capture, warp, enhance, multi-page, export, OCR
- [x] Phase 2 — professional: searchable PDFs, annotations, library, compression, password protection, self-hosted sync
- [x] Phase 3 — intelligence: recognition, naming, semantic search, summarization, receipts, translation, comparison, workflows
- [ ] Phase 3 — remaining: PDF chat
- [ ] Phase 4 — ecosystem: web/desktop clients, team workspaces, public API/SDK

## 🙏 Credits

- [FairScan](https://github.com/pynicolas/FairScan) — segmentation, edge detection and filtration pipeline (GPL-3.0, see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md))
- [sbrunner/deskew](https://github.com/sbrunner/deskew) — Hough text-line deskew approach behind `SkewCorrection` (MIT)
- [Tabler Icons](https://tabler.io/icons) — filled icon set used across the UI
- [OpenCV](https://opencv.org/) — on-device vision primitives

## 📄 License

[AGPL-3.0-or-later](LICENSE). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
for bundled third-party code and model weights.
