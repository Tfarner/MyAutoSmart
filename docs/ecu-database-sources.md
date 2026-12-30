# ECU database sources (researched 2026-12-29)

## Bottom line
No robust, bulk, licensable ECU part-number database exists covering all makes.
Large catalogues (TecDoc, Hollander, dealer EPCs, tuning-file archives) are
proprietary — link/report only, do not copy. LockTechTools therefore ships a
**parser + family-taxonomy layer** (part-number formats are facts, cited below)
plus its own sourced module records. Verification counts stay honest: a parsed
label never verifies a pinout.

## Sources evaluated
| Source | Licence | Use |
|---|---|---|
| v-arapidis/openremap-core (38 ECU family extractors) | MIT | Family taxonomy/detection-token reference with attribution; no part-number table; check THIRD_PARTY.md before using checksum data |
| Elitoow/ecu-atlas | MIT (synthetic data only) | Schema/import design only; real DB private |
| bad-antics/blackflag-ecu | MIT claimed | Verify data provenance file-by-file before any import; counts unverified |
| bchaintreuil/renault-5-e-tech-obd | MIT + CC-BY-SA-4.0 | 24-ECU single-model inventory, attribution + share-alike |
| OBDb | CC-BY-SA-4.0 | OBD/UDS signal definitions, not part numbers |
| gediz/bmw-unified-db | Mixed; BMW-derived layers not open | Schema design reference only; do not copy BMW data |
| sostisoft/ecu-definitions, nyetlabs/ecu-shape, ctabuyo/romHEX14-community | No licence / unverified | Link/report only; family-name checklist |
| RomRaider definitions | GPL / no licence on defs | Link/report only |
| typhoniks Bosch/Siemens/Delphi pinouts, hondabase/ecu-pinouts | None | Link only (PR #4) |
| Chookees/ECU_TCU_Files, DaVinci/OrigBin catalogues, TecDoc/Hollander/EPC | Proprietary / do-not-distribute | Do not use |

## Part-number formats integrated in EcuLabel (facts, with sources)
- Honda/Acura Keihin `37820-XXX-XXX(X)` — hamotorsports.com ECU list, Honda DreamShop catalogue
- Toyota Denso `89661/89663/89666-xxxxx`, TN maker numbers — Toyota parts catalogue, auto-remap Denso guide
- Nissan/Hitachi `23710-xxxxx`, `MEC...`, `A18/A56` — Empire Automotive Nissan guide, ecu-repairs Hitachi MEC
- Mitsubishi `1860A/B/Cxxx`, `MN/MR/MDxxxxxx`, `E6Txxxxx`
- Hyundai/Kia `391xx-xxxxx`, Kefico supplier `90xxxxxxxx`, families SIM2K/CPEGD/ME17.9/MEG17.9 — Empire Hyundai/Kia guide, Actronics Kefico
- Subaru `22611/22765xxxxx` — Subaru OEM DTC bulletin examples
- Ford/FoMoCo `XXXX-12A650-XXX` + tear-tag — Empire Ford guide, Ford Performance instructions
- GM 8-digit service number (context required, low confidence alone), families E38/E67/E78/E92/P01/P59
- FCA/Chrysler `P0xxxxxxxxAA`/`68xxxxxxAA`, families GPEC/NGC — Empire Chrysler guide
- VAG `xxX906/907xxx` — VAG FRF part-number guides
- BMW `1214xxxxxxx` DME, Mercedes `A xxx 1xx xx xx`
- Mazda `XXXX-18-881x`, Magneti Marelli `IAW...`
- Bosch HW `0261/0281...`, SW `1037/10SW...`, families ME/MED/MEVD/EDC/MG1/MD1 — Bosch number guides (origbin, tunerfile, ecu-repairs)
- Siemens/Continental `5WK/5WP/5WS/A2C...`, families SIMOS/SID/MSD/MSV — Siemens/Continental number guides
- Delphi family-first (DCM/CRD/MT80/MT86/Multec); numbers are OEM-format, no standalone regex

Ambiguity rule: bare 7/8-digit numbers (GM/Chrysler/BMW short form) are
low-confidence candidates only; a family/context token is required to trust them.
