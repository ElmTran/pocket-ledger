package com.pocketledger

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val unclassified = "未分类"
private enum class EntryDialog { Attribution, Category, Delete }

@Composable
fun AddScreen(state: UiState, vm: MainViewModel, editId: Long?) {
    val editing = remember(editId) { editId?.let { id -> state.txs.firstOrNull { it.id == id } } }
    var kind by rememberSaveable(editId) { mutableStateOf(editing?.kind ?: TxKind.EXPENSE) }
    var calculator by rememberSaveable(editId) {
        mutableStateOf(editing?.let { Calculator(Money.input(it.amountCents), replaceOnDigit = true) } ?: Calculator())
    }
    var timeMs by rememberSaveable(editId) { mutableLongStateOf(editing?.timeMs ?: System.currentTimeMillis()) }
    var note by rememberSaveable(editId) { mutableStateOf(editing?.note.orEmpty()) }
    var expenseCategory by rememberSaveable(editId) { mutableStateOf<String?>(null) }
    var incomeCategory by rememberSaveable(editId) { mutableStateOf<String?>(null) }
    var specialId by rememberSaveable(editId) { mutableStateOf(editing?.specialId) }
    var savings by rememberSaveable(editId) { mutableStateOf(editing?.fromSavings ?: false) }
    var dialog by rememberSaveable(editId) { mutableStateOf<EntryDialog?>(null) }
    var saving by rememberSaveable(editId) { mutableStateOf(false) }
    var validate by remember { mutableStateOf(false) }

    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val expense = kind == TxKind.EXPENSE
    val dateTime = Times.localDateTime(timeMs)
    val specials = remember(state.specials, dateTime.year) { state.specialsFor(dateTime.year) }
    val special = specials.firstOrNull { it.id == specialId }
    val stats = if (expense) state.noteStats else state.incomeNoteStats
    val defaults = if (expense) mapOf(
        stringResource(R.string.entry_breakfast) to "Food",
        stringResource(R.string.entry_lunch) to "Food",
        stringResource(R.string.entry_dinner) to "Food",
        stringResource(R.string.entry_coffee) to "Food",
        stringResource(R.string.entry_metro) to "Transportation",
    ) else mapOf(
        stringResource(R.string.entry_paycheck) to "Salary",
        stringResource(R.string.entry_bonus) to "Awards",
        stringResource(R.string.entry_refund) to "Refunds",
    )
    val shortcuts = remember(stats, defaults, dateTime.hour) {
        val meal = if (expense) when (dateTime.hour) {
            in 5..10 -> defaults.keys.first()
            in 11..15 -> defaults.keys.elementAt(1)
            in 16..21 -> defaults.keys.elementAt(2)
            else -> null
        } else null
        (listOfNotNull(meal) + stats.take(14).map { it.note } + defaults.keys).distinct()
    }
    // Keep the original category if an edited note has no match.
    val original = editing?.takeIf { it.kind == kind }?.category?.ifBlank { unclassified }
    val trimmed = note.trim()
    val learned = if (expense) state.noteCategories[trimmed] else stats.firstOrNull { it.note == trimmed }?.category
    val category = (if (expense) expenseCategory else incomeCategory)
        ?: original?.takeIf { note == editing?.note }
        ?: learned?.ifBlank { null } ?: defaults[trimmed] ?: original ?: unclassified

    fun open(which: EntryDialog) {
        focus.clearFocus()
        dialog = which
    }

    fun save() {
        focus.clearFocus()
        if (saving) return
        val cents = calculator.cents
        if (cents == null || cents <= 0) {
            validate = true
            return
        }
        saving = true
        vm.saveTx(Tx(
            id = editing?.id ?: 0, kind = kind, amountCents = cents, timeMs = timeMs,
            note = note.trim(), category = category, fingerprint = editing?.fingerprint,
            specialId = if (expense && !savings) special?.id else null,
            fromSavings = expense && savings,
        ))
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(colors.surfaceContainer).heightIn(min = 56.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = vm::closeAdd, enabled = !saving) {
                Icon(Icons.Rounded.Close, null, Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.cancel))
            }
            Text(
                stringResource(if (editing == null) R.string.add_transaction else R.string.edit_transaction),
                Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (editing != null) {
                IconButton(onClick = { open(EntryDialog.Delete) }, enabled = !saving) {
                    Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete), tint = colors.onSurfaceVariant)
                }
            }
            TextButton(onClick = ::save, enabled = !saving) {
                Icon(Icons.Rounded.Check, null, Modifier.size(21.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Measure the full keypad before IME padding so the keys never resize mid-transition.
            val keyHeight = (maxHeight * .094f).coerceIn(48.dp, 88.dp)
            val noteHeight = (maxHeight - 328.dp - keyHeight * 4).coerceIn(56.dp, 260.dp)
            val ime = WindowInsets.ime
            val source = WindowInsets.imeAnimationSource
            val target = WindowInsets.imeAnimationTarget

            // Read insets during layout, in the same frame as imePadding, including swipe-back.
            fun Density.keypadFraction(): Float {
                val current = ime.getBottom(this)
                if (current == 0) return 1f
                val from = source.getBottom(this)
                val to = target.getBottom(this)
                if (from > 0 && to > 0) return 0f
                return 1f - current.toFloat() / maxOf(from, to, current)
            }

            Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    KindTabs(kind) { focus.clearFocus(); kind = it }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (expense) {
                            val label = when {
                                savings -> stringResource(R.string.from_savings)
                                special != null -> specialLabel(special.name)
                                else -> stringResource(R.string.daily)
                            }
                            EntrySelector(stringResource(R.string.entry_attribution), label, Modifier.weight(1f),
                                onClick = { open(EntryDialog.Attribution) }) { FundingIcon(savings, special) }
                        }
                        EntrySelector(stringResource(R.string.category), categoryLabel(category), Modifier.weight(1f),
                            onClick = { open(EntryDialog.Category) }) { CategoryIcon(category, 34.dp) }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note, onValueChange = { note = it },
                        modifier = Modifier.fillMaxWidth().layout { measurable, constraints ->
                            val height = lerp(80.dp, noteHeight, keypadFraction()).roundToPx()
                            val field = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                            layout(field.width, height) { field.placeRelative(0, 0) }
                        },
                        placeholder = { Text(stringResource(R.string.entry_add_note)) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = colors.surfaceContainerLow,
                            unfocusedBorderColor = colors.outlineVariant,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        shortcuts.forEach { text ->
                            FilterChip(
                                selected = text == note,
                                onClick = { focus.clearFocus(); note = if (note == text) "" else text },
                                label = { Text(text, Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                shape = CircleShape,
                            )
                        }
                    }
                }
                Column {
                    AmountDisplay(calculator, validate, onChange = { calculator = it; validate = false })
                    Box(Modifier.clipToBounds().layout { measurable, constraints ->
                        val fraction = keypadFraction()
                        val keys = measurable.measure(constraints)
                        val height = (keys.height * fraction).roundToInt()
                        layout(keys.width, height) {
                            if (height > 0) {
                                keys.placeRelativeWithLayer(0, 0) {
                                    alpha = fraction
                                    translationY = 16.dp.toPx() * (1f - fraction)
                                }
                            }
                        }
                    }) {
                        Keypad(keyHeight) { calculator = calculator.press(it); validate = false }
                    }
                    DateTimeRow(timeMs) { timeMs = it }
                }
            }
        }
    }

    val dismiss = { dialog = null }
    when (dialog) {
        EntryDialog.Category -> {
            val history = if (expense) state.expenseCategories else state.incomeCategories
            val keys = if (expense) expenseCategoryKeys else incomeCategoryKeys
            val options = (history.map { it.category } + keys + listOf("Other", unclassified, category))
                .filterNot { it.isBlank() }.distinct()
            CategoryChooser(options, category, dismiss) {
                if (expense) expenseCategory = it else incomeCategory = it
                dismiss()
            }
        }
        EntryDialog.Attribution -> FundingChooser(dateTime.year, specials, savings, special, dismiss) { useSavings, id ->
            savings = useSavings
            specialId = id
            dismiss()
        }
        EntryDialog.Delete -> if (editing != null) {
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(stringResource(R.string.entry_delete_title)) },
                text = { Text(stringResource(R.string.entry_delete_body, Money.yuan(editing.amountCents))) },
                confirmButton = {
                    TextButton(onClick = { dismiss(); saving = true; vm.deleteTx(editing.id) }) {
                        Text(stringResource(R.string.delete), color = colors.error)
                    }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
            )
        }
        null -> Unit
    }
}

