# Architecture

Two Gradle modules. The scanner core knows nothing about Android. The app
holds all Android code.

## Scanner module (`:scanner`)

Pure JVM Kotlin. Published to `mavenLocal` as
`com.knucklescan:scanner:0.1.0` with an Android (`Aar`) variant for app use.

- `segmentation/` finds document corners (CETR decoder, NumPy path on JVM).
- `quad/` and `Geometry.kt` describe corner quads.
- `Perspective.kt` warps the crop to `EstimatedDimensions`.
- `DocumentDetection.kt` runs detection inside `extractDocument`, so capture
  and reprocessing share one path.
- `SkewCorrection.kt` deskews text lines with a Hough vote (±10° cap). A
  per-page flag makes it reversible in the UI.
- `PostProcessing.kt`, `WhiteBalance.kt`, `ColorDetection.kt`,
  `BitonalPacking.kt` handle enhancement and output packing.
- `Ocr.kt` and `intel/` back on-device text and meaning features.

Every page follows this order: corners, warp, deskew, enhance, then OCR,
packing, or PDF export.

## App module (`:app`)

- `ui/screens/` holds one screen per job: camera, library, page preview,
  annotate, rules, remote backup, settings, export.
- `ui/navigation/`, `ui/state/`, `ui/theme/`, `ui/icons/`, `ui/components/`
  hold routing, state, the monochrome theme, Iconoir outline icons, and shared
  pieces.
- `camera/` owns capture, auto-shutter, and the portrait pipeline.
- `data/` owns storage: `BatchStore`, `PageStore`, `LibraryStore`,
  `SettingsStore`, `RemoteStore`, `RulesStore`, `OcrLanguageStore`,
  `SignatureStore`, `SemanticIndex`.
- `export/` (`ExportRunner`) and `pdf/` (`PdfExporter`) produce
  lossless-quality PDFs and JPEG 100 files.
- `scan/` and `ocr/` bridge the UI to the scanner core.
- `data/remote/` holds the WebDAV and S3 clients used only by opt-in backup.
