package com.pocketledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import kotlin.math.abs

private sealed interface PlanDialog {
    data object Month : PlanDialog
    data object Default : PlanDialog
    data object Reset : PlanDialog
    data object Goal : PlanDialog
    data class Special(val year: Int, val existing: SpecialBudget? = null) : PlanDialog
    data object NewAdjustment : PlanDialog
    data class DeleteAdjustment(val item: SavingsAdjustment) : PlanDialog
}

@Composable
fun BudgetScreen(state: UiState, vm: MainViewModel) {
    val colors = ledgerAppColors()
    val scheme = MaterialTheme.colorScheme
    val ym = state.month
    val month = monthLabel(ym)
    val custom = ym.toString() in state.monthBudgets
    val budget = state.budgetForMonth(ym)
    val summary = remember(state.txs, ym, budget) { Calc.monthSummary(state.txs, ym, budget) }
    val over = summary.remainingCents < 0
    val goalYear = state.savingsGoalYear
    val settlement = remember(state.txs, goalYear, state.adjustments, state.savingsGoalCents) {
        Calc.yearSettlement(state.txs, goalYear, state.adjustments, state.savingsGoalCents)
    }
    val paidFromSavings = remember(state.txs, ym.year) {
        Calc.rangeTotals(state.txs, Times.startOfYear(ym.year), Times.endOfYearExclusive(ym.year)).savingsCents
    }
    val adjustments = remember(state.adjustments, goalYear) { state.adjustments.filter { it.year == goalYear } }
    val specials = remember(state.specials, goalYear) {
        (state.specials.map { it.year } + goalYear).distinct().sortedDescending().associateWith(state::specialsFor)
    }
    var dialog by remember(ym) { mutableStateOf<PlanDialog?>(null) }
    val dismiss = { dialog = null }

    Column(Modifier.fillMaxSize().background(scheme.background)) {
        Column(Modifier.fillMaxWidth().background(scheme.surfaceContainer)) {
            MonthSwitcher(ym, vm)
            SummaryRow(
                listOf(
                    SummaryItem(stringResource(R.string.plan_daily_budget), budget, scheme.onSurface),
                    SummaryItem(stringResource(R.string.spent), summary.dailySpentCents, colors.expense),
                    SummaryItem(
                        stringResource(if (over) R.string.over_budget else R.string.remaining),
                        abs(summary.remainingCents),
                        if (over) colors.expense else colors.income,
                    ),
                ),
            )
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                SectionTitle(stringResource(R.string.plan_monthly)) {
                    if (custom) {
                        TextButton(onClick = { dialog = PlanDialog.Reset }) { Text(stringResource(R.string.plan_restore)) }
                    }
                }
                PlanRow(
                    name = month,
                    cents = budget,
                    icon = { PlanIcon(Icons.Rounded.CalendarMonth, scheme.primary) },
                    onClick = { dialog = PlanDialog.Month },
                ) {
                    Caption(stringResource(if (custom) R.string.plan_custom_month else R.string.plan_uses_default))
                }
                PlanDivider()
                PlanRow(
                    name = stringResource(R.string.plan_default),
                    cents = state.defaultMonthlyCents,
                    icon = { PlanIcon(Icons.Rounded.EventRepeat, scheme.onSurfaceVariant) },
                    onClick = { dialog = PlanDialog.Default },
                )
            }
            specials.forEach { (year, plans) ->
                item(key = "year-$year") {
                    SectionTitle(stringResource(R.string.plan_specials, year)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.plan_total, Money.yuan(plans.sumOf { it.amountCents })),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.special,
                            )
                            AddPlanButton(stringResource(R.string.plan_new_special)) { dialog = PlanDialog.Special(year) }
                        }
                    }
                    if (plans.isEmpty()) Caption(stringResource(R.string.plan_no_specials), Modifier.padding(16.dp))
                }
                itemsIndexed(plans, key = { _, plan -> "special-${plan.id}" }) { index, plan ->
                    if (index > 0) PlanDivider()
                    val spent = remember(state.txs, plan.id) { Calc.specialSpent(state.txs, plan.id) }
                    PlanRow(
                        name = specialLabel(plan.name),
                        cents = plan.amountCents,
                        icon = { SpecialIcon(plan.name, 36.dp) },
                        onClick = { dialog = PlanDialog.Special(year, plan) },
                    ) {
                        if (spent != 0L) SpecialUsage(spent, plan.amountCents)
                    }
                }
            }
            item {
                SectionTitle(stringResource(R.string.plan_goal, goalYear))
                PlanRow(
                    name = stringResource(R.string.plan_target),
                    cents = settlement.goalCents,
                    icon = { PlanIcon(Icons.Rounded.Savings, colors.savings) },
                    onClick = { dialog = PlanDialog.Goal },
                ) { GoalProgress(settlement) }
                SectionTitle(stringResource(R.string.adjustments)) {
                    AddPlanButton(stringResource(R.string.plan_new_adjustment, goalYear)) { dialog = PlanDialog.NewAdjustment }
                }
                if (adjustments.isEmpty()) Caption(stringResource(R.string.plan_no_adjustments), Modifier.padding(16.dp))
            }
            itemsIndexed(adjustments, key = { _, a -> "adjustment-${a.id}" }) { index, adjustment ->
                if (index > 0) PlanDivider()
                PlanRow(
                    name = adjustment.label,
                    cents = adjustment.amountCents,
                    amountColor = colors.income,
                    icon = { PlanIcon(Icons.Rounded.AddCircleOutline, colors.income) },
                    delete = true,
                    onClick = { dialog = PlanDialog.DeleteAdjustment(adjustment) },
                )
            }
            item {
                SectionTitle(stringResource(R.string.plan_from_savings, ym.year)) {
                    Text(Money.yuan(paidFromSavings), style = MaterialTheme.typography.titleSmall, color = colors.savings)
                }
                Caption(stringResource(R.string.plan_from_savings_detail), Modifier.padding(16.dp))
            }
        }
    }

    when (val current = dialog) {
        null -> Unit
        PlanDialog.Month -> AmountInputDialog(stringResource(R.string.plan_month_limit, month), budget, dismiss) {
            vm.setMonthBudget(ym, it)
            dismiss()
        }
        PlanDialog.Default -> AmountInputDialog(stringResource(R.string.plan_default), state.defaultMonthlyCents, dismiss) {
            vm.setDefaultMonthly(it)
            dismiss()
        }
        PlanDialog.Goal -> AmountInputDialog(stringResource(R.string.plan_goal, goalYear), state.savingsGoalCents, dismiss) {
            vm.setSavingsGoal(goalYear, it)
            dismiss()
        }
        PlanDialog.Reset -> ConfirmPlanChange(
            title = stringResource(R.string.plan_restore),
            message = stringResource(R.string.plan_restore_message, month, Money.yuan(state.defaultMonthlyCents)),
            onDismiss = dismiss,
            reset = true,
        ) {
            vm.clearMonthBudget(ym)
            dismiss()
        }
        is PlanDialog.Special -> PlanEntryDialog(current.year, vm, dismiss, existing = current.existing)
        PlanDialog.NewAdjustment -> PlanEntryDialog(goalYear, vm, dismiss, adjustment = true)
        is PlanDialog.DeleteAdjustment -> ConfirmPlanChange(
            title = stringResource(R.string.plan_delete_adjustment),
            message = stringResource(
                R.string.plan_delete_adjustment_message,
                current.item.year, current.item.label, Money.yuan(current.item.amountCents),
            ),
            onDismiss = dismiss,
        ) {
            vm.deleteAdjustment(current.item.id)
            dismiss()
        }
    }
}

