package com.twentyfourseven.myautosmart.vin

import org.junit.Assert.*
import org.junit.Test

class VinScanTest {
    private val vin = "1HGCM82633A004352" // known check-digit-valid example

    @Test fun barcodeExact() {
        val c = VinScan.extract("", listOf(vin))
        assertEquals(vin, c.first().vin); assertEquals(100, c.first().confidence)
        assertTrue(c.first().corrections.isEmpty())
    }

    @Test fun code39LeadingI() {
        assertEquals(vin, VinScan.extract("", listOf("I$vin")).first().vin)
    }

    @Test fun ocrSpacesAndLineBreak() {
        val c = VinScan.extract("VIN 1HGCM8263\n3A004352", emptyList())
        assertEquals(vin, c.first().vin)
    }

    @Test fun damagedOandIcorrectedOnlyWithCheckDigit() {
        // 0 read as O, 1 read as I: invalid VIN chars, fix must validate.
        val damaged = "IHGCM82633AOO4352"
        val c = VinScan.extract(damaged, emptyList())
        assertEquals(vin, c.first().vin)
        assertTrue(c.first().corrections.isNotEmpty())
        assertTrue(c.first().checkDigitValid)
    }

    @Test fun confusableSwapRecovered() {
        // 5 read as S at position 8 (82633 -> 8263S... use a VIN with 5):
        val withFive = "1HGCM82633A004352".replaceRange(7, 8, "5")
        // Only meaningful if that variant itself is check-valid; instead damage
        // the real VIN: position 6 '8' read as 'B'.
        val damaged = vin.replaceRange(5, 6, "B")
        assertFalse(Vin.isValid(damaged))
        val c = VinScan.extract(damaged, emptyList())
        assertTrue(c.any { it.vin == vin })
    }

    @Test fun unfixableJunkOffersNothing() {
        assertTrue(VinScan.extract("XXXXXXXXXXXXXXXXX", emptyList()).isEmpty())
        assertTrue(VinScan.extract("HELLO WORLD", emptyList()).isEmpty())
    }

    @Test fun partialVin() {
        val p = VinScan.partial("1HGCM82633A00", emptyList())
        assertNotNull(p); assertEquals(3, p!!.missing)
    }

    @Test fun multiFrameVotingRecoversConsensus() {
        val voter = VinScan.Voter()
        // Each frame damages a different character; majority per position wins.
        voter.addFrame(vin.replaceRange(0, 1, "I"), emptyList())
        voter.addFrame(vin.replaceRange(13, 14, "O"), emptyList())
        voter.addFrame(vin, emptyList())
        voter.addFrame(vin, emptyList())
        val c = voter.candidate()
        assertNotNull(c); assertEquals(vin, c!!.vin)
        assertTrue(c.confidence in 1..99)
    }

    @Test fun voterEmptyIsNull() {
        assertNull(VinScan.Voter().candidate())
    }
}
