# MyAutoSmart — "My ECU Auto Smart"

Field reference app for automotive locksmiths (24/7 Services, Redding CA): ECU/module pinouts,
key blanks, VIN check/decoding, programming procedures, offline data. OCR is a TODO stub.

## Data verification policy (top priority)
Wrong pinout data can short or destroy an ECU. Therefore:
- Every `Pin`, `KeyBlank` and `Procedure` row has a **non-null foreign key to a `Source`**
  (sourceName, sourceUrl, verifiedBy, verifiedDate, verificationStatus). The DB rejects rows without one.
- `verificationStatus`: `UNVERIFIED` (red), `SINGLE_SOURCE` (orange), `CROSS_VERIFIED` (green).
- Anything not `CROSS_VERIFIED` shows a strong warning banner; pinout tables show the worst status of their rows.
- `CROSS_VERIFIED` means at least two independent sources (e.g. OEM wiring diagram + meter-verified bench test)
  agree, and a named person signed off with a date.
- **Starter reference data (2026-12-28)** lives in `app/src/main/assets/reference_data.json` and is loaded by
  `ReferenceDataSeeder` on startup. It covers 15 Ford, GM and Chrysler/Stellantis entries. Each row cites the public
  sources that were fetched and checked. `CROSS_VERIFIED` here means at least two independent public sources agree on
  the row's values. It does **not** mean a locksmith has bench-tested it: `verifiedBy` says
  "Cross-checked public sources (pending locksmith bench sign-off)" or "Single public source only (...)".
  Rows where sources disagree (e.g. Stellantis emergency-blade naming) are kept `SINGLE_SOURCE`, with the disagreement
  written into the row so the warning banner shows.
- The scaffold demo vehicle (`EXAMPLE DEMO MAKE`) is no longer seeded. `DemoSeeder` remains only for unit tests.
  The DB is version 2; upgrading from the v1 demo APK recreates the database (it held only demo data) and removes any
  demo rows, then loads the reference dataset. The seeder rejects the import if any source is missing, has no http(s)
  URL, is `UNVERIFIED`, or is `CROSS_VERIFIED` with fewer than two URLs.
- A first-launch Safety/Disclaimer screen must be acknowledged (stored in DataStore).

## Architecture
Single module, Kotlin + Jetpack Compose (Material 3), Navigation Compose, Room (KSP), DataStore, MVVM.
```
app/src/main/java/com/twentyfourseven/myautosmart/
  data/   Entities.kt (Room entities + enums), Dao.kt, AppDatabase.kt, ReferenceDataSeeder.kt (assets JSON -> Room),
          DemoSeeder.kt (unit tests only), Prefs.kt (DataStore)
  assets/ reference_data.json - curated starter dataset with Source records
  vin/    Vin.kt — local check digit, model year (pos 10, disambiguated by pos 7), WMI/manufacturer, region
  ui/     AppNav.kt, AppViewModel.kt, Components.kt (banners, pin colours), theme/, screens/Screens.kt
```
Pin colours: B+ red, ground black, ignition orange, CAN-H yellow, CAN-L green, K-line purple, other grey.
Room schema JSON is exported to `app/schemas/`.

## Build
Requires JDK 17 and Android SDK (platform 35, build-tools 35). Set `sdk.dir` in `local.properties` or `ANDROID_HOME`.
```
./gradlew assembleDebug testDebugUnitTest
```
APK: `app/build/outputs/apk/debug/app-debug.apk`. Tests: VIN unit tests, Room DAO tests, reference-data asset/seed/search tests (Robolectric).

## License

The MyAutoSmart app and its data are source-available under the PolyForm Noncommercial License 1.0.0 (see [LICENSE](LICENSE)). Commercial use requires written permission from Traver Farner.

Copyright (C) 2026 Traver Farner
