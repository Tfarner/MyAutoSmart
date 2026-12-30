package com.twentyfourseven.myautosmart.label

import org.junit.Assert.*
import org.junit.Test

class EcuLabelTest {
    @Test fun boschAndFamily() {
        val r = EcuLabel.parse("BOSCH 0 261 S04 123 MEVD17.2.6 Made in Hungary")
        assertEquals("0261S04123", r.candidates.first().normalized)
        assertTrue(r.familyTokens.contains("MEVD17.2.6"))
    }
    @Test fun denso() {
        val r = EcuLabel.parse("DENSO 89661-0K310 175800-1234")
        assertTrue(r.candidates.any { it.maker == EcuLabel.Maker.DENSO && it.normalized == "896610K310" })
    }
    @Test fun siemensAndGmFamily() {
        assertTrue(EcuLabel.parse("SIEMENS 5WK9 1234").candidates.isNotEmpty())
        assertTrue(EcuLabel.parse("GM E92 SERV NO 12673541").familyTokens.contains("E92"))
        assertTrue(EcuLabel.parse("CONTINENTAL GPEC2A").familyTokens.contains("GPEC2A"))
    }
    @Test fun matchScoreExactBeatsFamily() {
        val r = EcuLabel.parse("0 281 012 345 EDC17")
        val exact = EcuLabel.matchScore(r, "ECM Bosch EDC17", "0281012345")
        val familyOnly = EcuLabel.matchScore(r, "ECM Bosch EDC17", "Not recorded")
        assertTrue(exact > familyOnly && familyOnly > 0)
    }
    @Test fun junkYieldsNothing() {
        val r = EcuLabel.parse("HELLO WORLD NO NUMBERS HERE")
        assertTrue(r.candidates.isEmpty())
    }

    @Test fun fordPcmScreenshotLabel() {
        val r = EcuLabel.parse("CZP2 DPU-442 PCM-122 5C3A-12A650-KZC FoMoCo S/N RSXB0918UJ2L")
        assertTrue(r.candidates.any { it.maker == EcuLabel.Maker.FORD && it.normalized == "5C3A12A650KZC" })
        assertTrue(r.candidates.any { it.normalized == "CZP2" })
        assertTrue(r.familyTokens.contains("PCM-122"))
    }
    @Test fun fordPcmOcrGarbled() {
        val r = EcuLabel.parse("SC3A 12A65O KZC FOMOCO")
        assertTrue(r.candidates.any { it.normalized == "5C3A12A650KZC" })
    }
}
