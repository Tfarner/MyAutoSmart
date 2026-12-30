package com.twentyfourseven.myautosmart.label

import org.junit.Assert.*
import org.junit.Test

class ScanTextTest {
    @Test fun mergeDedupesCaseInsensitiveAndBlanks() {
        val merged = ScanText.merge("BOSCH\n0 261 S04 123\n", "bosch\nMEVD17.2.6\n  \n")
        assertEquals("BOSCH\n0 261 S04 123\nMEVD17.2.6", merged)
    }

    @Test fun accumulateKeepsEarlierReadAndAddsBarcode() {
        val first = ScanText.accumulate("", "DENSO 89661-0K310", emptyList())
        val second = ScanText.accumulate(first, "blurry frame", listOf("896610K310"))
        val result = EcuLabel.parse(second)
        assertTrue(result.candidates.any { it.normalized == "896610K310" })
    }

    @Test fun throttleAndPause() {
        assertFalse(ScanText.shouldAnalyze(1000, 900, paused = false))
        assertTrue(ScanText.shouldAnalyze(2000, 900, paused = false))
        assertFalse(ScanText.shouldAnalyze(5000, 900, paused = true))
    }

    @Test fun scannedTextParsesToCandidateAndFamily() {
        val text = ScanText.accumulate("", "CONTINENTAL\n5WK9 1234\nSIMOS18", listOf("A2C1234567"))
        val result = EcuLabel.parse(text)
        assertTrue(result.candidates.isNotEmpty())
        assertTrue(result.familyTokens.contains("SIMOS18"))
    }
}
