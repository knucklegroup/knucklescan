# Privacy

KnuckleScan is a privacy-first scanner. This note lists exactly what the app
can access, what leaves the phone, and where files live. It reflects the
current code and build files.

## Permissions

The manifest requests two permissions and nothing else:

- `CAMERA` for capture.
- `INTERNET` only for downloads the user explicitly taps (OCR language packs,
  translation models) and for backups the user configures. Scans never use
  the network on their own.

The activity is portrait locked.

## Dependencies

`app/build.gradle.kts` pulls in AndroidX, CameraX, Compose Material 3,
OpenCV, Tesseract, PDFBox, MediaPipe text tasks, ML Kit translation, and
Kotlin serialization. None of these are analytics, crash-reporting, or
advertising SDKs. There are no such SDKs anywhere in the dependency list.

## What leaves the phone

Only three things, each started by an explicit user action:

1. Model and language downloads the user taps.
2. Files the user sends to their own configured WebDAV or S3 backup.
3. Files the user shares or uploads somewhere else.

Detection, warping, OCR, embeddings, and export all run on the device.

## Where files live

- Scan batches persist in app-private storage and survive process death.
- Exported documents go to `Download/knucklescan` through MediaStore, so
  the user owns them outside the app.
- Backup credentials stay in app-private storage. There is no account and
  no vendor cloud.
