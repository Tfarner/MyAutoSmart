# LockTechTools

Renamed from MyAutoSmart 2026-12-29 (display name only; package `com.twentyfourseven.myautosmart` kept so installs/data upgrade in place — changing it would be a separate app with empty data and a new Play listing).

Field reference app for automotive locksmiths (24/7 Services, Redding CA): ECU/module pinouts,
key blanks, VIN check/decoding, programming procedures, offline data. OCR is a TODO stub.

## Data verification policy (top priority)
Wrong pinout data can short or destroy an ECU. Therefore:
- Every `Pin`, `KeyBlank` and `Procedure` row has a **non-null foreign key to a `Source`**
  (sourceName, sourceUrl, verifiedBy, verifiedDate, verificationStatus). The DB rejects rows without one.
- Verification is **per fact**. Each pin, procedure, and stated key-blank field stores its own
  `verificationCount`: the number of distinct independent `sourceUrls` that state that fact.
- The app shows that count on every pin and procedure, and next to each stated key-blank field
  (blade/keyway, chip, frequency, FCC ID, OEM part numbers, immobilizer system). A count of 2 or
  more is shown as `Verified Nx`; a count of 1 is shown as `1 source`. A key-blank field whose
  value is `Not stated in cited sources` has no count.
- `verificationStatus`: `UNVERIFIED` (red), `SINGLE_SOURCE` (orange), `CROSS_VERIFIED` (green).
  Status is `CROSS_VERIFIED` only when that fact's `verificationCount` is at least 2.
- Anything not `CROSS_VERIFIED` shows a strong warning banner. Pinout tables use each pin's own
  status. A key card shows the count and any warning on the individual field, so a verified field
  is not hidden behind a row-level warning. The key-blank row count is the minimum of its stated
  field counts. The linked `sources[]` record for a key card may list every URL used on that card
  and can therefore have a higher count than the row.
- `CROSS_VERIFIED` means at least two independent sources agree on that exact fact. It does **not**
  mean a locksmith has bench-tested it.
- **Reference data** lives in `app/src/main/assets/reference_data.json` and is loaded by
  `ReferenceDataSeeder` on startup. Swap that file to ship a new dataset with the same schema;
  the seeder reloads when `datasetVersion` or the file contents change. `verifiedBy` records that
  the public sources were document-checked and still pending locksmith bench sign-off.
- The scaffold demo vehicle (`EXAMPLE DEMO MAKE`) is no longer seeded. `DemoSeeder` remains only for unit tests.
  The DB is version 3. Upgrading from the v1 demo APK recreates the database (it held only demo data).
  Upgrading from version 2 adds the per-fact verification columns, then loads the current reference
  dataset. The seeder rejects the import if a required source is missing, a fact has no http(s) URL,
  a `verificationCount` does not equal its distinct `sourceUrls`, status does not match the count,
  any production row is `UNVERIFIED`, a pin has a count below 2, a pin or procedure disagrees with
  its linked source, or a key-blank row is not the minimum of its field counts.
- A first-launch Safety/Disclaimer screen must be acknowledged (stored in DataStore).

## Architecture
Single module, Kotlin + Jetpack Compose (Material 3), Navigation Compose, Room (KSP), DataStore, MVVM.
```
app/src/main/java/com/twentyfourseven/myautosmart/
  data/   Entities.kt (Room entities + enums), Dao.kt, AppDatabase.kt, ReferenceDataSeeder.kt (assets JSON -> Room),
          Verification.kt (per-fact counts), VehicleBrowse.kt (make grouping), DemoSeeder.kt (unit tests only), Prefs.kt (DataStore)
  assets/ reference_data.json - curated reference dataset with Source records
  vin/    Vin.kt — local check digit, model year (pos 10, disambiguated by pos 7), WMI/manufacturer, region
  order/  AksOrdering.kt — American Key Supply product/search links for key cards
  ui/     AppNav.kt, AppViewModel.kt, Components.kt (banners, pin colours), theme/, screens/Screens.kt
```
Pin colours: B+ red, ground black, ignition orange, CAN-H yellow, CAN-L green, K-line purple, other grey.
Each key card has a large American Key Supply button: it opens the cited AKS product page when that page matches the card, otherwise a Seekmodo search using a clean hyphenless FCC ID or OEM part number. Cards without those identifiers open an AKS year/make/model results URL, or the make remotes category. Links open in the phone browser. Confirm button count and part number before buying.
Room schema JSON is exported to `app/schemas/`.

## Build
Requires JDK 17 and Android SDK (platform 35, build-tools 35). Set `sdk.dir` in `local.properties` or `ANDROID_HOME`.
```
./gradlew assembleDebug testDebugUnitTest
```
APK: `app/build/outputs/apk/debug/app-debug.apk`. Tests: VIN unit tests, Room DAO tests, reference-data asset/seed/search tests (Robolectric).

## License

The LockTechTools app and its data are source-available under the PolyForm Noncommercial License 1.0.0 (see [LICENSE](LICENSE)). Commercial use requires written permission from Traver Farner.

Copyright (C) 2026 Traver Farner
