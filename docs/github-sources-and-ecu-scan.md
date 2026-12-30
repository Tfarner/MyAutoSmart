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

## ECU sticker scan: parser + live camera (camera approved 2026-12-29)
Integrated now (original code, zero new permissions/deps):
- `label/EcuLabel.kt` — OCR/barcode text -> Bosch/Denso/Siemens-Continental/Delphi/GM part-number candidates + family tokens (MEVD17/MED17/EDC17/SIMOS/SID/DCM/GPEC/E38/E92/CAS/FEM...), `matchScore()` vs Module type/partNumbers/notes. Exact part hit > family hit. A match never verifies pins.
- Unit tests for parser + Honda helper (written, not run in this session — cloned-content execution-risk check; run `./gradlew testDebugUnitTest`).

Live camera integrated on PR #5 branch (Traver approved camera permissions 2026-12-29):
1. CameraX 1.4.1 preview + ML Kit **bundled** text-recognition 16.0.1 + barcode-scanning 17.3.0 (on-device/offline, no model download). Frames analyzed in memory (throttled, keep-only-latest), never saved/uploaded.
2. Flow: Home -> "Scan ECU sticker" -> runtime CAMERA prompt -> OCR text + barcode payloads accumulate (deduped, `label/ScanText.kt`) -> `EcuLabel.parse()` -> part-number candidates + family tokens + ranked Module matches via `matchScore()` -> tap match -> pinout screen with existing verification banners. Freeze/Clear controls; manual text entry fallback for damaged stickers.
3. **Permissions:** CAMERA is now the app's ONLY permission. Manifest strips INTERNET/ACCESS_NETWORK_STATE/storage/media permissions if a library manifest merges them. No INTERNET/STORAGE. Play Console will need a camera permission declaration.
4. Dataset gap: current modules mostly `partNumbers: "Not recorded"`, so matching today is mostly family-token; the sticker read itself (maker/part/family) is still the ID. Record real part numbers (with sources) as bench units are scanned.

## VIN scanning (added 2026-12-29)
GitHub checked: bees4honey/mobile_vin_scanner, pixo-vin android/ios SDKs, tony-xlh/Android-VIN-Scanner, JJayyyy/VinOcrModule, cmcoffeedev/Flutter-VIN-Barcode-Scanner — **no license found, not copied**. flutter-devs/vin_scanner is MIT but Flutter + ML Kit barcode only (already native here). Chosen approach: original `vin/VinScan.kt` on the existing CameraX + bundled ML Kit stack (Apache-2.0 samples), CAMERA-only permission unchanged.
- Barcode first (Code 39 door-jamb labels, incl. leading-I identifier), OCR fallback for dash plates; spaces/line-breaks tolerated.
- Damaged VINs: I/O/Q→1/0/0 fixes and look-alike swaps (S↔5, B↔8, Z↔2, G↔6, A↔4, T↔7, D↔0, U↔V, M↔N, 1–2 swaps) are **only offered when the ISO 3779 check digit validates**; corrections are listed, never silent.
- Multi-frame per-position voting (barcode weighted ×3) with agreement-scaled confidence; partial 11–16 char reads shown with missing count.
- UI: ECU/VIN mode toggle on scan screen, ranked candidates with source/confidence/corrections, editable confirm/correct field with live check-digit + decode. User confirms every character before use.
- Tests: `VinScanTest` damaged examples (O/I, B-for-8, Code39-I, partial, voting). Not run in this session (Gradle download blocked); run `./gradlew testDebugUnitTest`.
