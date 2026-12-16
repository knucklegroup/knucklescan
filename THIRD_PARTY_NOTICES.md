# Third-party notices

## FairScan (GPL-3.0-or-later)

The `scanner/` module derives from
[FairScan](https://github.com/pynicolas/FairScan) by the FairScan authors,
used under the GNU General Public License v3.0 or later.

Derived files (package `com.knucklescan.scanner`, ported from
`org.fairscan.imageprocessing`):

- `Geometry.kt`, `Perspective.kt`, `DocumentDetection.kt`
- `quad/ContourOrientation.kt`, `quad/MinAreaRect.kt`, `quad/QuadScore.kt`
- `PostProcessing.kt`, `WhiteBalance.kt`, `ColorDetection.kt`
- `BitonalPacking.kt`, `Utils.kt`, `Ocr.kt`
- `segmentation/Segmentation.kt` (de-Androided port of the `Segmentation`
  contract in `ImageSegmentationService`)
- the unit tests under `scanner/src/test`, including the
  `enhancement/` synthetic-page helpers

Each derived file keeps the original FairScan copyright header plus an
adaptation note. The Android wiring in `app/` (`SegmentationService`,
`ScanProcessor`) follows FairScan's `ImageSegmentationService` and
`extractDocumentFromBitmap` flow.

A copy of the GPL-3.0 license text is bundled with FairScan upstream at
<https://github.com/pynicolas/FairScan/blob/main/LICENSE>.
knucklescan itself is licensed under AGPL-3.0 (see `LICENSE`); GPL-3.0 and
AGPL-3.0 code may be combined under AGPL-3.0 per section 13 of both licenses.

## Segmentation model

The on-device segmentation model (`fairscan-segmentation-model.tflite`) is
distributed separately at
<https://github.com/pynicolas/fairscan-segmentation-model>
and is downloaded at build time by the app module, as in FairScan upstream.
Check that repository for the model weights license before redistributing
app binaries.

## Iconoir Icons (MIT)

The app UI uses Iconoir icons (regular outline style, stroke 1.5) from
<https://github.com/iconoir-icons/iconoir>, MIT-licensed. The 37 icons in
`ui/icons/Iconoir.kt` are converted 1:1 from the upstream SVGs listed in
each icon's doc comment; no art was redrawn.

## sbrunner/deskew (MIT)

The Hough text-line deskew approach behind `SkewCorrection` is inspired by
[sbrunner/deskew](https://github.com/sbrunner/deskew), MIT-licensed. The
implementation is fully on-device: Canny edges → standard Hough transform →
fold line-normal angles into a +/-45° window → most frequent angle wins.
See `scanner/.../SkewCorrection.kt`.

## OpenCV (Apache-2.0)

OpenCV provides the `org.opencv.*` Mat, `Imgproc`, `Core`, `Imgcodecs`
primitives used throughout `scanner/` (grayscale conversion, blur, Canny,
Hough, warpPerspective/warpAffine, equalizeHist, contour detection, quad
scoring, color detection, white balance).
<https://opencv.org/>, Apache-2.0 (native); see OpenCV binaries for
distribution terms.

## tesseract-ocr/tessdata_fast (Apache-2.0)

Per-language OCR trained data from
[tesseract-ocr/tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast),
Apache-2.0. Downloaded at runtime from
`https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/$lang.traineddata`
(see `OcrLanguageStore.kt`). Supported languages: eng, deu, fra, spa, hin;
English ships with the app.
