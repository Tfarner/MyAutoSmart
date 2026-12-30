# GitHub sources evaluated + ECU sticker scan design (2026-12-29)

## Honda radio code: no generator exists to copy
- `cdcoyne/HondaRadioCode` — **no license**. Arduino brute-forcer (03-07 Accord 7BK0, SPI faceplate mimic, up to ~32 days with lockouts), NOT a serial->code algorithm. Link/report only; not copied.
- `notiren/radio-code-calculators` — **no license**. Ford table + Renault algorithm only; no Honda. Not copied.
- `mtojek/autoradio-renault` — MIT, Renault pre-code only. Not Honda; optional future add with attribution.
- Conclusion: Honda/Acura codes are a manufacturer database lookup (serial + VIN/owner check), not a public formula. Integrated `radio/HondaRadio.kt`: serial normalize/format, code plausibility, display steps, official lookup URLs. No fake generator, no brute force.

## Helpful repos by license
| Repo | License | Use |
|---|---|---|
| Wal33D/nhtsa-vin-decoder (WMI data, 2000+ codes) | MIT | Candidate: expand WMI table with attribution; verify data provenance (NHTSA public domain) before import |
| imamhossain94/vpic-vehicle-data | MIT code / public-domain data | Candidate makes/models/years dataset |
| frankely/vin-decoder | MIT | Reference only; app already has VIN check-digit/year/WMI |
| barnhill/AndroidOBD (ELM327 Kotlin) | MIT | Candidate if OBD feature added; adds Bluetooth permissions |
| sathya1495/obd2-dtc-database | MIT | Candidate DTC lookup asset (~40KB JSON, 3 files); check completeness/accuracy first |
| tusker-tools/PCF79xx_Tool (Hitag/PCF79xx) | MIT | Hardware reference, not app code |
| googlesamples/mlkit | Apache-2.0 | Official ML Kit samples: text recognition + barcode |
| jenly1314/MLKit | Apache-2.0 | CameraX+MLKit wrapper reference |
| yushulx/android-tesseract-ocr | MIT | Tesseract alternative (heavier, traineddata assets) |
| wewewe718/QrAndBarcodeScanner | Unlicense | ZXing/MLKit scanner reference |
| typhoniks Bosch/Siemens/Delphi ECU pinouts, hondabase/ecu-pinouts | **none** | Link only (see PR #4); do not copy |
| numbpill3d/autotrack (key fob freq), parkr-app/vin-android | **none found** | Link only; do not copy |
| gor3a/vehicle-makes-models | MIT code / ODbL data | ODbL share-alike on data — avoid bundling |

No transponder/FCC-ID database, immobilizer procedure dataset, or Bosch/Denso/Delphi/Siemens part-number decoder repo was found on GitHub (searched 2026-12-29). Those remain sourced-manually per existing verification policy.

## ECU sticker scan: integrated parser, camera next
Integrated now (original code, zero new permissions/deps):
- `label/EcuLabel.kt` — OCR/barcode text -> Bosch/Denso/Siemens-Continental/Delphi/GM part-number candidates + family tokens (MEVD17/MED17/EDC17/SIMOS/SID/DCM/GPEC/E38/E92/CAS/FEM...), `matchScore()` vs Module type/partNumbers/notes. Exact part hit > family hit. A match never verifies pins.
- Unit tests for parser + Honda helper (written, not run in this session — cloned-content execution-risk check; run `./gradlew testDebugUnitTest`).

Camera UI design (next PR, needs Traver go-ahead):
1. CameraX preview + ML Kit **bundled** text-recognition + barcode-scanning (on-device, offline; unbundled Play-services model would need download). Indicative deps: `androidx.camera:camera-*:1.4.x`, `com.google.mlkit:text-recognition:16.0.1`, `com.google.mlkit:barcode-scanning:17.3.0` — pin/verify versions at implementation.
2. Flow: scan -> OCR text + barcode payloads -> `EcuLabel.parse()` -> ranked Module matches via `matchScore()` -> user confirms label by eye -> pinout screen with existing verification banners. Manual text entry fallback (same parser) for damaged stickers.
3. **Permissions change:** current build has ZERO permissions (QA highlight). Camera adds `android.permission.CAMERA` (runtime prompt, Play declaration). No INTERNET/STORAGE needed with bundled ML Kit + in-memory frames. Alternative with no permission: system Photo Picker on an existing photo + ML Kit on the bitmap — recommended first step to preserve zero-permission posture.
4. Dataset gap: current modules mostly `partNumbers: "Not recorded"`, so matching today is family-token only. Record real part numbers (with sources) as bench units are scanned.