@Composable
private fun AddPlanButton(description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Rounded.Add, contentDescription = description, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun PlanIcon(icon: ImageVector, tint: Color) {
    Icon(
        icon, contentDescription = null, tint = tint,
        modifier = Modifier.size(36.dp).background(tint.copy(alpha = 0.12f), CircleShape).padding(7.dp),
    )
}

@Composable
private fun PlanDivider() {
    HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp), thickness = 0.5.dp)
}

@Composable
private fun PlanRow(
    name: String,
    cents: Long,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    amountColor: Color = MaterialTheme.colorScheme.onSurface,
    delete: Boolean = false,
    detail: @Composable () -> Unit = {},
) {
    val action = stringResource(if (delete) R.string.delete else R.string.edit)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .heightIn(min = 52.dp).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name, Modifier.weight(1f).padding(end = 8.dp), fontSize = 15.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(Money.yuan(cents), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = amountColor)
            }
            detail()
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            if (delete) Icons.Rounded.DeleteOutline else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun SpecialUsage(spent: Long, limit: Long) {
    val left = limit - spent
    val colors = ledgerAppColors()
    val status = if (left < 0) colors.expense else colors.special
    Row(verticalAlignment = Alignment.CenterVertically) {
        Caption(stringResource(R.string.plan_spent, Money.yuan(spent)), Modifier.weight(1f))
        Caption(
            stringResource(if (left < 0) R.string.plan_over else R.string.plan_left, Money.yuan(abs(left))),
            color = status,
        )
    }
    ProgressBar(
        fraction = if (limit > 0) spent.toFloat() / limit else 0f,
        modifier = Modifier.padding(top = 5.dp), color = status, height = 4.dp,
    )
}

