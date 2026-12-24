package com.pocketledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun formatGroupsThousands() {
        assertEquals("9,876.50", Money.fmt(987650))
        assertEquals("0.00", Money.fmt(0))
        assertEquals("1,000.00", Money.fmt(100000))
        assertEquals("-25.00", Money.fmt(-2500))
        assertEquals("¥1,234.56", Money.yuan(123456))
        assertEquals("-¥1,234.56", Money.yuan(-123456))
    }

    @Test
    fun budgetAndTransactionValuesRoundTripInEditors() {
        for (amount in listOf(75L, 123456L, 100000L, 12345678L)) {
            assertEquals(amount, Money.parse(Money.input(amount)))
        }
    }

    @Test
    fun parseAcceptsPlainAndDecimal() {
        assertEquals(2500L, Money.parse("25"))
        assertEquals(2550L, Money.parse("25.5"))
        assertEquals(2550L, Money.parse("25.50"))
        assertEquals(75L, Money.parse("0.75"))
        assertEquals(0L, Money.parse("0"))
        assertEquals(2500L, Money.parse("25."))
    }

    @Test
    fun parseRejectsInvalid() {
        assertNull(Money.parse(""))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse("1.234"))
        assertNull(Money.parse("-5"))
        assertNull(Money.parse("1,234"))
        assertNull(Money.parse("."))
    }

    @Test
    fun parseDecimalHandlesCsvAmounts() {
        assertEquals(987650L, Money.parseDecimal("9876.50"))
        assertEquals(4L, Money.parseDecimal("0.04"))
        assertNull(Money.parseDecimal("x"))
    }
}
