package com.twentyfourseven.myautosmart.data

import org.junit.Assert.*
import org.junit.Test

class MoneyTest {
    @Test fun parseAndFormat() {
        assertEquals(125050L, Money.parseToCents("$1,250.50"))
        assertEquals(30000L, Money.parseToCents("300"))
        assertEquals(0L, Money.parseToCents(""))
        assertEquals("$1250.50", Money.format(125050))
        assertEquals("300.00", Money.editText(30000))
        assertEquals("", Money.editText(0))
    }
}
