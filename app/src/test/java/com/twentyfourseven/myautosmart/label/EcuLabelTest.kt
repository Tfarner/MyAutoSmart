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
}