@Composable
private fun KindTabs(kind: TxKind, onSelect: (TxKind) -> Unit) {
    val colors = ledgerAppColors()
    Row(
        Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TxKind.entries.forEach { type ->
            val selected = kind == type
            val expense = type == TxKind.EXPENSE
            if (!expense) VerticalDivider(Modifier.height(20.dp))
            Row(
                Modifier.heightIn(min = 48.dp).selectable(selected, role = Role.Tab, onClick = { onSelect(type) })
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp), tint = if (expense) colors.expense else colors.income)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    stringResource(if (expense) R.string.expense else R.string.income),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EntrySelector(label: String, value: String, modifier: Modifier, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp),
        color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.heightIn(min = 66.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(value, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 18.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun FundingIcon(savings: Boolean, special: SpecialBudget?) {
    if (special != null) {
        SpecialIcon(special.name, 34.dp)
    } else {
        val tint = if (savings) ledgerAppColors().savings else MaterialTheme.colorScheme.primary
        Box(Modifier.size(34.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (savings) Icons.Rounded.Savings else Icons.Rounded.AccountBalanceWallet, null,
                Modifier.size(20.dp), tint = MaterialTheme.colorScheme.surface)
        }
    }
}

@Composable
private fun FundingChooser(
    year: Int, specials: List<SpecialBudget>, savings: Boolean, special: SpecialBudget?,
    dismiss: () -> Unit, onSelect: (Boolean, Long?) -> Unit,
) {
    @Composable
    fun Choice(label: String, useSavings: Boolean = false, fund: SpecialBudget? = null) {
        val selected = useSavings == savings && fund == special
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected, role = Role.RadioButton) {
                onSelect(useSavings, fund?.id)
            }, verticalAlignment = Alignment.CenterVertically,
        ) {
            FundingIcon(useSavings, fund)
            Text(label, Modifier.weight(1f).padding(horizontal = 12.dp))
            if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.entry_attribution)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup()) {
                Choice(stringResource(R.string.daily))
                Choice(stringResource(R.string.from_savings), useSavings = true)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(if (specials.isEmpty()) R.string.entry_no_funds else R.string.entry_funds, year),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                specials.forEach { Choice(specialLabel(it.name), fund = it) }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun CategoryChooser(options: List<String>, selected: String, dismiss: () -> Unit, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.category)) },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(74.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(options, key = { it }) { raw ->
                    Surface(
                        selected = raw == selected, onClick = { onSelect(raw) }, shape = RoundedCornerShape(12.dp),
                        color = if (raw == selected) colors.primaryContainer else colors.surfaceContainerHigh,
                    ) {
                        Column(Modifier.heightIn(min = 84.dp).padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            CategoryIcon(raw, 36.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(categoryLabel(raw), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AmountDisplay(calc: Calculator, validate: Boolean, onChange: (Calculator) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    LaunchedEffect(calc.expression) { scroll.scrollTo(scroll.maxValue) }
    val error = when {
        calc.divisionByZero -> R.string.entry_divide_zero
        calc.pending -> if (validate) R.string.entry_incomplete else null
        calc.cents == null -> R.string.entry_too_large
        calc.cents < 0 || validate && !calc.canSave -> R.string.entry_positive
        else -> null
    }
    Surface(shape = RoundedCornerShape(12.dp), color = colors.surface,
        border = BorderStroke(1.dp, if (error == null) colors.outlineVariant else colors.error)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 78.dp).clickable { focus.clearFocus() }.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("¥", color = colors.onSurfaceVariant, fontSize = 22.sp)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.End) {
                Text(
                    calc.expression.replace('-', '−'), Modifier.horizontalScroll(scroll), maxLines = 1,
                    fontSize = when (calc.expression.length) { in 1..7 -> 44.sp; in 8..11 -> 34.sp; else -> 26.sp },
                    fontWeight = FontWeight.Medium,
                )
                if (error != null) {
                    Text(stringResource(error), color = colors.error, style = MaterialTheme.typography.labelMedium)
                } else if (calc.cents != null && calc.expression.any { it in "+-×÷" }) {
                    Text("= ${Money.yuan(calc.cents)}", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
            Box(
                Modifier.size(52.dp).clip(CircleShape).combinedClickable(
                    role = Role.Button, onLongClickLabel = stringResource(R.string.entry_clear),
                    onLongClick = { focus.clearFocus(); onChange(Calculator()) },
                    onClick = { focus.clearFocus(); onChange(calc.press('⌫')) },
                ), contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.entry_backspace), Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun Keypad(height: Dp, press: (Char) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in listOf("+789", "-456", "×123", "÷0.=")) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEachIndexed { column, key ->
                    val color = when {
                        column == 0 -> colors.primaryContainer
                        key == '=' -> colors.primary
                        else -> colors.surfaceContainer
                    }
                    Surface(
                        onClick = { press(key) }, modifier = Modifier.weight(1f).height(height),
                        shape = RoundedCornerShape(10.dp), color = color,
                        border = if (column == 0 || key == '=') null else BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(if (key == '-') "−" else key.toString(), fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateTimeRow(timeMs: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val locale = LocalConfiguration.current.locales[0]
    val dt = Times.localDateTime(timeMs)
    val use24h = DateFormat.is24HourFormat(context)
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(dt)
    val pattern = DateFormat.getBestDateTimePattern(locale, if (use24h) "Hm" else "hm")
    val time = DateTimeFormatter.ofPattern(pattern, locale).format(dt)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(modifier = Modifier.weight(1f), onClick = {
            focus.clearFocus()
            DatePickerDialog(context, { _, year, month, day ->
                onChange(Times.msOf(LocalDate.of(year, month + 1, day), dt.toLocalTime()))
            }, dt.year, dt.monthValue - 1, dt.dayOfMonth).show()
        }) {
            Icon(Icons.Rounded.CalendarToday, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(date, style = MaterialTheme.typography.titleSmall)
        }
        VerticalDivider(Modifier.height(24.dp))
        TextButton(modifier = Modifier.weight(1f), onClick = {
            focus.clearFocus()
            TimePickerDialog(context, { _, hour, minute ->
                onChange(Times.msOf(dt.toLocalDate(), LocalTime.of(hour, minute)))
            }, dt.hour, dt.minute, use24h).show()
        }) {
            Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(time, style = MaterialTheme.typography.titleSmall)
        }
    }
}
