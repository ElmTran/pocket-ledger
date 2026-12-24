package com.pocketledger

import java.time.LocalDate
import java.time.YearMonth

data class MonthSummary(
    val budgetCents: Long,
    val dailySpentCents: Long,
    val specialSpentCents: Long,
    val savingsSpentCents: Long,
    val incomeCents: Long,
) {
    val totalExpenseCents: Long get() = dailySpentCents + specialSpentCents + savingsSpentCents
    val remainingCents: Long get() = budgetCents - dailySpentCents
}

data class RangeTotals(
    val incomeCents: Long,
    val expenseCents: Long,
    val dailyCents: Long,
    val specialCents: Long,
    val savingsCents: Long,
)

data class YearSettlement(
    val year: Int,
    val incomeCents: Long,
    val expenseCents: Long,
    val dailyCents: Long,
    val specialCents: Long,
    val savingsCents: Long,
    val extraCents: Long,
    val balanceCents: Long,
    val accumulatedCents: Long,
    val goalCents: Long,
) {
    val progress: Float get() = if (goalCents <= 0) 0f else (accumulatedCents.toDouble() / goalCents).toFloat()
    val savingsRate: Float get() = if (incomeCents <= 0) 0f else (accumulatedCents.toDouble() / incomeCents).toFloat()
}

object Calc {

    fun rangeTotals(txs: List<Tx>, fromMs: Long, toMs: Long): RangeTotals {
        var income = 0L
        var daily = 0L
        var special = 0L
        var savings = 0L
        for (t in txs) {
            if (t.timeMs < fromMs || t.timeMs >= toMs) continue
            if (t.kind == TxKind.INCOME) {
                income += t.amountCents
            } else if (t.fromSavings) {
                savings += t.amountCents
            } else if (t.specialId != null) {
                special += t.amountCents
            } else {
                daily += t.amountCents
            }
        }
        return RangeTotals(income, daily + special + savings, daily, special, savings)
    }

    fun monthSummary(txs: List<Tx>, ym: YearMonth, budgetCents: Long): MonthSummary {
        val r = rangeTotals(txs, Times.startOfMonth(ym), Times.endOfMonthExclusive(ym))
        return MonthSummary(budgetCents, r.dailyCents, r.specialCents, r.savingsCents, r.incomeCents)
    }

    /** Daily (budget bucket only) expense totals for every day of the month. */
    fun dailyTotals(txs: List<Tx>, ym: YearMonth): List<Long> {
        val days = ym.lengthOfMonth()
        val out = LongArray(days)
        val from = Times.startOfMonth(ym)
        val to = Times.endOfMonthExclusive(ym)
        for (t in txs) {
            if (t.kind != TxKind.EXPENSE || t.fromSavings || t.specialId != null) continue
            if (t.timeMs < from || t.timeMs >= to) continue
            val idx = Times.dateOf(t.timeMs).dayOfMonth - 1
            if (idx in 0 until days) out[idx] += t.amountCents
        }
        return out.toList()
    }

    /** Calendar-day totals for every day of the month, all expense types included. */
    fun dayTotalsAll(txs: List<Tx>, ym: YearMonth): List<Long> {
        val days = ym.lengthOfMonth()
        val out = LongArray(days)
        val from = Times.startOfMonth(ym)
        val to = Times.endOfMonthExclusive(ym)
        for (t in txs) {
            if (t.kind != TxKind.EXPENSE) continue
            if (t.timeMs < from || t.timeMs >= to) continue
            val idx = Times.dateOf(t.timeMs).dayOfMonth - 1
            if (idx in 0 until days) out[idx] += t.amountCents
        }
        return out.toList()
    }

    /** All-expense totals for the 12 months of a year. */
    fun monthlyTotals(txs: List<Tx>, year: Int): List<Long> {
        val out = LongArray(12)
        val from = Times.startOfYear(year)
        val to = Times.endOfYearExclusive(year)
        for (t in txs) {
            if (t.kind != TxKind.EXPENSE) continue
            if (t.timeMs < from || t.timeMs >= to) continue
            val m = Times.ymOf(t.timeMs).monthValue - 1
            out[m] += t.amountCents
        }
        return out.toList()
    }

    fun categoryTotals(txs: List<Tx>, fromMs: Long, toMs: Long, kind: TxKind = TxKind.EXPENSE): List<Pair<String, Long>> {
        val map = HashMap<String, Long>()
        for (t in txs) {
            if (t.kind != kind) continue
            if (t.timeMs < fromMs || t.timeMs >= toMs) continue
            val c = t.category.ifBlank { "未分类" }
            map[c] = (map[c] ?: 0L) + t.amountCents
        }
        return map.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    fun noteTotals(txs: List<Tx>, fromMs: Long, toMs: Long, kind: TxKind = TxKind.EXPENSE): List<Pair<String, Long>> {
        val map = HashMap<String, Long>()
        for (t in txs) {
            if (t.kind != kind) continue
            if (t.timeMs < fromMs || t.timeMs >= toMs) continue
            val n = t.note.trim()
            map[n] = (map[n] ?: 0L) + t.amountCents
        }
        return map.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    fun specialSpent(txs: List<Tx>, specialId: Long): Long =
        txs.sumOf { if (it.kind == TxKind.EXPENSE && it.specialId == specialId) it.amountCents else 0L }

    fun extraForYear(adjustments: List<SavingsAdjustment>, year: Int): Long =
        adjustments.filter { it.year == year }.sumOf { it.amountCents }

    fun yearSettlement(txs: List<Tx>, year: Int, adjustments: List<SavingsAdjustment>, goalCents: Long): YearSettlement {
        val r = rangeTotals(txs, Times.startOfYear(year), Times.endOfYearExclusive(year))
        val extra = extraForYear(adjustments, year)
        val balance = r.incomeCents - r.expenseCents
        return YearSettlement(
            year = year,
            incomeCents = r.incomeCents,
            expenseCents = r.expenseCents,
            dailyCents = r.dailyCents,
            specialCents = r.specialCents,
            savingsCents = r.savingsCents,
            extraCents = extra,
            balanceCents = balance,
            accumulatedCents = balance + extra,
            goalCents = goalCents,
        )
    }

    fun daysLeftInMonth(today: LocalDate, ym: YearMonth): Int {
        val cur = YearMonth.from(today)
        return when {
            ym == cur -> ym.lengthOfMonth() - today.dayOfMonth + 1
            ym > cur -> ym.lengthOfMonth()
            else -> 0
        }
    }
}
