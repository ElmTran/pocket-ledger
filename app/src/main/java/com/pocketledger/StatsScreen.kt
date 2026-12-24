package com.pocketledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle

private enum class Period(val title: Int, val months: Long) {
    MONTH(R.string.month, 1), QUARTER(R.string.quarter, 3), YEAR(R.string.year, 12)
}

@Composable
fun StatsScreen(state: UiState, vm: MainViewModel) {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    val ym = state.month
    val quarter = Times.quarterOf(ym)
    val first = when (period) {
        Period.MONTH -> ym
        Period.QUARTER -> YearMonth.of(ym.year, quarter * 3 - 2)
        Period.YEAR -> YearMonth.of(ym.year, 1)
    }
    val start = Times.startOfMonth(first)
    val end = Times.startOfMonth(first.plusMonths(period.months))
    val totals = remember(state.txs, start, end) { Calc.rangeTotals(state.txs, start, end) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        LedgerBar(stringResource(R.string.analysis)) {
            Row(Modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                Period.entries.forEach { option ->
                    val active = period == option
                    Box(
                        Modifier.heightIn(min = 48.dp).selectable(
                            selected = active, role = Role.Tab, interactionSource = null, indication = null,
                            onClick = { period = option },
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(option.title),
                            Modifier.widthIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (active) colors.primaryContainer else Color.Transparent)
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                            color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (period == Period.MONTH) MonthSwitcher(ym, vm) else {
            val title = if (period == Period.YEAR) stringResource(R.string.year_format, ym.year)
                else stringResource(R.string.quarter_format, ym.year, quarter)
            PeriodSwitcher(title, { vm.shiftMonth(it * period.months) })
        }
        IncomeSummary(totals.expenseCents, totals.incomeCents)
        key(period, first.toString()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
                if (period == Period.YEAR) Settlement(state, ym.year)
                if (period == Period.MONTH) Breakdown(state.txs, start, end)
                if (totals.expenseCents > 0) {
                    val locale = LocalConfiguration.current.locales[0]
                    val today = LocalDate.now()
                    val byDay = period == Period.MONTH
                    val values = remember(state.txs, period, first, today) {
                        if (byDay) {
                            val days = Calc.dailyTotals(state.txs, ym)
                            if (YearMonth.from(today) == ym) days.take(today.dayOfMonth) else days
                        } else {
                            Calc.monthlyTotals(state.txs, ym.year).drop(first.monthValue - 1).take(period.months.toInt())
                        }
                    }
                    val labels = values.indices.map { index ->
                        if (byDay) stringResource(R.string.day_number, index + 1)
                        else Month.of(first.monthValue + index).getDisplayName(TextStyle.SHORT, locale)
                    }
                    SpendingTrend(values, labels, if (byDay) state.budgetForMonth(ym) / ym.lengthOfMonth() else null)
                    if (period != Period.YEAR && (totals.specialCents > 0 || totals.savingsCents > 0)) {
                        SectionTitle(stringResource(R.string.period_expenses))
                        AmountRow(stringResource(R.string.daily), totals.dailyCents)
                        AmountRow(stringResource(R.string.special), totals.specialCents, ledgerAppColors().special)
                        AmountRow(stringResource(R.string.from_savings), totals.savingsCents, ledgerAppColors().savings)
                    }
                }
                if (period != Period.MONTH) Breakdown(state.txs, start, end)
            }
        }
    }
}

private enum class Grouping(val title: Int) {
    EXPENSE(R.string.by_expense), INCOME(R.string.by_income), NOTE(R.string.by_note)
}

@Composable
private fun Breakdown(txs: List<Tx>, start: Long, end: Long) {
    var grouping by rememberSaveable { mutableStateOf(Grouping.EXPENSE) }
    var open by remember { mutableStateOf(false) }
    val totals = remember(txs, start, end, grouping) {
        when (grouping) {
            Grouping.EXPENSE -> Calc.categoryTotals(txs, start, end)
            Grouping.INCOME -> Calc.categoryTotals(txs, start, end, TxKind.INCOME)
            Grouping.NOTE -> Calc.noteTotals(txs, start, end)
        }
    }
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 } }
    val total = totals.sumOf { it.second }.coerceAtLeast(1L)
    val color = if (grouping == Grouping.INCOME) ledgerAppColors().income else ledgerAppColors().expense
    Column(Modifier.padding(horizontal = 16.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp)) {
            OutlinedButton({ open = true }, shape = RoundedCornerShape(8.dp)) {
                Text(stringResource(grouping.title))
                Icon(Icons.Rounded.ArrowDropDown, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                Grouping.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(stringResource(option.title)) }, onClick = { grouping = option; open = false })
                }
            }
        }
        if (totals.isEmpty()) Caption(stringResource(R.string.no_data), Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp))
        val rows = if (grouping == Grouping.NOTE) totals.take(10) else totals
        rows.forEach { (key, cents) ->
            val part = cents.toDouble() / total
            val label = if (grouping != Grouping.NOTE) categoryLabel(key) else key.ifBlank { stringResource(R.string.no_note) }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (grouping != Grouping.NOTE) {
                    CategoryIcon(key, 38.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f).padding(end = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                        Text(Money.yuan(cents), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
                    }
                    ProgressBar(part.toFloat(), Modifier.padding(top = 5.dp), color)
                }
                Text(percent.format(part), Modifier.widthIn(min = 60.dp), fontSize = 14.sp, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun Settlement(state: UiState, year: Int) {
    val goal = if (year == state.savingsGoalYear) state.savingsGoalCents else 0L
    val result = remember(state.txs, year, state.adjustments, goal) { Calc.yearSettlement(state.txs, year, state.adjustments, goal) }
    val colors = ledgerAppColors()
    SectionTitle(stringResource(R.string.annual_settlement))
    AmountRow(stringResource(R.string.daily), result.dailyCents)
    AmountRow(stringResource(R.string.special), result.specialCents, colors.special)
    AmountRow(stringResource(R.string.from_savings), result.savingsCents, colors.savings)
    if (result.extraCents != 0L) AmountRow(stringResource(R.string.adjustments), result.extraCents, colors.income)
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    AmountRow(stringResource(R.string.total_saved), result.accumulatedCents, if (result.accumulatedCents >= 0) colors.income else colors.expense)
    if (goal > 0) {
        AmountRow(stringResource(R.string.savings_goal), goal)
        ProgressBar(result.progress, Modifier.padding(horizontal = 16.dp))
    }
    val specials = state.specialsFor(year)
    if (specials.isNotEmpty()) {
        SectionTitle(stringResource(R.string.special_budget))
        specials.forEach { special ->
            val spent = Calc.specialSpent(state.txs, special.id)
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(specialLabel(special.name), Modifier.weight(1f), fontSize = 14.sp)
                Text("${Money.yuan(spent)} / ${Money.yuan(special.amountCents)}", fontSize = 13.sp)
            }
            ProgressBar(spent.toFloat() / special.amountCents, Modifier.padding(horizontal = 16.dp), colors.special)
        }
    }
}

@Composable
fun AmountRow(label: String, amount: Long, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp)) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(Money.yuan(amount), fontWeight = FontWeight.Medium, fontSize = 15.sp, color = color)
    }
}
