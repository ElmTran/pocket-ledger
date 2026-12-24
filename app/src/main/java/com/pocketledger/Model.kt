package com.pocketledger

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

enum class TxKind { EXPENSE, INCOME }

data class Tx(
    val id: Long = 0,
    val kind: TxKind,
    val amountCents: Long,
    val timeMs: Long,
    val note: String = "",
    val category: String = "",
    val specialId: Long? = null,
    val fromSavings: Boolean = false,
    val fingerprint: String? = null,
)

data class SpecialBudget(
    val id: Long = 0,
    val name: String,
    val amountCents: Long,
    val year: Int,
    val sort: Int = 0,
)

data class SavingsAdjustment(
    val id: Long = 0,
    val year: Int,
    val label: String,
    val amountCents: Long,
    val timeMs: Long,
)

data class NoteStat(val note: String, val category: String, val count: Int, val lastMs: Long)
data class CategoryStat(val category: String, val count: Int)

object Money {
    fun fmt(cents: Long): String {
        val abs = kotlin.math.abs(cents)
        val intPart = (abs / 100).toString()
        val grouped = intPart.reversed().chunked(3).joinToString(",").reversed()
        val body = "$grouped.${(abs % 100).toString().padStart(2, '0')}"
        return if (cents < 0) "-$body" else body
    }

    fun yuan(cents: Long): String = if (cents < 0) "-¥" + fmt(-cents) else "¥" + fmt(cents)

    fun input(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString()

    private val pattern = Regex("^\\d{1,9}(\\.\\d{0,2})?$")

    fun parse(s: String): Long? {
        val t = s.trim()
        if (!pattern.matches(t)) return null
        return try {
            val parts = t.split(".")
            val yuan = parts[0].toLongOrNull() ?: return null
            val frac = parts.getOrNull(1)?.padEnd(2, '0')?.toLongOrNull() ?: 0
            yuan * 100 + frac
        } catch (_: Exception) {
            null
        }
    }

    fun parseDecimal(s: String): Long? = try {
        BigDecimal(s.trim()).movePointRight(2).toLong()
    } catch (_: Exception) {
        null
    }
}

object Times {
    val zone: ZoneId get() = ZoneId.systemDefault()

    fun startOfMonth(ym: YearMonth): Long =
        ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfMonthExclusive(ym: YearMonth): Long =
        ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfYear(year: Int): Long =
        LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfYearExclusive(year: Int): Long =
        LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfQuarter(year: Int, quarter: Int): Long {
        val month = (quarter - 1) * 3 + 1
        return LocalDate.of(year, month, 1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun endOfQuarterExclusive(year: Int, quarter: Int): Long {
        val month = quarter * 3 + 1
        return if (month <= 12) LocalDate.of(year, month, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        else LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun ymOf(ms: Long): YearMonth = YearMonth.from(localDateTime(ms))

    fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun localDateTime(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()

    fun msOf(date: LocalDate, time: LocalTime): Long =
        LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()

    fun quarterOf(ym: YearMonth): Int = (ym.monthValue - 1) / 3 + 1
}
