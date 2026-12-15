# app (Android scaffold)

CameraX capture + LiteRT segmentation + `scanner/` pipeline + monochrome UI.
Not yet part of the Gradle build (`settings.gradle.kts` includes `:scanner`
only). Wire-up checklist:

1. Add `include(":app")` to `settings.gradle.kts` with the AGP plugin.
2. Download `fairscan-segmentation-model.tflite` into `src/main/assets/`
   from <https://github.com/pynicolas/fairscan-segmentation-model/releases>
   (same download-task pattern as FairScan's `app/build.gradle.kts`).
   Check that repo for the weights license before shipping binaries.
3. Initialize OpenCV (`org.opencv.android.OpenCVLoader`) before calling
   `scanBitmap`; run `SegmentationService` on the CameraX preview frames and
   pass its `Segmentation` + `detectDocumentQuad` result into `scanBitmap`.
4. Icons: use Iconoir regular outline style (MIT,
   <https://github.com/iconoir-icons/iconoir>, stroke 1.5, 24x24).
   `ui/icons/Iconoir.kt` holds the converted set with the same slot
   names; keep the monochrome palette (black on white, inverted in
   dark mode).

Key files:

- `scan/SegmentationService.kt` — LiteRT runner, ported from FairScan's
  `ImageSegmentationService`.
- `scan/ScanProcessor.kt` — capture flow, ported from FairScan's
  `extractDocumentFromBitmap`.
- `MainActivity.kt` — theme host.
- `ui/theme/Monochrome.kt` — black/white light and dark schemes, system
  typeface, varying radii (0/4/8dp).
- `ui/icons/Iconoir.kt` — 24dp outline icons in the same slots
  (Scan, Capture, Crop, Pages, Folder, FileText, Tag, Check, Close,
  Delete, Next, Plus), converted 1:1 from the upstream SVGs.
- `ui/state/ScanState.kt` — portable batch/library/export state.
- `ui/components/ScanComponents.kt` — rows, buttons, segmented control.
- `ui/screens/` — Scanner, Crop (draggable quad), Pages, Library, Export.
- `ui/navigation/ScanNav.kt` — Scan/Pages/Library tabs plus Crop/Export steps.

Taste rules applied (bundled:taste): no gradients, glow, or accent color;
no kickers, heroes, card grids, or bento; body text stays ink black/white;
icons are solid vectors, never emoji; only Phase 1 screens exist.
