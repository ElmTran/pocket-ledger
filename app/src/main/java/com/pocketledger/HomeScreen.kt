package com.pocketledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private enum class Filter(val label: Int) {
    ALL(R.string.filter_all), EXPENSE(R.string.expense), INCOME(R.string.income),
    DAILY(R.string.daily), SPECIAL(R.string.special), SAVINGS(R.string.from_savings);

    fun accepts(tx: Tx) = when (this) {
        ALL -> true
        EXPENSE -> tx.kind == TxKind.EXPENSE
        INCOME -> tx.kind == TxKind.INCOME
        DAILY -> tx.kind == TxKind.EXPENSE && tx.specialId == null && !tx.fromSavings
        SPECIAL -> tx.specialId != null
        SAVINGS -> tx.fromSavings
    }
}

@Composable
fun HomeScreen(state: UiState, vm: MainViewModel) {
    val ym = state.month
    val budget = state.budgetForMonth(ym)
    val summary = remember(state.txs, ym, budget) { Calc.monthSummary(state.txs, ym, budget) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchField = rememberTextFieldState()
    val query = searchField.text.toString().trim()
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var menu by remember { mutableStateOf(false) }
    fun closeSearch() { searching = false; searchField.clearText() }
    BackHandler(searching || filter != Filter.ALL) {
        if (searching) closeSearch() else filter = Filter.ALL
    }
    val locale = LocalConfiguration.current.locales[0]
    val resources = LocalResources.current
    val dates = DateTimeFormatter.ofPattern(stringResource(R.string.date_pattern), locale)
    val today = LocalDate.now()
    val days = remember(state.txs, ym, filter, query, locale) {
        val start = Times.startOfMonth(ym)
        val end = Times.endOfMonthExclusive(ym)
        state.txs.asSequence().filter { tx ->
            tx.timeMs in start until end && filter.accepts(tx) && (query.isEmpty() ||
                tx.note.contains(query, true) || resources.categoryName(tx.category).contains(query, true))
        }.groupBy { Times.dateOf(it.timeMs) }
    }
    val specials = remember(state.specials) { state.specials.associateBy { it.id } }
    Column(Modifier.fillMaxSize()) {
        if (searching) {
            SearchBar(searchField, ::closeSearch)
        } else {
            LedgerBar(stringResource(R.string.app_name)) {
                IconButton({ searching = true }) { Icon(Icons.Rounded.Search, stringResource(R.string.search)) }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Rounded.FilterList, stringResource(R.string.filter)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        Filter.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.label)) },
                                trailingIcon = { if (filter == option) Icon(Icons.Rounded.Check, null) },
                                onClick = { filter = option; menu = false },
                            )
                        }
                    }
                }
            }
        }
        MonthSwitcher(ym, vm)
        IncomeSummary(summary.totalExpenseCents, summary.incomeCents)
        BudgetStrip(summary, Calc.daysLeftInMonth(today, ym)) { vm.selectTab(Tab.BUDGET) }
        if (filter != Filter.ALL) {
            TextButton({ filter = Filter.ALL }, Modifier.padding(start = 8.dp)) {
                Text(stringResource(filter.label))
                Icon(Icons.Rounded.Close, stringResource(R.string.filter_all), Modifier.padding(start = 6.dp).size(18.dp))
            }
        }
        if (days.isEmpty()) {
            val empty = if (query.isBlank() && filter == Filter.ALL) R.string.no_records else R.string.no_results
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        key(ym, query, filter) {
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.imePadding()) {
                days.forEach { (date, entries) ->
                    val spent = entries.sumOf { if (it.kind == TxKind.EXPENSE) it.amountCents else 0L }
                    item(key = date.toString()) {
                        val dateTitle = if (today == date) stringResource(R.string.day_today) + "  " + dates.format(date) else dates.format(date)
                        SectionTitle(dateTitle) {
                            Caption(if (spent > 0) stringResource(R.string.day_total, Money.yuan(spent))
                                else stringResource(R.string.day_income, Money.yuan(entries.sumOf { it.amountCents })))
                        }
                    }
                    itemsIndexed(entries, key = { _, tx -> tx.id }) { index, tx ->
                        if (index > 0) HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp))
                        TransactionRow(tx, specials[tx.specialId]?.name) { vm.openAdd(tx.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBar(field: TextFieldState, close: () -> Unit) {
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val hint = stringResource(R.string.search_hint)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cancel)) }
        BasicTextField(
            field, Modifier.weight(1f).focusRequester(requester),
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { focus.clearFocus() },
            decorator = { input ->
                Box { if (field.text.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant); input() }
            },
        )
        if (field.text.isNotEmpty()) IconButton({ field.clearText() }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_search)) }
    }
    LaunchedEffect(Unit) { requester.requestFocus() }
}

@Composable
private fun BudgetStrip(summary: MonthSummary, days: Int, open: () -> Unit) {
    val left = summary.remainingCents
    val detail = stringResource(R.string.daily_amounts, Money.yuan(summary.dailySpentCents), Money.yuan(summary.budgetCents))
    val color = if (left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = open)
        .padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
        ProgressBar(summary.dailySpentCents.toFloat() / summary.budgetCents.coerceAtLeast(1L),
            Modifier.semantics { contentDescription = detail }, color, 4.dp)
        Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Caption(stringResource(if (left < 0) R.string.daily_over else R.string.daily_left, Money.yuan(abs(left))), Modifier.weight(1f), color)
            if (left >= 0 && days > 0) Caption(stringResource(R.string.daily_limit, Money.yuan(left / days)))
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TransactionRow(tx: Tx, specialName: String?, onClick: () -> Unit) {
    val colors = ledgerAppColors()
    val income = tx.kind == TxKind.INCOME
    val time = Times.localDateTime(tx.timeMs).toLocalTime().withSecond(0).withNano(0).toString()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(tx.category, 42.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(categoryLabel(tx.category), Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tx.fromSavings || specialName != null) {
                    val label = if (specialName != null) specialLabel(specialName) else stringResource(R.string.from_savings)
                    Text(label, Modifier.padding(start = 6.dp), color = if (tx.fromSavings) colors.savings else colors.special,
                        fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(if (tx.note.isBlank()) time else "$time  ·  ${tx.note}", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text((if (income) "+" else "−") + Money.yuan(tx.amountCents), fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold, color = if (income) colors.income else colors.expense)
    }
}
