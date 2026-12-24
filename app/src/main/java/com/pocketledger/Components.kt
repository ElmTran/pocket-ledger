package com.pocketledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateStyle

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f).semantics { heading() }, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            trailing()
        }
        HorizontalDivider()
    }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
fun ProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 6.dp,
) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(height),
        color = color, trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
    )
}

data class SummaryItem(val label: String, val cents: Long, val color: Color)

@Composable
fun IncomeSummary(expenses: Long, income: Long) {
    val colors = ledgerAppColors()
    SummaryRow(listOf(
        SummaryItem(stringResource(R.string.expense), expenses, colors.expense),
        SummaryItem(stringResource(R.string.income), income, colors.income),
        SummaryItem(stringResource(R.string.balance), income - expenses, if (income >= expenses) colors.income else colors.expense),
    ))
}

@Composable
fun SummaryRow(items: List<SummaryItem>) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            if (i > 0) VerticalDivider(Modifier.height(30.dp))
            Column(Modifier.weight(1f).padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(3.dp))
                BasicText(
                    Money.yuan(item.cents), Modifier.fillMaxWidth().height(25.dp),
                    style = TextStyle(color = item.color, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 18.sp),
                )
            }
        }
    }
}

@Composable
fun monthLabel(ym: YearMonth): String {
    val locale = LocalConfiguration.current.locales[0]
    return ym.format(DateTimeFormatter.ofPattern(stringResource(R.string.month_pattern), locale))
}

@Composable
fun PeriodSwitcher(title: String, onShift: (Long) -> Unit, onChoose: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton({ onShift(-1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_period)) }
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).then(if (onChoose == null) Modifier else Modifier.clickable(onClick = onChoose)),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            if (onChoose != null) Icon(Icons.Rounded.ArrowDropDown, null)
        }
        IconButton({ onShift(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_period)) }
    }
}

@Composable
fun MonthSwitcher(ym: YearMonth, vm: MainViewModel) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    PeriodSwitcher(monthLabel(ym), vm::shiftMonth) { choosing = true }
    if (!choosing) return
    var year by rememberSaveable { mutableIntStateOf(ym.year) }
    val locale = LocalConfiguration.current.locales[0]
    fun choose(month: YearMonth) {
        vm.setMonth(month)
        choosing = false
    }
    AlertDialog(
        onDismissRequest = { choosing = false },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ year-- }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_year)) }
                Text(stringResource(R.string.year_format, year), Modifier.weight(1f), textAlign = TextAlign.Center)
                IconButton({ year++ }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_year)) }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Month.values().toList().chunked(3).forEach { months ->
                    Row {
                        months.forEach { m ->
                            val month = YearMonth.of(year, m)
                            TextButton(
                                onClick = { choose(month) }, modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColors(containerColor = if (ym == month) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                            ) { Text(m.getDisplayName(DateStyle.SHORT, locale)) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ choose(YearMonth.now()) }) { Text(stringResource(R.string.current_month)) } },
        dismissButton = { TextButton({ choosing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun AmountInputDialog(title: String, initialCents: Long, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var text by rememberSaveable { mutableStateOf(if (initialCents > 0) Money.input(initialCents) else "") }
    val cents = Money.parse(text)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text(stringResource(R.string.amount)) }, singleLine = true,
                isError = text.isNotBlank() && cents == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = {
            TextButton({ cents?.let(onConfirm) }, enabled = cents != null) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
