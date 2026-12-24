package com.pocketledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalcTest {
    private val december = YearMonth.of(2023, 12)
    private fun day(n: Int) = Times.startOfDay(december.atDay(n))

    private val txs = listOf(
        Tx(id = 1, kind = TxKind.EXPENSE, amountCents = 125, timeMs = day(1), note = "A", category = "Food"),
        Tx(id = 2, kind = TxKind.EXPENSE, amountCents = 375, timeMs = day(1), note = "B", category = "Food"),
        Tx(id = 3, kind = TxKind.INCOME, amountCents = 10000, timeMs = day(1), category = "Salary"),
        Tx(id = 4, kind = TxKind.EXPENSE, amountCents = 2500, timeMs = day(5), category = "Travel", specialId = 1L),
        Tx(id = 5, kind = TxKind.EXPENSE, amountCents = 9050, timeMs = day(6), category = "Home", fromSavings = true),
        Tx(id = 6, kind = TxKind.EXPENSE, amountCents = 10, timeMs = Times.startOfYear(2024), category = "Food"),
    )

    @Test
    fun monthSummarySplitsBuckets() {
        val s = Calc.monthSummary(txs, december, 8000)
        assertEquals(500, s.dailySpentCents)
        assertEquals(2500, s.specialSpentCents)
        assertEquals(9050, s.savingsSpentCents)
        assertEquals(10000, s.incomeCents)
        assertEquals(7500, s.remainingCents)
        assertEquals(12050, s.totalExpenseCents)
    }

    @Test
    fun budgetForMonthOverride() {
        val st = UiState(monthBudgets = mapOf(december.toString() to 8000), defaultMonthlyCents = 6000)
        assertEquals(8000, st.budgetForMonth(december))
        assertEquals(6000, st.budgetForMonth(december.plusMonths(1)))
    }

    @Test
    fun dailyTotalsOnlyCountsDailyBucket() {
        val daily = Calc.dailyTotals(txs, december)
        assertEquals(31, daily.size)
        assertEquals(500, daily[0])
        assertEquals(0, daily[4])
        assertEquals(0, daily[5])
        assertEquals(500, daily.sum())
    }

    @Test
    fun rangeTotalsQuarter() {
        val r = Calc.rangeTotals(txs, Times.startOfQuarter(2023, 4), Times.endOfQuarterExclusive(2023, 4))
        assertEquals(10000, r.incomeCents)
        assertEquals(12050, r.expenseCents)
        val empty = Calc.rangeTotals(txs, Times.startOfQuarter(2023, 1), Times.endOfQuarterExclusive(2023, 1))
        assertEquals(0, empty.expenseCents)
    }

    @Test
    fun yearSettlementUsesRealExpenseAndAdjustments() {
        val adj = listOf(SavingsAdjustment(year = 2023, label = "Bonus", amountCents = 5000, timeMs = day(31)))
        val s = Calc.yearSettlement(txs, 2023, adj, goalCents = 0)
        assertEquals(10000, s.incomeCents)
        assertEquals(12050, s.expenseCents)
        assertEquals(500, s.dailyCents)
        assertEquals(2500, s.specialCents)
        assertEquals(9050, s.savingsCents)
        assertEquals(5000, s.extraCents)
        assertEquals(-2050, s.balanceCents)
        assertEquals(2950, s.accumulatedCents)
        assertEquals(0f, s.progress)
        assertEquals(0.295f, s.savingsRate, 0.001f)
    }

    @Test
    fun settlementProgressAgainstGoal() {
        val s = Calc.yearSettlement(txs, 2023, emptyList(), goalCents = 10000)
        assertEquals(-0.205f, s.progress, 0.0001f)
    }

    @Test
    fun categoryTotalsSortedAndBlankGoesToOther() {
        val from = Times.startOfMonth(december)
        val to = Times.endOfMonthExclusive(december)
        val cats = Calc.categoryTotals(txs, from, to)
        assertEquals("Home" to 9050L, cats[0])
        assertEquals("Travel" to 2500L, cats[1])
        assertEquals("Food" to 500L, cats[2])
        val blank = listOf(Tx(id = 9, kind = TxKind.EXPENSE, amountCents = 100, timeMs = from + 1, category = ""))
        assertEquals("未分类", Calc.categoryTotals(blank, from, to).first().first)
    }

    @Test
    fun specialSpentSumsOnlyThatSpecial() {
        assertEquals(2500, Calc.specialSpent(txs, 1L))
        assertEquals(0, Calc.specialSpent(txs, 2L))
    }

    @Test
    fun daysLeftInMonth() {
        val today = LocalDate.of(2023, 12, 10)
        assertEquals(22, Calc.daysLeftInMonth(today, december))
        assertEquals(31, Calc.daysLeftInMonth(today, december.plusMonths(1)))
        assertEquals(0, Calc.daysLeftInMonth(today, december.minusMonths(1)))
        assertEquals(1, Calc.daysLeftInMonth(december.atEndOfMonth(), december))
    }

    @Test
    fun monthlyTotalsAllExpenses() {
        val months = Calc.monthlyTotals(txs, 2023)
        assertEquals(12, months.size)
        assertEquals(12050, months[11])
        assertTrue(months.take(11).all { it == 0L })
    }
}
