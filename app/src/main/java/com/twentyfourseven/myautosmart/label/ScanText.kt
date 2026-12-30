package com.twentyfourseven.myautosmart.label

/**
 * Pure helpers for the live camera scan: merge ML Kit OCR text + barcode
 * payloads from successive frames into one stable string for [EcuLabel.parse],
 * and decide when a new frame is worth analyzing. No Android dependency.
 */
object ScanText {
    /** Minimum gap between analyzed frames; OCR on every frame wastes battery/heat. */
    const val MIN_FRAME_INTERVAL_MS = 350L

    fun shouldAnalyze(nowMs: Long, lastAnalyzedMs: Long, paused: Boolean): Boolean =
        !paused && nowMs - lastAnalyzedMs >= MIN_FRAME_INTERVAL_MS

    /**
     * Merge frame texts, dropping blank/duplicate lines (case-insensitive) while
     * keeping first-seen order, so a part number read once stays even if a later
     * blurry frame misses it.
     */
    fun merge(vararg texts: String): String {
        val seen = LinkedHashSet<String>()
        val lines = mutableListOf<String>()
        texts.forEach { text ->
            text.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.isNotEmpty() && seen.add(line.uppercase())) lines += line
            }
        }
        return lines.joinToString("\n")
    }

    /** Accumulate: previous merged text + this frame's OCR + barcode payloads. */
    fun accumulate(previous: String, ocrText: String, barcodePayloads: List<String>): String =
        merge(previous, ocrText, barcodePayloads.joinToString("\n"))
}
