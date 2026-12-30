package com.twentyfourseven.myautosmart.vin

/**
 * Robust VIN extraction from damaged/hard-to-see plates: ML Kit barcode
 * (Code 39 door-jamb labels) + OCR text, multi-frame voting, and OCR
 * charset correction gated by the ISO 3779 check digit.
 *
 * Original code. GitHub VIN scanners checked 2026-12-29: bees4honey/
 * mobile_vin_scanner, pixo-vin SDKs, tony-xlh/Android-VIN-Scanner,
 * JJayyyy/VinOcrModule — no license found, not copied. flutter-devs/
 * vin_scanner is MIT but is Flutter + ML Kit barcode only, which this app
 * already has natively. Correction is NEVER applied silently: a corrected
 * VIN is only offered when its check digit validates, and the user confirms
 * it in the editable field before use.
 */
object VinScan {
    enum class Source { BARCODE, OCR, MANUAL }
    data class Candidate(
        val vin: String, val source: Source, val confidence: Int,
        val corrections: List<String>, val checkDigitValid: Boolean,
    )
    data class Partial(val text: String, val source: Source, val missing: Int)

    // Characters that never appear in a VIN, and what OCR usually meant.
    private val INVALID_FIX = mapOf('O' to '0', 'Q' to '0', 'I' to '1')
    // Look-alike pairs OCR swaps on stamped/etched plates. Tried only when the
    // result's check digit validates, so a swap can never invent a VIN.
    private val CONFUSABLE = mapOf(
        'S' to '5', '5' to 'S', 'B' to '8', '8' to 'B', 'Z' to '2', '2' to 'Z',
        'G' to '6', '6' to 'G', 'A' to '4', '4' to 'A', 'T' to '7', '7' to 'T',
        'D' to '0', '0' to 'D', 'U' to 'V', 'V' to 'U', 'M' to 'N', 'N' to 'M',
    )

    private fun clean(text: String) = text.uppercase().filter { it.isLetterOrDigit() }

    /** 17-char windows from cleaned text (handles spaces/hyphens/line breaks in OCR). */
    fun windows(text: String): List<String> {
        val c = clean(text)
        if (c.length < 17) return emptyList()
        return (0..c.length - 17).map { c.substring(it, it + 17) }.distinct()
    }

    /** Apply mandatory I/O/Q fixes; returns fixed string + human-readable corrections. */
    fun fixInvalidChars(vin: String): Pair<String, List<String>> {
        val notes = mutableListOf<String>()
        val fixed = vin.mapIndexed { i, ch ->
            INVALID_FIX[ch]?.also { notes += "pos ${i + 1}: $ch→$it" } ?: ch
        }.joinToString("")
        return fixed to notes
    }

    /**
     * All check-digit-valid readings of a 17-char string: as-is, I/O/Q-fixed,
     * and 1–2 confusable swaps that make the check digit validate.
     */
    fun validReadings(raw: String, source: Source): List<Candidate> {
        if (raw.length != 17) return emptyList()
        val baseConf = if (source == Source.BARCODE) 100 else 95
        val out = mutableListOf<Candidate>()
        fun offer(vin: String, notes: List<String>, penalty: Int) {
            if (Vin.isValid(vin) && out.none { it.vin == vin }) {
                out += Candidate(vin, source, baseConf - penalty, notes, true)
            }
        }
        offer(raw, emptyList(), 0)
        val (fixed, fixNotes) = fixInvalidChars(raw)
        if (fixed != raw) offer(fixed, fixNotes, 5 * fixNotes.size)
        // Damaged plate: try swapping look-alikes (from the I/O/Q-fixed form).
        val start = fixed
        for (i in start.indices) {
            val alt = CONFUSABLE[start[i]] ?: continue
            val one = start.replaceRange(i, i + 1, alt.toString())
            offer(one, fixNotes + "pos ${i + 1}: ${start[i]}→$alt", 10)
        }
        if (out.isEmpty()) { // two swaps only if nothing simpler validates
            outer@ for (i in start.indices) {
                val a1 = CONFUSABLE[start[i]] ?: continue
                for (j in i + 1 until start.length) {
                    val a2 = CONFUSABLE[start[j]] ?: continue
                    val two = start.replaceRange(i, i + 1, a1.toString())
                        .replaceRange(j, j + 1, a2.toString())
                    offer(two, fixNotes + listOf("pos ${i + 1}: ${start[i]}→$a1", "pos ${j + 1}: ${start[j]}→$a2"), 20)
                    if (out.size >= 5) break@outer
                }
            }
        }
        return out.sortedByDescending { it.confidence }
    }

