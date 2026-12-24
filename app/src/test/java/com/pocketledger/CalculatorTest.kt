package com.pocketledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorTest {
    private fun keys(input: String) = input.fold(Calculator()) { calc, key -> calc.press(key) }

    @Test fun decimalsAndLeadingZerosAreHandledPerOperand() {
        val calc = keys("0001.2.34+.056")
        assertEquals("1.23+0.05", calc.expression)
        assertEquals(128L, calc.cents)
        assertEquals("0.1", keys(".1").expression)
    }

    @Test fun saveAndEqualsRespectPrecedenceAndLeftAssociativity() {
        val calc = keys("10-2×3+8÷4×2")
        assertEquals(800L, calc.cents)
        assertEquals("8", calc.press('=').expression)
        assertEquals(200L, keys("16÷4÷2").cents)
    }

    @Test fun roundsOnlyTheFinalAmountToCents() {
        assertEquals(30L, keys("0.1+0.2").cents)
        assertEquals(100L, keys("1÷3×3").cents)
        assertEquals(1L, keys("0.01÷2").cents)
        assertEquals(67L, keys("2÷3=").cents)
    }

    @Test fun incompleteAndZeroDivisorCanBeCorrectedButNotSaved() {
        val pending = keys("12+÷")
        assertEquals("12÷", pending.expression)
        assertFalse(pending.canSave)
        assertEquals(pending, pending.press('='))
        val invalid = pending.press('0')
        assertTrue(invalid.divisionByZero)
        assertFalse(invalid.canSave)
        assertEquals(invalid, invalid.press('='))
        assertEquals(400L, invalid.press('3').cents)
    }

    @Test fun zeroNegativeAndOutOfRangeTotalsCannotBeSaved() {
        assertFalse(keys("1-1=").canSave)
        assertFalse(keys("2-5=").canSave)
        assertEquals(100L, keys("2-5=+4").cents)
        assertEquals("999999999", keys("9999999991").expression)
        val overflow = keys("999999999.99+0.01")
        assertNull(overflow.cents)
        assertFalse(overflow.canSave)
    }

    @Test fun equalsContinuesWithAnOperatorOrStartsFreshWithADigit() {
        assertEquals(750L, keys("1+2=×2.5=").cents)
        assertEquals("4", keys("1+2=4").expression)
        assertEquals("0.5", keys("1+2=.5").expression)
        assertEquals("0", keys("1+2⌫⌫⌫⌫").expression)
    }

    @Test fun editHasNoGroupingAndAllowsReplacementOrBackspace() {
        val calc = Calculator(Money.input(123456), replaceOnDigit = true)
        assertEquals(123456L, calc.cents)
        assertTrue(calc.canSave)
        assertEquals("1234.5", calc.press('⌫').expression)
        assertEquals("5", calc.press('5').expression)
        assertEquals(123956L, calc.press('+').press('5').cents)
    }
}
