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

    @Test fun autoSnapStopsAt45FrameBudget() {
        val s = ScanText.AutoSnap()
        var stoppedAt = -1
        for (i in 1..100) if (s.onFrame(null, 0)) { stoppedAt = i; break }
        assertEquals(45, stoppedAt)
        assertEquals(45, s.frames)
        assertFalse(s.snappedEarly)
        assertNull(s.bestKey)
    }

    @Test fun autoSnapEarlyOnRepeatedHighConfidence() {
        val s = ScanText.AutoSnap()
        var stoppedAt = -1
        for (i in 1..45) if (s.onFrame("5C3A12A650KZC", 97)) { stoppedAt = i; break }
        assertTrue("stopped at $stoppedAt", stoppedAt in 10..15)
        assertTrue(s.snappedEarly)
        assertEquals("5C3A12A650KZC", s.bestKey)
        assertTrue(s.bestSightings >= 3)
    }

    @Test fun autoSnapLowConfidenceRunsFullBudgetAndKeepsBest() {
        val s = ScanText.AutoSnap()
        repeat(44) { assertFalse(s.onFrame("ABC123", 50)) }
        assertTrue(s.onFrame("ABC123", 50))
        assertFalse(s.snappedEarly)
        assertEquals("ABC123", s.bestKey)
        assertEquals(45, s.bestSightings)
    }

    @Test fun autoSnapRepeatedBeatsOneFrameFlukeAndReset() {
        val s = ScanText.AutoSnap()
        s.onFrame("FLUKE", 99)
        repeat(5) { s.onFrame("REAL", 99) }
        assertEquals("REAL", s.bestKey)
        s.reset()
        assertEquals(0, s.frames); assertNull(s.bestKey); assertFalse(s.stopped)
    }

    @Test fun scannedTextParsesToCandidateAndFamily() {
        val text = ScanText.accumulate("", "CONTINENTAL\n5WK9 1234\nSIMOS18", listOf("A2C1234567"))
        val result = EcuLabel.parse(text)
        assertTrue(result.candidates.isNotEmpty())
        assertTrue(result.familyTokens.contains("SIMOS18"))
    }
}
