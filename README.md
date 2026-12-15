# knucklescan

An open source scanning utility app for phones. Privacy-first: all document
processing happens on-device, no tracking, no ads.

## Pipeline (imported from FairScan)

`scanner/` is a platform-agnostic Kotlin port of the
[FairScan](https://github.com/pynicolas/FairScan) image pipeline —
segmentation, edge detection, and filtration. See
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for licensing and provenance.

Stage order for one capture:

1. **Segmentation** (`scanner/.../segmentation/Segmentation.kt`)
   On-device model (`fairscan-segmentation-model.tflite`) outputs a float
   probmap. The frame is bilinear-resized to the model input, normalized with
   `(x - 127.5) / 127.5`, and outputs are clamped to 0..1. Threshold 0.5 gives
   the binary document mask. The Android LiteRT runner lives in `app/`.
2. **Edge detection** (`scanner/.../DocumentDetection.kt`, `quad/`)
   The probmap is blurred (3x3 Gaussian) and swept over adaptive thresholds
   (capture: 0.5–0.95, otherwise 0.9), closed with a 5x5 ellipse kernel, and the
   biggest contour is found (mask refine → 5x5 blur → Canny 75/200 →
   `RETR_LIST`). The quad is fitted side-first: contour orientations are
   smoothed and split into stable segments, the four dominant sides are
   line-fitted and intersected (`quad/ContourOrientation.kt`); capture mode
   falls back to `minAreaRect`. Candidates are scored against the probmap
   (`QuadScore.kt`, minimum 2% frame area) and must be convex and inside the
   frame. Perspective is then undone with `getPerspectiveTransform`
   (`extractDocument`), sizing the output from real dimensions estimated by
   projective geometry with snap-to-standard-format (A3/A4/A5/Letter/Legal).
3. **Filtration** (`PostProcessing.kt`, `WhiteBalance.kt`, `ColorDetection.kt`)
   White balance from the bright-percentile paper color (gains clamped to
   0.75–1.33 with a smoothstep ramp so colorful covers stay untouched),
   automatic color/grayscale detection in Lab chroma, multi-scale Retinex
   illumination flattening for color and grayscale, and Sauvola binarization
   (k = 0.25, R = 128, window = maxDim/10 clamped to 15..1001, odd) with flat
   fills, hole filling, despeckling, and MSB-first bitonal packing for fax/PDF
   output.

`Ocr.kt` holds the image→PDF coordinate mapping for the OCR text layer;
`Utils.kt` has resize/encode/percentile helpers shared by every stage.

## Layout

- `scanner/` — pure-Kotlin pipeline library (JVM + Android friendly, no
  Android APIs). This is what is built and tested here.
- `app/` — Android app scaffold (CameraX capture, LiteRT segmentation runner,
  monochrome UI with Tabler filled icons). Wiring in progress; see
  [app/README.md](app/README.md).
- `THIRD_PARTY_NOTICES.md` — FairScan/model/Tabler provenance and licenses.

## SDK

`scanner/` publishes as `com.knucklescan:scanner:0.1.0` (`:scanner:publishToMavenLocal`).
Pure JVM, no Android APIs; the only native dependency is OpenCV (org.openpnp).

```kotlin
// Mask in (float probmap, width, height), document quad out.
detectDocumentQuad(mask, ImageSize(w, h), Mode.CAPTURE)
// Warp + enhance one page.
extractDocument(mat, quad, rotation, ColorMode.BLACK_AND_WHITE, maxPixels = 2500)
// Heuristics over OCR text: receipts, names, word diffs, page types.
parseReceipt(ocrText); suggestName(ocrText, "20261215")
diffWords(before, after); classifyDocument(ocrText, aspect)
// OCR box mapping for PDF text layers.
OcrCoordinateConverter(imageWidth, imageHeight, pageWidthPt, pageHeightPt)
```

## Build and test

Requires JDK 17+ and the Gradle wrapper:

```sh
./gradlew :scanner:test
```

Debug images from filtration tests are written to
`scanner/build/test-images/` on failure.

The segmentation model is not needed for `:scanner` tests; the Android app
downloads `fairscan-segmentation-model.tflite` at build time (see
`app/README.md`).

## Roadmap

- Phase 1 — core scanner: camera capture, auto detection, perspective
  correction, auto crop, enhancement, multi-page, PDF/JPEG export, page
  management, offline, basic OCR.
- Phase 2 — professional: advanced OCR, searchable PDFs, PDF edit/merge,
  annotations, library, tags/folders, compression, password protection, cloud.
- Phase 3 — intelligence: recognition, smart naming, semantic search, chat,
  summarization, receipts, translation, comparison, workflows.
- Phase 4 — ecosystem: sync, web/desktop, self-hosted server, S3/WebDAV, API,
  teams, collaboration.

## License

AGPL-3.0 (see `LICENSE`). The `scanner/` pipeline files additionally carry
their FairScan GPL-3.0-or-later headers; the combined work is distributed
under AGPL-3.0.
