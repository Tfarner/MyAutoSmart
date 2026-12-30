# ECU pinout external sources — evaluation (2026-12-29)

Searched GitHub repositories for "ecu pinouts" / "ecu pinout".
No pin-level data was copied into `reference_data.json` from these repos:
the substantive collections have no license, and MyAutoSmart pin rows
require >=2 distinct sources (see dataset seeder rules). Links below are
for bench cross-checking / future permission requests only.

| Repo | License | Content | Decision |
|---|---|---|---|
| typhoniks/Bosch-ECU-Pinout | none found | 110 Bosch EDC17/EDC7/ME/M connector diagrams (images) | Link only, do not copy |
| typhoniks/Siemens-ECU-Pinout | none found | 74 Siemens SID/Simos/MSD/MSV/SIM/EMS/PPD diagrams | Link only, do not copy |
| typhoniks/Delphi-ECU-Pinout | none found | 23 Delphi DCM/HSFI/DDCR diagrams | Link only, do not copy |
| hondabase/ecu-pinouts | none found | Honda OBD0/OBD1 pinout JSON | Link only, do not copy |
| ajm113/vehicle-pinouts | CC0-1.0 | Hyundai Accent RB / Accent LC placeholders, index files empty (0 bytes) | Allowable, but no data to import yet |
| OpenGK-org/ecu-reverse-engineering | GPL-3.0 | Siemens SIMK43/SIMK41 (Hyundai/Kia 5WY19) KiCad schematic/PCB, harness pinout | Not imported: GPL copyleft + KiCad format, single-source |
| kumarpriyanshu02064-oss/ECM-PINOUT | MIT | README + LICENSE only, no pinout data | Nothing to import |
| adonis688/ecupinout (+ .github.io copies) | none found | README only | Skip |
| manin222222n-hub/ecu-pinout-updates | none found | manifest.json + images, provenance unclear | Skip |
| RA007-bot/ecu-pinout-finder | none found | Single HTML file | Skip |

## Next steps to actually add pins
1. Ask typhoniks / hondabase for a license (MIT/CC-BY) or written permission, or
2. Independently verify bench pins (KL30/KL15/KL31/CAN-H/CAN-L/boot) from a
   second source per ECU, then add rows with both source URLs,
   verificationCount = distinct source URLs, status per seeder rules,
   pending Traver's bench sign-off.
