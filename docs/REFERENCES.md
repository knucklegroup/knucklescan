# Reference repositories

This note catalogs the external projects knucklescan references and how each one's code/approach can be used in the project.

| Reference | License | What knucklescan uses | Where |
|---|---|---|---|
| [FairScan](https://github.com/pynicolas/FairScan) | GPL-3.0-or-later | Segmentation, edge detection and filtration pipeline (ported, adapted) | `com.knucklescan.scanner` package |
| [fairscan-segmentation-model](https://github.com/pynicolas/fairscan-segmentation-model) | — (check weights license) | `fairscan-segmentation-model.tflite` on-device segmentation weights | `app/src/main/assets/` (downloaded at build time) |
| [sbrunner/deskew](https://github.com/sbrunner/deskew) | MIT | Hough text-line deskew approach behind `SkewCorrection` | `scanner/.../SkewCorrection.kt` |
| [Iconoir](https://github.com/iconoir-icons/iconoir) | MIT | Outline icon set used across the UI | `app/.../ui/icons/Iconoir.kt` |
| [OpenCV](https://opencv.org/) | Apache-2.0 (native) / see binaries | On-device vision primitives (`org.opencv.core.*`, `Imgproc`, etc.) | throughout `scanner/` |
| [tesseract-ocr/tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) | Apache-2.0 | OCR language trained data downloaded at runtime | `app/.../OcrLanguageStore.kt` |

## How each reference can be used

### FairScan — segmentation, edge detection, filtration pipeline
FairScan's pipeline is the foundation of knucklescan's scanner module. The ported code lives directly in `com.knucklescan.scanner` (see `DocumentDetection.kt`, `PostProcessing.kt`, `SkewCorrection.kt`, `WhiteBalance.kt`, `ColorDetection.kt`, `DocumentTypes.kt`, `segmentation/`, `quad/`, `enhancement/`).

**How to use it:**
- Keep the ported pipeline as-is for document detection, perspective warp, rotation/deskew, enhancement, white balance, and color detection.
- FairScan is GPL-3.0-or-later, so knucklescan (AGPL-3.0-or-later) remains compatible. Do not relicense or vendor FairScan-derived code into a more permissive module without reviewing the GPL terms.
- When extending the pipeline (new enhancement filters, quad scoring, rotation handling), follow the existing `Mat`-based OpenCV style and release Mats promptly (`finally { release() }`) to avoid native memory leaks.
- Upstream FairScan changes can be re-ported selectively; the adapter layers (`OcrCoordinateConverter`, `EstimatedDimensions`) insulate the app from FairScan's internal shapes.

### fairscan-segmentation-model — on-device segmentation weights
The `fairscan-segmentation-model.tflite` weights are not bundled in the repo; they are downloaded at build time into `app/src/main/assets/` (see `app/README.md` wire-up checklist step 2) and loaded by `SegmentationService` (LiteRT runner, ported from FairScan's `ImageSegmentationService`).

**How to use it:**
- Keep the download task pattern from FairScan's `app/build.gradle.kts` for fetching the weights at build time.
- Check FairScan's repo for the weights license before shipping binaries; do not commit `.tflite` files to version control unless the license permits redistribution.
- To add new segmentation classes or a different model, swap the `.tflite` asset and update `SegmentationService`/`Segmentation` to match the new output tensor layout.

### sbrunner/deskew — Hough text-line deskew
`sbrunner/deskew` (MIT) inspired `SkewCorrection`: Canny edges → standard Hough transform → fold line-normal angles into a +/-45° window → most frequent angle wins. The implementation is fully on-device and conservative (weak evidence returns null; page left untouched).

**How to use it:**
- `SkewCorrection.determineSkew(page, minAngleDeg, maxAngleDeg)` estimates CCW rotation degrees; `correctSkew(page, maxAngleDeg)` applies it.
- Called from `DocumentDetection.extractDocument` via `applyDeskew` (default `true`), after perspective warp and enhancement, before rotation.
- Tune `NUM_PEAKS`, `DETECT_MAX_DIM`, `MIN_STRAIGHT_DEG`, and the Canny/Hough thresholds in `SkewCorrection` if deskew accuracy needs adjusting for specific document types.
- Because it's MIT-licensed, the approach can be reimplemented or extended freely (e.g., adding a confidence score or a multi-page dominant-angle vote).

### Iconoir — outline icon set
Iconoir (MIT) supplies the monochrome outline icons used across the UI, converted 1:1 from upstream SVGs into `ui/icons/Iconoir.kt` (Scan, Capture, Crop, Pages, Folder, FileText, Tag, Check, Close, Delete, Next, Plus), all 24dp outline style, stroke 1.5.

**How to use it:**
- Add new icons by converting upstream Iconoir SVGs to the same `Iconoir.kt` slot pattern; keep the monochrome palette (black on white, inverted in dark mode).
- Do not add gradients, glow, or accent color — the taste rules forbid them.
- Since Iconoir is MIT, icons can be redistributed and modified without attribution obligations (though attribution is courteous).

### OpenCV — on-device vision primitives
OpenCV provides the `org.opencv.*` Mat, `Imgproc`, `Core`, `Imgcodecs` primitives used throughout `scanner/` (grayscale conversion, blur, Canny, Hough, warpPerspective/warpAffine, equalizeHist, contour detection, quad scoring, color detection, white balance).

**How to use it:**
- Reuse existing OpenCV helpers rather than reimplementing image operations. Prefer `Imgproc`/`Core` over writing custom pixel loops.
- Tests load OpenCV locally via `nu.pattern.OpenCV.loadLocally()` (see `UtilsTest.kt`, `DocumentTypesTest.kt`).
- Always release Mats in `finally` blocks to avoid native memory leaks; knucklescan's pipeline already follows this discipline.
- The app must initialize OpenCV (`org.opencv.android.OpenCVLoader`) before calling `scanBitmap` (see `app/README.md` step 3).

### tesseract-ocr/tessdata_fast — OCR trained data
`tesseract-ocr/tessdata_fast` (Apache-2.0) provides per-language OCR trained data downloaded at runtime from `https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/$lang.traineddata` (see `OcrLanguageStore.kt`). Supported languages: eng, deu, fra, spa, hin; English ships with the app.

**How to use it:**
- Add a language by adding its code/name to `OcrLanguageStore.SUPPORTED`; the runtime URL is derived automatically.
- English is bundled; other languages download on demand. Handle download failure gracefully (fall back to English or show an error).
- Before adding a language, confirm its `traineddata` file exists under `tesseract-ocr/tessdata_fast/main/` and review the Apache-2.0 terms for redistribution if you ever want to bundle it instead of downloading.

## Attribution
These references are credited in the root `README.md` "Credits" section and in `THIRD_PARTY_NOTICES.md`. Keep both in sync when adding or removing a reference.
