package com.twentyfourseven.myautosmart.label

/**
 * Pure helpers for the live camera scan: merge ML Kit OCR text + barcode
 * payloads from successive frames into one stable string for [EcuLabel.parse],
 * and decide when a new frame is worth analyzing. No Android dependency.
 */
object ScanText {
    /** Minimum gap between analyzed frames; OCR on every frame wastes battery/heat. */
    const val MIN_FRAME_INTERVAL_MS = 200L

    /** Hard cap on analyzed frames per scan session (Traver: 40-50, then stop). */
    const val FRAME_BUDGET = 45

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

    /**
     * Auto-snap session: analyze at most [budget] frames, tracking the best
     * match seen (same key sighted repeatedly beats a one-frame fluke).
     * Stops early only on a repeated high-confidence match; otherwise stops
     * at the budget and the caller freezes/shows the best match found.
     * Score is 0-100 (ECU candidate confidence, or VIN candidate confidence).
     */
    class AutoSnap(val budget: Int = FRAME_BUDGET) {
        var frames = 0; private set
        var bestKey: String? = null; private set
        var bestScore = 0; private set
        var bestSightings = 0; private set
        var stopped = false; private set
        /** True if stopped early on confidence, false if budget ran out. */
        var snappedEarly = false; private set
        private val sightings = mutableMapOf<String, Int>()
        private val bestScoreByKey = mutableMapOf<String, Int>()

        fun reset() {
            frames = 0; bestKey = null; bestScore = 0; bestSightings = 0
            stopped = false; snappedEarly = false
            sightings.clear(); bestScoreByKey.clear()
        }

        /**
         * Feed one analyzed frame's best match (null if nothing read).
         * Returns true when scanning should stop (snap/freeze now).
         */
        fun onFrame(key: String?, score: Int): Boolean {
            if (stopped) return true
            frames++
            if (key != null && score > 0) {
                sightings[key] = (sightings[key] ?: 0) + 1
                if (score > (bestScoreByKey[key] ?: 0)) bestScoreByKey[key] = score
                // Rank by score, tie-break by sightings: a repeated read wins.
                val ranked = bestScoreByKey.entries.maxWithOrNull(
                    compareBy<Map.Entry<String, Int>> { it.value }
                        .thenBy { sightings[it.key] ?: 0 }
                )
                if (ranked != null) {
                    bestKey = ranked.key; bestScore = ranked.value
                    bestSightings = sightings[ranked.key] ?: 0
                }
            }
            val confident = frames >= MIN_EARLY_FRAMES && when {
                bestScore >= 95 -> bestSightings >= 3
                bestScore >= 85 -> bestSightings >= 5
                bestScore >= 70 -> bestSightings >= 9
                else -> false
            }
            if (confident) { stopped = true; snappedEarly = true }
            else if (frames >= budget) stopped = true
            return stopped
        }

        companion object { const val MIN_EARLY_FRAMES = 10 }
    }
}
