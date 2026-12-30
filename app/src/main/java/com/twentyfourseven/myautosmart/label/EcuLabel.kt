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
    enum class Maker { BOSCH, DENSO, DELPHI, SIEMENS_CONTINENTAL, GM, FCA_CONTINENTAL, UNKNOWN }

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
        val families = FAMILY.findAll(text).map { it.value }.distinct().toList()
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