@Composable
private fun GoalProgress(goal: YearSettlement) {
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 } }
    val color = if (goal.accumulatedCents < 0) ledgerAppColors().expense else MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Caption(stringResource(R.string.plan_accumulated, Money.yuan(goal.accumulatedCents)), Modifier.weight(1f))
        Caption(percent.format(goal.progress), color = color)
    }
    ProgressBar(goal.progress, Modifier.padding(vertical = 5.dp), color, height = 4.dp)
    Caption(stringResource(R.string.plan_goal_detail, Money.yuan(goal.balanceCents), Money.yuan(goal.extraCents)))
}

@Composable
private fun PlanEntryDialog(
    year: Int,
    vm: MainViewModel,
    onDismiss: () -> Unit,
    existing: SpecialBudget? = null,
    adjustment: Boolean = false,
) {
    val initialName = if (existing != null) specialLabel(existing.name) else ""
    var name by remember { mutableStateOf(initialName) }
    var amount by remember { mutableStateOf(existing?.let { Money.input(it.amountCents) }.orEmpty()) }
    var yearText by remember { mutableStateOf(year.toString()) }
    var deleting by remember { mutableStateOf(false) }
    val cents = Money.parse(amount) ?: 0L
    val selectedYear = yearText.toIntOrNull() ?: 0
    if (deleting && existing != null) {
        ConfirmPlanChange(
            title = stringResource(R.string.plan_delete_special, initialName),
            message = stringResource(R.string.plan_delete_special_message),
            onDismiss = { deleting = false },
        ) {
            vm.deleteSpecial(existing.id)
            onDismiss()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        adjustment -> stringResource(R.string.plan_new_adjustment, year)
                        existing != null -> stringResource(R.string.plan_edit_special, year)
                        else -> stringResource(R.string.plan_new_special)
                    },
                    Modifier.weight(1f),
                )
                if (existing != null) {
                    IconButton(onClick = { deleting = true }) {
                        Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.plan_name)) }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it }, singleLine = true,
                    label = { Text(stringResource(if (adjustment) R.string.amount else R.string.plan_limit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amount.isNotEmpty() && cents <= 0, modifier = Modifier.fillMaxWidth(),
                )
                if (!adjustment && existing == null) {
                    OutlinedTextField(
                        value = yearText, onValueChange = { yearText = it }, singleLine = true,
                        label = { Text(stringResource(R.string.plan_year)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = selectedYear !in 1000..9999, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && cents > 0 && selectedYear in 1000..9999,
                onClick = {
                    val label = name.trim()
                    when {
                        adjustment -> vm.addAdjustment(year, label, cents)
                        existing == null -> vm.addSpecial(label, cents, selectedYear)
                        else -> vm.updateSpecial(
                            existing.copy(
                                name = if (label == initialName.trim()) existing.name else label,
                                amountCents = cents,
                            ),
                        )
                    }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ConfirmPlanChange(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    reset: Boolean = false,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    stringResource(if (reset) R.string.plan_restore else R.string.delete),
                    color = if (reset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
