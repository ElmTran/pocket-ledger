package com.pocketledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CsvImportTest {
    private fun ms(month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        Times.msOf(LocalDate.of(2023, month, day), LocalTime.of(hour, minute))

    private val header = "\"TIME\",\"TYPE\",\"AMOUNT\",\"CATEGORY\",\"ACCOUNT\",\"NOTES\" "

    @Test
    fun splitFieldsHandlesQuotesAndCommas() {
        val f = CsvImport.splitFields("\"Mar 10, 2023 4:30 PM\",\"(-) Expense\",\"1.25\",\"Food\",\"Demo\",\"样例,含逗号\" ")
        assertEquals(6, f.size)
        assertEquals("Mar 10, 2023 4:30 PM", f[0])
        assertEquals("样例,含逗号", f[5])
        assertEquals("a \"b\" c", CsvImport.splitFields("\"a \"\"b\"\" c\"")[0])
    }

    @Test
    fun parseMyMoneyRowsWithBomAndCrlf() {
        val text = "\uFEFF" + header + "\r\n" +
            "\"Mar 10, 2023 4:30 PM\",\"(+) Income\",\"123.45\",\"Salary\",\"Demo\",\"示例收入\" \r\n" +
            "\"Mar 11, 2023 9:00 AM\",\"(-) Expense\",\"6.78\",\"Clothing\",\"Demo\",\"示例支出\" \r\n"
        val out = CsvImport.parse(text)
        assertEquals(null, out.fatal)
        assertEquals(0, out.errors)
        assertEquals(2, out.rows.size)
        assertEquals(TxKind.INCOME, out.rows[0].kind)
        assertEquals(12345, out.rows[0].amountCents)
        assertEquals("示例收入", out.rows[0].note)
        assertEquals(TxKind.EXPENSE, out.rows[1].kind)
        assertEquals(678, out.rows[1].amountCents)
        assertEquals(ms(3, 10, 16, 30), out.rows[0].timeMs)
        assertEquals("Clothing", out.rows[1].category)
    }

    @Test
    fun parseSkipsBadLinesAndRejectsWrongHeader() {
        val badHeader = "\"FOO\",\"BAR\"\n\"1\",\"2\""
        assertNotNull(CsvImport.parse(badHeader).fatal)
        val text = header + "\n" +
            "\"not a date\",\"(-) Expense\",\"1.00\",\"Food\",\"Demo\",\"x\"\n" +
            "\"Jan 02, 2023 8:00 AM\",\"(-) Expense\",\"abc\",\"Food\",\"Demo\",\"x\"\n" +
            "\"Jan 03, 2023 8:00 AM\",\"(-) Expense\",\"10.00\",\"Food\",\"Demo\",\"x\"\n"
        val out = CsvImport.parse(text)
        assertEquals(1, out.rows.size)
        assertEquals(2, out.errors)
    }

    @Test
    fun normalizePairsReversalIncomeWithExpense() {
        val rows = listOf(
            CsvImport.Row(ms(3, 1), TxKind.EXPENSE, 101, "Food", "示例甲"),
            CsvImport.Row(ms(3, 1), TxKind.INCOME, 101, "Reversal", "A"),
            CsvImport.Row(ms(3, 2), TxKind.EXPENSE, 202, "Shopping", "示例乙"),
            CsvImport.Row(ms(3, 2), TxKind.INCOME, 202, "Awards", "红冲"),
            CsvImport.Row(ms(3, 3), TxKind.EXPENSE, 303, "Home", "示例丙"),
            CsvImport.Row(ms(3, 4), TxKind.INCOME, 303, "Awards", "示例丙冲销"),
            CsvImport.Row(ms(3, 5), TxKind.INCOME, 404, "Salary", "示例收入"),
        )
        val (txs, paired) = CsvImport.normalize(rows)
        assertEquals(3, paired)
        assertEquals(4, txs.size)
        assertTrue(txs.filter { it.kind == TxKind.EXPENSE }.all { it.fromSavings })
        assertEquals("示例收入", txs.single { it.kind == TxKind.INCOME }.note)
        assertEquals(1, txs.count { it.fromSavings && it.amountCents == 202L })
        val expense = txs.single { it.amountCents == 101L }
        assertEquals("示例甲", expense.note)
        assertEquals("Food", expense.category)
    }

    @Test
    fun normalizeDoesNotPairFarApartOrMismatchedAmounts() {
        val rows = listOf(
            CsvImport.Row(ms(1, 1), TxKind.EXPENSE, 50000, "Food", "x"),
            CsvImport.Row(ms(3, 1), TxKind.INCOME, 50000, "Awards", "红冲"),
            CsvImport.Row(ms(4, 1), TxKind.INCOME, 70000, "Reversal", "冲销"),
        )
        val (txs, paired) = CsvImport.normalize(rows)
        assertEquals(0, paired)
        assertEquals(3, txs.size)
        assertTrue(txs.none { it.fromSavings })
        assertEquals(2, txs.count { it.kind == TxKind.INCOME })
    }

    @Test
    fun normalizePicksNearestMatchingExpense() {
        val rows = listOf(
            CsvImport.Row(ms(5, 18), TxKind.EXPENSE, 10000, "Food", "earlier"),
            CsvImport.Row(ms(5, 20), TxKind.EXPENSE, 10000, "Food", "later"),
            CsvImport.Row(ms(5, 21), TxKind.INCOME, 10000, "Reversal", "冲销"),
        )
        val (txs, paired) = CsvImport.normalize(rows)
        assertEquals(1, paired)
        assertEquals("later", txs.single { it.fromSavings }.note)
    }

    @Test
    fun normalizeAssignsStableFingerprints() {
        val row = CsvImport.Row(ms(2, 1), TxKind.EXPENSE, 1000, "Food", "sample")
        val (txs, _) = CsvImport.normalize(listOf(row, row))
        assertEquals(2, txs.size)
        assertEquals(txs[0].fingerprint, txs[1].fingerprint)
        assertEquals("${ms(2, 1)}|expense|1000|sample", txs[0].fingerprint)
    }
}
