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

## Tabler Icons (MIT)

The app UI uses Tabler Icons (filled style) from
<https://github.com/tabler/tabler-icons>, MIT-licensed. See
`app/README.md` for the asset pipeline.
