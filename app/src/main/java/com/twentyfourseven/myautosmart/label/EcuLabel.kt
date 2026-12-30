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
    enum class Maker { BOSCH, DENSO, DELPHI, SIEMENS_CONTINENTAL, GM, FCA_CONTINENTAL, FORD, UNKNOWN }

    data class Candidate(val raw: String, val normalized: String, val maker: Maker, val kind: String, val confidence: Int)
    data class Result(val candidates: List<Candidate>, val familyTokens: List<String>, val cleanedText: String)

    // Bosch 10-digit hardware numbers commonly start 0 261 / 0 281 / 0 986 etc.
    private val BOSCH = Regex("""\b0[\s-]?2(?:61|81|86|87)[\s-]?[A-Z0-9]{3}[\s-]?\d{3}\b""")
    // Denso Toyota/Lexus ECU: 89661-xxxxx (also 8966x / 895xx variants).
    private val DENSO = Regex("""\b89[56]\d{2}[\s-]?[A-Z0-9]{5}\b""")
    // Siemens/Continental: 5WK / 5WP / 5WS + digits, Continental A2C + digits.
    private val SIEMENS = Regex("""\b5W[KPS]\d[\s-]?\d{3,5}\b|\bA2C\d{6,}\b""")
    // Delphi service numbers are long digit strings; keep low confidence.
    private val DELPHI = Regex("""\b(?:28|25)\d{6}\b""")
    // GM service/part numbers: 8 digits (low confidence on their own).
    private val GM_PART = Regex("""\b1[0-9]{7}\b""")
    // Ford/FoMoCo PCM: engineering number with 12A650 PCM base, e.g. 5C3A-12A650-KZC.
    // OCR variants: S for 5, O for 0 in 12A65O, dashes optional.
    private val FORD_PCM = Regex("""\b[0-9S][A-Z0-9]{3}[- ]?12A65[0O][- ]?[A-Z0-9]{2,3}\b""")
    private val FORD_ENG = Regex("""\b[0-9][A-Z][0-9][A-Z][- ]?[0-9A-Z]{5,6}[- ]?[A-Z0-9]{1,3}\b""")
    private val FORD_HW = Regex("""\b(?:DPU|PCM)[- ]?\d{3}\b""")
    private val FORD_CAL = Regex("""\b[A-Z]{3}[0-9]\b""")
    private val FAMILY = Regex(
        """\b(?:MEVD17(?:\.\d)?(?:\.[0-9A-Z])?|MED17(?:\.\d)?|ME17(?:\.\d)?|EDC17[A-Z0-9]*|EDC16[A-Z0-9]*|ME7(?:\.\d)?|SIMOS\d*|SID\d+|MSD\d+|MSV\d+|DCM\d+(?:\.\d)?|GPEC[0-9A-Z]*|E(?:38|67|78|80|82|83|84|87|88|89|90|91|92|93|98|99)|P0[15]|P59|LS1B|CAS[0-9+]*|FEM|BDC|FRM|KVM|RFA)\b"""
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
