package com.twentyfourseven.myautosmart.radio

import org.junit.Assert.*
import org.junit.Test

class HondaRadioTest {
    @Test fun serialNormalizeAndFormat() {
        assertEquals("12345678", HondaRadio.normalizeSerial(" 1234-5678 "))
        assertEquals("1234 5678", HondaRadio.formatSerial("12345678"))
        assertNull(HondaRadio.normalizeSerial("abc"))
        assertNull(HondaRadio.normalizeSerial(""))
    }
    @Test fun codePlausibility() {
        assertTrue(HondaRadio.isPlausibleCode("12345"))
        assertTrue(HondaRadio.usesPresetDigitsOnly("12345"))
        assertFalse(HondaRadio.usesPresetDigitsOnly("12349"))
        assertFalse(HondaRadio.isPlausibleCode("123"))
        assertFalse(HondaRadio.isPlausibleCode("12a45"))
    }
}
