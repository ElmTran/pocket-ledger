package com.pocketledger

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

object CsvImport {

    private val dateFmt: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMM d, yyyy h:mm a")
        .toFormatter(Locale.US)

    data class Row(val timeMs: Long, val kind: TxKind, val amountCents: Long, val category: String, val note: String)

    enum class ParseError { EMPTY, INVALID_HEADER }
    data class ParseOut(val rows: List<Row>, val errors: Int, val fatal: ParseError? = null)

    data class Result(val parsed: Int, val inserted: Int, val paired: Int, val skipped: Int, val errors: Int)

    fun splitFields(line: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var justClosed = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = false
                        justClosed = true
                    }
                } else {
                    sb.append(ch)
                }
            } else {
                when {
                    ch == ',' -> {
                        out.add(sb.toString())
                        sb.setLength(0)
                        justClosed = false
                    }
                    ch == '"' && !justClosed -> inQuotes = true
                    ch.isWhitespace() && justClosed -> Unit
                    else -> {
                        sb.append(ch)
                        justClosed = false
                    }
                }
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    fun parse(text: String): ParseOut {
        val clean = text.removePrefix("\uFEFF")
        val lines = clean.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return ParseOut(emptyList(), 0, ParseError.EMPTY)
        val header = splitFields(lines[0]).map { it.trim().uppercase(Locale.ROOT) }
        val iTime = header.indexOf("TIME")
        val iType = header.indexOf("TYPE")
        val iAmount = header.indexOf("AMOUNT")
        val iCat = header.indexOf("CATEGORY")
        val iNotes = header.indexOf("NOTES")
        if (iTime < 0 || iType < 0 || iAmount < 0) {
            return ParseOut(emptyList(), 0, ParseError.INVALID_HEADER)
        }
        val rows = ArrayList<Row>()
        var errors = 0
        for (line in lines.drop(1)) {
            val f = splitFields(line)
            if (f.size <= maxOf(iTime, iType, iAmount)) {
                errors++
                continue
            }
            val timeMs = try {
                LocalDateTime.parse(f[iTime].trim(), dateFmt).atZone(Times.zone).toInstant().toEpochMilli()
            } catch (_: Exception) {
                errors++
                continue
            }
            val amount = Money.parseDecimal(f[iAmount]) ?: run {
                errors++
                null
            } ?: continue
            if (amount <= 0) {
                errors++
                continue
            }
            val kind = if (f[iType].contains("Income", ignoreCase = true)) TxKind.INCOME else TxKind.EXPENSE
            val category = if (iCat >= 0) f.getOrNull(iCat)?.trim().orEmpty() else ""
            val note = if (iNotes >= 0) f.getOrNull(iNotes)?.trim().orEmpty() else ""
            rows.add(Row(timeMs, kind, amount, category, note))
        }
        return ParseOut(rows, errors)
    }

    private fun isRedflush(r: Row): Boolean =
        r.kind == TxKind.INCOME && (
            r.category.equals("Reversal", ignoreCase = true) ||
                r.note.contains("红冲") || r.note.contains("冲销")
            )

    private const val PAIR_WINDOW_MS = 7L * 24 * 3600 * 1000

    /**
     * Turns parsed rows into transactions:
     * "红冲/冲销" incomes are paired with the nearest equal-amount expense (within 7 days);
     * a matched pair becomes a single expense flagged as paid from savings.
     */
    fun normalize(rows: List<Row>): Pair<List<Tx>, Int> {
        val matchedIncome = HashSet<Int>()
        val matchedExpense = HashSet<Int>()
        var paired = 0
        for ((i, r) in rows.withIndex()) {
            if (!isRedflush(r)) continue
            var best = -1
            var bestDiff = Long.MAX_VALUE
            for ((j, e) in rows.withIndex()) {
                if (e.kind != TxKind.EXPENSE || e.amountCents != r.amountCents) continue
                if (j in matchedExpense) continue
                val diff = kotlin.math.abs(e.timeMs - r.timeMs)
                if (diff <= PAIR_WINDOW_MS && diff < bestDiff) {
                    bestDiff = diff
                    best = j
                }
            }
            if (best >= 0) {
                matchedExpense.add(best)
                matchedIncome.add(i)
                paired++
            }
        }
        val txs = ArrayList<Tx>(rows.size)
        for ((i, r) in rows.withIndex()) {
            if (i in matchedIncome) continue
            val fromSavings = r.kind == TxKind.EXPENSE && i in matchedExpense
            val kind = if (r.kind == TxKind.INCOME) "income" else "expense"
            txs.add(
                Tx(
                    kind = r.kind,
                    amountCents = r.amountCents,
                    timeMs = r.timeMs,
                    note = r.note,
                    category = r.category,
                    specialId = null,
                    fromSavings = fromSavings,
                    fingerprint = "${r.timeMs}|$kind|${r.amountCents}|${r.note}",
                )
            )
        }
        txs.sortBy { it.timeMs }
        return txs to paired
    }

    fun importInto(db: LedgerDb, text: String): Result {
        val p = parse(text)
        if (p.fatal != null) return Result(0, 0, 0, 0, p.errors)
        val (txs, paired) = normalize(p.rows)
        var inserted = 0
        for (t in txs) {
            if (db.insertTxIgnore(t)) inserted++
        }
        return Result(parsed = p.rows.size, inserted = inserted, paired = paired, skipped = txs.size - inserted, errors = p.errors)
    }
}
