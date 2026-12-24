package com.pocketledger

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

enum class Tab { HOME, STATS, BUDGET, SETTINGS }

data class ImportNotice(@param:StringRes val label: Int, val result: CsvImport.Result? = null)

sealed interface Route {
    data object Main : Route
    data class Add(val editId: Long?) : Route
}

data class UiState(
    val loaded: Boolean = false,
    val txs: List<Tx> = emptyList(),
    val specials: List<SpecialBudget> = emptyList(),
    val adjustments: List<SavingsAdjustment> = emptyList(),
    val monthBudgets: Map<String, Long> = emptyMap(),
    val defaultMonthlyCents: Long = DEFAULT_MONTHLY_CENTS,
    val savingsGoalYear: Int = YearMonth.now().year,
    val savingsGoalCents: Long = DEFAULT_SAVINGS_GOAL_CENTS,
    val noteStats: List<NoteStat> = emptyList(),
    val incomeNoteStats: List<NoteStat> = emptyList(),
    val noteCategories: Map<String, String> = emptyMap(),
    val expenseCategories: List<CategoryStat> = emptyList(),
    val incomeCategories: List<CategoryStat> = emptyList(),
    val tab: Tab = Tab.HOME,
    val month: YearMonth = YearMonth.now(),
    val route: Route = Route.Main,
    val message: ImportNotice? = null,
) {
    fun budgetForMonth(ym: YearMonth): Long =
        monthBudgets[ym.toString()] ?: defaultMonthlyCents

    fun specialsFor(year: Int): List<SpecialBudget> =
        specials.filter { it.year == year }.sortedBy { it.sort }
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val db = LedgerDb(app)
    private val prefs = Prefs(app)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private data class Loaded(
        val txs: List<Tx>,
        val specials: List<SpecialBudget>,
        val adjustments: List<SavingsAdjustment>,
        val monthBudgets: Map<String, Long>,
        val noteStats: List<NoteStat>,
        val incomeNoteStats: List<NoteStat>,
        val noteCategories: Map<String, String>,
        val expenseCategories: List<CategoryStat>,
        val incomeCategories: List<CategoryStat>,
        val defaultMonthlyCents: Long,
        val savingsGoalYear: Int,
        val savingsGoalCents: Long,
    )

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { seed() }
            reload()
        }
    }

    private fun seed() {
        if (prefs.setupDone) return
        val year = YearMonth.now().year
        if (db.listSpecials().isEmpty()) {
            db.insertSpecial(SpecialBudget(name = "旅行基金", amountCents = 200_000L, year = year))
            db.insertSpecial(SpecialBudget(name = "医疗健康", amountCents = 100_000L, year = year, sort = 1))
        }
        prefs.savingsGoalYear = year
        prefs.setupDone = true
    }

    private suspend fun reload() {
        val data = withContext(Dispatchers.IO) {
            Loaded(
                txs = db.allTxs(),
                specials = db.listSpecials(),
                adjustments = db.listAdjustments(),
                monthBudgets = db.monthBudgets(),
                noteStats = db.noteStats(TxKind.EXPENSE),
                incomeNoteStats = db.noteStats(TxKind.INCOME),
                noteCategories = db.noteCategoryMap(),
                expenseCategories = db.categoryStats(TxKind.EXPENSE),
                incomeCategories = db.categoryStats(TxKind.INCOME),
                defaultMonthlyCents = prefs.defaultMonthlyCents,
                savingsGoalYear = prefs.savingsGoalYear,
                savingsGoalCents = prefs.savingsGoalCents,
            )
        }
        _state.update {
            it.copy(
                loaded = true,
                txs = data.txs,
                specials = data.specials,
                adjustments = data.adjustments,
                monthBudgets = data.monthBudgets,
                noteStats = data.noteStats,
                incomeNoteStats = data.incomeNoteStats,
                noteCategories = data.noteCategories,
                expenseCategories = data.expenseCategories,
                incomeCategories = data.incomeCategories,
                defaultMonthlyCents = data.defaultMonthlyCents,
                savingsGoalYear = data.savingsGoalYear,
                savingsGoalCents = data.savingsGoalCents,
            )
        }
    }

    private fun runAndReload(block: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { block() }
            reload()
        }
    }

    // ---- navigation ----

    fun selectTab(tab: Tab) = _state.update { it.copy(tab = tab) }

    fun shiftMonth(delta: Long) = _state.update { it.copy(month = it.month.plusMonths(delta)) }

    fun setMonth(ym: YearMonth) = _state.update { it.copy(month = ym) }

    fun openAdd(editId: Long? = null) = _state.update { it.copy(route = Route.Add(editId)) }

    fun closeAdd() = _state.update { it.copy(route = Route.Main) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private fun setMessage(@StringRes label: Int, result: CsvImport.Result? = null) =
        _state.update { it.copy(message = ImportNotice(label, result)) }

    // ---- transactions ----

    fun saveTx(tx: Tx) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (tx.id == 0L) db.insertTx(tx) else db.updateTx(tx)
            }
            reload()
            _state.update { it.copy(route = Route.Main) }
        }
    }

    fun deleteTx(id: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.deleteTx(id) }
            reload()
            _state.update { it.copy(route = Route.Main) }
        }
    }

    // ---- budgets ----

    fun setMonthBudget(ym: YearMonth, cents: Long) = runAndReload {
        db.setMonthBudget(ym.toString(), cents)
    }

    fun clearMonthBudget(ym: YearMonth) = runAndReload {
        db.deleteMonthBudget(ym.toString())
    }

    fun setDefaultMonthly(cents: Long) {
        prefs.defaultMonthlyCents = cents
        viewModelScope.launch { reload() }
    }

    fun addSpecial(name: String, cents: Long, year: Int) = runAndReload {
        val sort = (db.listSpecials().filter { it.year == year }.maxOfOrNull { it.sort } ?: -1) + 1
        db.insertSpecial(SpecialBudget(name = name, amountCents = cents, year = year, sort = sort))
    }

    fun updateSpecial(s: SpecialBudget) = runAndReload { db.updateSpecial(s) }

    fun deleteSpecial(id: Long) = runAndReload { db.deleteSpecial(id) }

    fun setSavingsGoal(year: Int, cents: Long) {
        prefs.savingsGoalYear = year
        prefs.savingsGoalCents = cents
        viewModelScope.launch { reload() }
    }

    fun addAdjustment(year: Int, label: String, cents: Long) = runAndReload {
        db.insertAdjustment(SavingsAdjustment(year = year, label = label, amountCents = cents, timeMs = System.currentTimeMillis()))
    }

    fun deleteAdjustment(id: Long) = runAndReload { db.deleteAdjustment(id) }

    // ---- import ----

    fun importFromUri(uri: Uri) = importCsv(R.string.import_failed) {
        getApplication<Application>().contentResolver.openInputStream(uri)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
    }

    fun importFromExternalDir() = importCsv(R.string.import_not_found) {
        getApplication<Application>().getExternalFilesDir("import")?.listFiles()
            ?.filter { it.isFile && it.extension.equals("csv", ignoreCase = true) }
            ?.maxByOrNull { it.lastModified() }?.readText()
    }

    private fun importCsv(@StringRes missing: Int, read: () -> String?) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { read() }.getOrNull()?.let { CsvImport.importInto(db, it) }
            }
            when {
                res == null -> setMessage(missing)
                res.parsed == 0 -> setMessage(R.string.import_invalid)
                else -> {
                    reload()
                    setMessage(R.string.import_summary, res)
                }
            }
        }
    }
}
