package com.twentyfourseven.myautosmart.vin

import org.junit.Assert.*
import org.junit.Test

class VinTest {
    // Canonical example VIN from 49 CFR 565 / widely published check-digit example.
    private val good = "1M8GDM9AXKP042788"
    @Test fun validCheckDigitX() { assertEquals('X', Vin.computeCheckDigit(good)); assertTrue(Vin.isValid(good)) }
    @Test fun lowercaseAndWhitespaceNormalized() = assertTrue(Vin.isValid("  1m8gdm9axkp042788 "))
    @Test fun wrongCheckDigitRejected() = assertFalse(Vin.isValid("1M8GDM9A1KP042788"))
    @Test fun allOnesValid() = assertTrue(Vin.isValid("11111111111111111"))
    @Test fun illegalLettersRejected() { assertNull(Vin.computeCheckDigit("1M8GDM9AXKP04278I")); assertFalse(Vin.isValid("1M8GDM9AXKP0427O8")) }
    @Test fun wrongLengthRejected() { assertFalse(Vin.isValid("1M8GDM9AX")); assertNull(Vin.wmi("123")) }
    @Test fun modelYearNumericPos7Is1980s() = assertEquals(1989, Vin.modelYear(good)) // 'K', pos7 '9'
    @Test fun modelYearLetterPos7Is2010s() = assertEquals(2019, Vin.modelYear("1HGCV1F3XKA000000"))
    @Test fun yearCandidates() = assertEquals(listOf(2001, 2031), Vin.modelYearCandidates("1HGCM82631A004352"))
    @Test fun wmiAndManufacturer() { val d = Vin.decode("1HGCM82633A004352"); assertEquals("1HG", d.wmi); assertEquals("Honda (USA)", d.manufacturer); assertEquals("North America", d.region); assertTrue(d.valid) }
    @Test fun unknownWmiNotGuessed() = assertNull(Vin.manufacturer("9ZZZZZZZZZZZZZZZZ"))
}