    /** Extract ranked candidates from one frame's OCR text + barcode payloads. */
    fun extract(ocrText: String, barcodePayloads: List<String>): List<Candidate> {
        val all = mutableListOf<Candidate>()
        barcodePayloads.forEach { payload ->
            windows(payload).forEach { all += validReadings(it, Source.BARCODE) }
            // Code 39 VIN labels sometimes carry a leading 'I' identifier char.
            val c = clean(payload)
            if (c.length == 18 && c.first() == 'I') all += validReadings(c.drop(1), Source.BARCODE)
        }
        // OCR: check each line and the whole blob (VIN split across lines).
        val chunks = ocrText.lineSequence().toList() + ocrText
        chunks.forEach { chunk -> windows(chunk).forEach { all += validReadings(it, Source.OCR) } }
        return all.groupBy { it.vin }.map { (_, v) -> v.maxBy { it.confidence } }
            .sortedByDescending { it.confidence }
    }

    /** Best partial (11–16 chars) when damage hides part of the VIN. */
    fun partial(ocrText: String, barcodePayloads: List<String>): Partial? {
        val texts = barcodePayloads.map { it to Source.BARCODE } +
            ocrText.lineSequence().map { it to Source.OCR }
        return texts.mapNotNull { (t, src) ->
            val c = clean(t)
            // Longest run that could be a VIN fragment (letters/digits, I/O/Q allowed pre-fix).
            if (c.length in 11..16) Partial(fixInvalidChars(c).first, src, 17 - c.length) else null
        }.maxByOrNull { it.text.length }
    }

    /**
     * Multi-frame voting: each frame's best raw 17-char reading votes per
     * position. Consensus strengthens characters seen repeatedly and can
     * recover a VIN no single damaged frame read cleanly. A consensus is
     * only offered if its check digit validates (after I/O/Q fixes).
     */
    class Voter {
        private val votes = Array(17) { mutableMapOf<Char, Int>() }
        var frames = 0; private set

        fun addFrame(ocrText: String, barcodePayloads: List<String>) {
            val readings = barcodePayloads.flatMap { windows(it) } +
                ocrText.lineSequence().flatMap { windows(it) }
            if (readings.isEmpty()) return
            frames++
            // Barcode readings are exact; weight them triple.
            barcodePayloads.flatMap { windows(it) }.forEach { vote(it, 3) }
            ocrText.lineSequence().flatMap { windows(it) }.forEach { vote(it, 1) }
        }

        private fun vote(reading: String, weight: Int) {
            reading.forEachIndexed { i, ch -> votes[i][ch] = (votes[i][ch] ?: 0) + weight }
        }

        /** Consensus string + per-position agreement (0..1), or null before any frame. */
        fun consensus(): Pair<String, List<Float>>? {
            if (frames == 0) return null
            val chars = CharArray(17); val agreement = MutableList(17) { 0f }
            for (i in 0 until 17) {
                val total = votes[i].values.sum()
                if (total == 0) return null
                val (ch, count) = votes[i].maxBy { it.value }
                chars[i] = ch; agreement[i] = count.toFloat() / total
            }
            return String(chars) to agreement
        }

        /** Check-digit-valid candidate from consensus, confidence scaled by agreement. */
        fun candidate(): Candidate? {
            val (raw, agreement) = consensus() ?: return null
            val best = validReadings(raw, Source.OCR).firstOrNull() ?: return null
            val scaled = (best.confidence * agreement.average()).toInt().coerceIn(1, 99)
            return best.copy(confidence = scaled, corrections = best.corrections + "multi-frame consensus ($frames frames)")
        }
    }
}
