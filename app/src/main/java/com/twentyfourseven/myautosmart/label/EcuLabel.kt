package com.twentyfourseven.myautosmart.label

/**
 * Pure, offline ECU-sticker parser: OCR/barcode text in, candidate part numbers
 * and module-family tokens out. No camera, network, or Android dependency here,
 * so it is unit-testable and keeps the app zero-permission until a camera UI is
 * deliberately added (see docs/github-sources-and-ecu-scan.md).
 *
 * Identification is a *candidate* only. A parsed number never proves a pinout:
 * match it against a sourced Module row and confirm the label by eye before wiring.
 */
object EcuLabel {
    enum class Maker { BOSCH, DENSO, DELPHI, SIEMENS_CONTINENTAL, GM, FCA_CONTINENTAL, FORD, HONDA_KEIHIN, HYUNDAI_KIA, SUBARU, NISSAN, MITSUBISHI, VAG, BMW, MERCEDES, MAZDA, MAGNETI_MARELLI, UNKNOWN }

    data class Candidate(val raw: String, val normalized: String, val maker: Maker, val kind: String, val confidence: Int)
    data class Result(val candidates: List<Candidate>, val familyTokens: List<String>, val cleanedText: String)

    // Bosch 10-digit hardware numbers commonly start 0 261 / 0 281 / 0 986 etc.
    private val BOSCH = Regex("""\b0[\s-]?2(?:61|81|86|87|80|65)[\s-]?[A-Z0-9]{3}[\s-]?\d{3}\b""")
    // Denso Toyota/Lexus ECU: 89661-xxxxx (also 8966x / 895xx variants).
    private val DENSO = Regex("""\b89[56]\d{2}[\s-]?[A-Z0-9]{5}\b""")
    // Siemens/Continental: 5WK / 5WP / 5WS + digits, Continental A2C + digits.
    private val SIEMENS = Regex("""\b5W[KPS]\d[\s-]?\d{3,5}\b|\bA2C\d{6,}\b""")
    // Delphi service numbers are long digit strings; keep low confidence.
    private val DELPHI = Regex("""\b(?:28|25)\d{6,8}\b""")
    // GM service/part numbers: 8 digits (low confidence on their own).
    private val GM_PART = Regex("""\b1[0-9]{7}\b""")
    // Ford/FoMoCo PCM: engineering number with 12A650 PCM base, e.g. 5C3A-12A650-KZC.
    // OCR variants: S for 5, O for 0 in 12A65O, dashes optional.
    private val FORD_PCM = Regex("""\b[0-9S][A-Z0-9]{3}[- ]?12A65[0O][- ]?[A-Z0-9]{2,3}\b""")
    private val FORD_ENG = Regex("""\b[0-9][A-Z][0-9][A-Z][- ]?[0-9A-Z]{5,6}[- ]?[A-Z0-9]{1,3}\b""")
    private val FORD_HW = Regex("""\b(?:DPU|PCM)[- ]?\d{3}\b""")
    private val FORD_CAL = Regex("""\b[A-Z]{3}[0-9]\b""")
    // Honda/Acura Keihin: 37820-XXX-XXX(X) (37805 software variant too).
    private val HONDA = Regex("""\b378(?:20|05)[- ]?[A-Z0-9]{3}[- ]?[A-Z0-9]{3,4}\b""")
    // Hyundai/Kia (Kefico/Bosch/Continental/Delphi): 391xx-xxxxx, immo 95440-xxxxx.
    private val HYUNDAI_KIA = Regex("""\b(?:391[0-9A-Z]{2}|95440)[- ]?[A-Z0-9]{5}\b""")
    // Subaru ECM: 22611 / 22765 + 5 alphanumerics.
    private val SUBARU = Regex("""\b22(?:611|765)[- ]?[A-Z0-9]{5}\b""")
    // Nissan: 23710-xxxxx ECM, Hitachi MECxx-xxx, A18/A56 maker numbers.
    private val NISSAN = Regex("""\b23710[- ]?[A-Z0-9]{5}\b|\bMEC[A-Z]?[- ]?[A-Z0-9]{2,4}(?:[- ]?[A-Z0-9]{3})?\b|\bA(?:18|56)[- ]?\d{3}[- ]?[A-Z0-9]{2,3}\b""")
    // Mitsubishi: 1860A/B/Cxxx, MN/MR + 6 digits, E6T maker numbers.
    private val MITSUBISHI = Regex("""\b1860[A-Z]\d{3}\b|\bM[NRT]\d{6}\b|\bE6T\d{5}\b""")
    // VAG: 03C906024A style (906/907 control-unit groups).
    private val VAG = Regex("""\b\d{2}[A-Z][\s-]?90[67][\s-]?\d{3}[\s-]?[A-Z0-9]{0,2}\b""")
    // BMW DME: 12 14 x xxx xxx / 7-digit 75xxxxx,86xxxxx (low conf alone).
    private val BMW = Regex("""\b12[\s-]?14[\s-]?\d[\s-]?\d{3}[\s-]?\d{3}\b""")
    // Mercedes: A 271 153 xx xx style.
    private val MERCEDES = Regex("""\bA[\s-]?\d{3}[\s-]?1\d{2}[\s-]?\d{2}[\s-]?\d{2}\b""")
    // FCA/Chrysler: P051xxxxxAA / 051xxxxxAA / 682xxxxxAA service numbers.
    private val FCA = Regex("""\bP?0(?:48|51|52)\d{5}[A-Z]{2}\b|\b68\d{6}[A-Z]{2}\b""")
    // Mazda: XXXX-18-881x ECM pattern.
    private val MAZDA = Regex("""\b[A-Z0-9]{4}[- ]?18[- ]?881[A-Z]?\b""")
    // Magneti Marelli IAW family + 8-digit maker numbers starting 51/55.
    private val MARELLI = Regex("""\bIAW\s?[0-9][A-Z0-9.]*\b""")
    // Denso/Hitachi TN maker numbers: 175800-xxxx, 112000-xxxx.
    // Kefico supplier HW: 9030930434F style.
    private val KEFICO_HW = Regex("""\b90(?:30|31|01|11|12)\d{6}[A-Z]{0,2}\b""")
    // Bosch software number 1037xxxxxx / 10SWxxxxxx.
    private val BOSCH_SW = Regex("""\b(?:1037|10SW)\d{6}\b""")
    private val TN_MAKER = Regex("""\b(?:175800|112000|275800)[- ]?\d{4}\b""")
    private val FAMILY = Regex(
        """\b(?:MEVD17(?:\.\d)?(?:\.[0-9A-Z])?|MEVD13|MED17(?:\.\d)?|MED9(?:\.\d)?|ME17(?:\.\d+(?:\.\d+)?)?|MEG17(?:\.\d+(?:\.\d+)?)?|ME9(?:\.\d)?|ME7(?:\.\d+(?:\.\d+)?)?|M7\.9(?:\.\d)?|MG1[A-Z0-9]*|MD1[A-Z0-9]*|EDC17[A-Z0-9]*|EDC16[A-Z0-9]*|EDC15[A-Z0-9]*|PCR2\.1|SIMOS\d*(?:\.\d+)?|SIM2K[- ]?\d+|SID\d+|MSD\d+|MSV\d+|MSS\d+|DCM\d+(?:\.\d)?|DDCR|HSFI(?:[- ]?\d(?:\.\d)?)?|GPEC[0-9A-Z]*|E(?:38|39|40|67|78|80|82|83|84|87|88|89|90|91|92|93|98|99)|T87|T93|P0[15]|P59|LS1B|CAS[0-9+]*|FEM|BDC|FRM|KVM|RFA|CPEGD[0-9.]*|EMS\d+|IAW[0-9][A-Z0-9.]*|KEFICO|KEIHIN|NGC[34]|SBEC|CRD[23]|MT8[06]|MULTEC|SIRIUS32|SIM266|ME2\.[18]|CDI|DME|DDE|HITACHI|DENSO|DELPHI|CONTINENTAL|SIEMENS|BOSCH|FOMOCO)\b"""
    )

