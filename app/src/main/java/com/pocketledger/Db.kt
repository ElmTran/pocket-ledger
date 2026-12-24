package com.pocketledger

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class LedgerDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "ledger.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE transactions(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                amount_cents INTEGER NOT NULL,
                time_ms INTEGER NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL DEFAULT '',
                special_id INTEGER,
                from_savings INTEGER NOT NULL DEFAULT 0,
                fingerprint TEXT
            )"""
        )
        db.execSQL("CREATE UNIQUE INDEX idx_tx_fp ON transactions(fingerprint)")
        db.execSQL("CREATE INDEX idx_tx_time ON transactions(time_ms)")
        db.execSQL(
            """CREATE TABLE special_budgets(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                amount_cents INTEGER NOT NULL,
                year INTEGER NOT NULL,
                sort INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL(
            """CREATE TABLE savings_adjustments(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                year INTEGER NOT NULL,
                label TEXT NOT NULL,
                amount_cents INTEGER NOT NULL,
                time_ms INTEGER NOT NULL
            )"""
        )
        db.execSQL("CREATE TABLE month_budgets(month TEXT PRIMARY KEY, amount_cents INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun txValues(t: Tx): ContentValues = ContentValues().apply {
        put("kind", if (t.kind == TxKind.INCOME) "income" else "expense")
        put("amount_cents", t.amountCents)
        put("time_ms", t.timeMs)
        put("note", t.note)
        put("category", t.category)
        if (t.specialId == null) putNull("special_id") else put("special_id", t.specialId)
        put("from_savings", if (t.fromSavings) 1 else 0)
        if (t.fingerprint == null) putNull("fingerprint") else put("fingerprint", t.fingerprint)
    }

    private fun readTx(c: Cursor): Tx = Tx(
        id = c.getLong(0),
        kind = if (c.getString(1) == "income") TxKind.INCOME else TxKind.EXPENSE,
        amountCents = c.getLong(2),
        timeMs = c.getLong(3),
        note = c.getString(4),
        category = c.getString(5),
        specialId = if (c.isNull(6)) null else c.getLong(6),
        fromSavings = c.getInt(7) != 0,
        fingerprint = c.getString(8),
    )

    private val txColumns = "id, kind, amount_cents, time_ms, note, category, special_id, from_savings, fingerprint"

    fun insertTx(t: Tx): Long = writableDatabase.insert("transactions", null, txValues(t))

    /** @return true if inserted, false if a duplicate fingerprint was skipped */
    fun insertTxIgnore(t: Tx): Boolean =
        writableDatabase.insertWithOnConflict("transactions", null, txValues(t), SQLiteDatabase.CONFLICT_IGNORE) >= 0

    fun updateTx(t: Tx) {
        val v = txValues(t)
        v.remove("fingerprint")
        writableDatabase.update("transactions", v, "id=?", arrayOf(t.id.toString()))
    }

    fun deleteTx(id: Long) {
        writableDatabase.delete("transactions", "id=?", arrayOf(id.toString()))
    }

    fun allTxs(): List<Tx> = readableDatabase
        .rawQuery("SELECT $txColumns FROM transactions ORDER BY time_ms DESC, id DESC", null)
        .use { c ->
            val out = ArrayList<Tx>(c.count)
            while (c.moveToNext()) out.add(readTx(c))
            out
        }

    fun countTxs(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM transactions", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    // ---- special budgets ----

    private fun readSpecial(c: Cursor): SpecialBudget =
        SpecialBudget(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3), c.getInt(4))

    fun listSpecials(): List<SpecialBudget> = readableDatabase
        .rawQuery("SELECT id, name, amount_cents, year, sort FROM special_budgets ORDER BY year DESC, sort ASC, id ASC", null)
        .use { c ->
            val out = ArrayList<SpecialBudget>()
            while (c.moveToNext()) out.add(readSpecial(c))
            out
        }

    fun insertSpecial(s: SpecialBudget): Long = writableDatabase.insert(
        "special_budgets", null,
        ContentValues().apply {
            put("name", s.name)
            put("amount_cents", s.amountCents)
            put("year", s.year)
            put("sort", s.sort)
        }
    )

    fun updateSpecial(s: SpecialBudget) {
        writableDatabase.update(
            "special_budgets",
            ContentValues().apply {
                put("name", s.name)
                put("amount_cents", s.amountCents)
                put("year", s.year)
                put("sort", s.sort)
            },
            "id=?", arrayOf(s.id.toString())
        )
    }

    fun deleteSpecial(id: Long) {
        writableDatabase.update(
            "transactions",
            ContentValues().apply { putNull("special_id") },
            "special_id=?", arrayOf(id.toString())
        )
        writableDatabase.delete("special_budgets", "id=?", arrayOf(id.toString()))
    }

    // ---- savings adjustments ----

    private fun readAdjustment(c: Cursor): SavingsAdjustment =
        SavingsAdjustment(c.getLong(0), c.getInt(1), c.getString(2), c.getLong(3), c.getLong(4))

    fun listAdjustments(): List<SavingsAdjustment> = readableDatabase
        .rawQuery("SELECT id, year, label, amount_cents, time_ms FROM savings_adjustments ORDER BY year DESC, time_ms DESC", null)
        .use { c ->
            val out = ArrayList<SavingsAdjustment>()
            while (c.moveToNext()) out.add(readAdjustment(c))
            out
        }

    fun insertAdjustment(a: SavingsAdjustment): Long = writableDatabase.insert(
        "savings_adjustments", null,
        ContentValues().apply {
            put("year", a.year)
            put("label", a.label)
            put("amount_cents", a.amountCents)
            put("time_ms", a.timeMs)
        }
    )

    fun deleteAdjustment(id: Long) {
        writableDatabase.delete("savings_adjustments", "id=?", arrayOf(id.toString()))
    }

    // ---- monthly budgets ----

    fun monthBudgets(): Map<String, Long> = readableDatabase
        .rawQuery("SELECT month, amount_cents FROM month_budgets", null)
        .use { c ->
            val out = HashMap<String, Long>()
            while (c.moveToNext()) out[c.getString(0)] = c.getLong(1)
            out
        }

    fun setMonthBudget(month: String, cents: Long) {
        writableDatabase.insertWithOnConflict(
            "month_budgets", null,
            ContentValues().apply {
                put("month", month)
                put("amount_cents", cents)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteMonthBudget(month: String) {
        writableDatabase.delete("month_budgets", "month=?", arrayOf(month))
    }

    // ---- note / category learning ----

    /** note -> most used category (expense notes only) */
    fun noteCategoryMap(): Map<String, String> {
        val result = HashMap<String, String>()
        readableDatabase.rawQuery(
            "SELECT note, category, COUNT(*) c FROM transactions " +
                "WHERE kind='expense' AND note<>'' AND category<>'' " +
                "GROUP BY note, category ORDER BY c DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val note = c.getString(0)
                if (!result.containsKey(note)) result[note] = c.getString(1)
            }
        }
        return result
    }

    fun noteStats(kind: TxKind): List<NoteStat> {
        val k = if (kind == TxKind.INCOME) "income" else "expense"
        val map = LinkedHashMap<String, NoteStat>()
        readableDatabase.rawQuery(
            "SELECT note, category, COUNT(*) c, MAX(time_ms) m FROM transactions " +
                "WHERE kind=? AND note<>'' GROUP BY note, category ORDER BY c DESC",
            arrayOf(k)
        ).use { c ->
            while (c.moveToNext()) {
                val note = c.getString(0)
                val category = c.getString(1)
                val count = c.getInt(2)
                val last = c.getLong(3)
                val old = map[note]
                if (old == null) map[note] = NoteStat(note, category, count, last)
                else map[note] = old.copy(count = old.count + count, lastMs = maxOf(old.lastMs, last))
            }
        }
        return map.values.sortedWith(compareByDescending<NoteStat> { it.count }.thenByDescending { it.lastMs })
    }

    fun categoryStats(kind: TxKind): List<CategoryStat> {
        val k = if (kind == TxKind.INCOME) "income" else "expense"
        val out = ArrayList<CategoryStat>()
        readableDatabase.rawQuery(
            "SELECT category, COUNT(*) c FROM transactions WHERE kind=? AND category<>'' GROUP BY category ORDER BY c DESC",
            arrayOf(k)
        ).use { c ->
            while (c.moveToNext()) out.add(CategoryStat(c.getString(0), c.getInt(1)))
        }
        return out
    }
}