    fun normalizeOcr(text: String): String = text.uppercase().replace('|', '1')

    fun parse(ocrText: String): Result {
        val text = ocrText.uppercase()
        val out = mutableListOf<Candidate>()
        fun add(rx: Regex, maker: Maker, kind: String, conf: Int) {
            rx.findAll(text).forEach { m ->
                val norm = m.value.replace(Regex("""[\s-]"""), "")
                if (out.none { it.normalized == norm }) out += Candidate(m.value, norm, maker, kind, conf)
            }
        }
        add(BOSCH, Maker.BOSCH, "Bosch hardware number", 90)
        add(DENSO, Maker.DENSO, "Denso part number", 90)
        add(SIEMENS, Maker.SIEMENS_CONTINENTAL, "Siemens/Continental number", 85)
        add(DELPHI, Maker.DELPHI, "Possible Delphi service number", 55)
        add(GM_PART, Maker.GM, "Possible GM service number", 45)
        add(HONDA, Maker.HONDA_KEIHIN, "Honda/Acura Keihin ECU part number", 92)
        add(HYUNDAI_KIA, Maker.HYUNDAI_KIA, "Hyundai/Kia ECU part number (Kefico/Bosch/Continental)", 88)
        add(SUBARU, Maker.SUBARU, "Subaru ECM part number", 90)
        add(NISSAN, Maker.NISSAN, "Nissan/Hitachi ECU part number", 85)
        add(MITSUBISHI, Maker.MITSUBISHI, "Mitsubishi ECU part number", 85)
        add(VAG, Maker.VAG, "VW/Audi control-unit part number", 85)
        add(BMW, Maker.BMW, "BMW DME part number", 80)
        add(MERCEDES, Maker.MERCEDES, "Mercedes control-unit part number", 80)
        add(FCA, Maker.FCA_CONTINENTAL, "FCA/Chrysler PCM part number", 82)
        add(MAZDA, Maker.MAZDA, "Mazda ECM part number", 85)
        add(MARELLI, Maker.MAGNETI_MARELLI, "Magneti Marelli IAW ECU family", 85)
        add(KEFICO_HW, Maker.HYUNDAI_KIA, "Kefico supplier hardware number", 80)
        add(BOSCH_SW, Maker.BOSCH, "Bosch software number", 75)
        add(TN_MAKER, Maker.DENSO, "Denso/Hitachi maker (TN) number", 70)
        // Ford: normalize OCR S->5 / O->0 only inside matched PCM number
        FORD_PCM.findAll(text).forEach { m ->
            var norm = m.value.replace(Regex("""[\s-]"""), "")
            if (norm.startsWith("S")) norm = "5" + norm.drop(1)
            norm = norm.replace("12A65O", "12A650")
            if (out.none { it.normalized == norm }) out += Candidate(m.value, norm, Maker.FORD, "Ford/FoMoCo PCM part number", 92)
        }
        val fordContext = text.contains("FOMOCO") || text.contains("FORD") || FORD_PCM.containsMatchIn(text) || FORD_HW.containsMatchIn(text)
        if (fordContext) {
            add(FORD_HW, Maker.FORD, "Ford PCM hardware/calibration family", 75)
            // tear-tag calibration e.g. CZP2, only with Ford context
            FORD_CAL.findAll(text).forEach { m ->
                if (out.none { it.normalized == m.value }) out += Candidate(m.value, m.value, Maker.FORD, "Ford calibration / tear-tag", 70)
            }
        } else {
            add(FORD_ENG, Maker.FORD, "Possible Ford engineering number", 40)
        }
        val families = (FAMILY.findAll(text).map { it.value } +
            FORD_HW.findAll(text).map { it.value.replace(" ", "-") } +
            (if (fordContext) sequenceOf("FoMoCo", "PCM") else emptySequence())
            ).distinct().toList()
        return Result(out.sortedByDescending { it.confidence }, families, text)
    }

    /**
     * Score a sourced module (type + partNumbers + notes) against a scan.
     * Exact part-number hit >> family-token hit. Caller must still show the
     * module's verification status/warnings; a match does not verify pins.
     */
    fun matchScore(result: Result, moduleType: String, partNumbers: String, notes: String = ""): Int {
        val hay = (moduleType + " " + partNumbers + " " + notes).uppercase().replace(Regex("""[\s-]"""), "")
        var score = 0
        result.candidates.forEach { if (hay.contains(it.normalized)) score += it.confidence }
        result.familyTokens.forEach { if (hay.contains(it.replace(".", "")) || hay.contains(it)) score += 40 }
        return score
    }
}
