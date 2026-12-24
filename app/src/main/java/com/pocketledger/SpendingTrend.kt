package com.pocketledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun SpendingTrend(values: List<Long>, labels: List<String>, dailyLimit: Long?) {
    val title = stringResource(if (dailyLimit == null) R.string.monthly_trend else R.string.daily_trend)
    val quarter = dailyLimit == null && values.size == 3
    var table by rememberSaveable { mutableStateOf(false) }
    SectionTitle(title) {
        if (!quarter) TextButton({ table = !table }) {
            Text(stringResource(if (table) R.string.hide_amounts else R.string.see_amounts))
        }
    }
    val peak = values.indices.maxBy { values[it] }
    if (table || quarter) {
        labels.forEachIndexed { i, label ->
            AmountRow(label, values[i])
            if (quarter) ProgressBar(values[i].toFloat() / values[peak].coerceAtLeast(1), Modifier.padding(horizontal = 16.dp))
        }
        return
    }

    val colors = MaterialTheme.colorScheme
    val max = maxOf(values[peak], dailyLimit ?: 0L, 1L).toFloat()
    var selection by remember(values) { mutableIntStateOf(peak) }
    val valueLabel = "${labels[selection]}  ${Money.yuan(values[selection])}"
    fun select(x: Float, width: Int) {
        selection = (x / width * values.lastIndex).roundToInt().coerceIn(values.indices)
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caption(valueLabel, Modifier.weight(1f), colors.primary)
            if (dailyLimit != null) Caption(stringResource(R.string.daily_average, Money.yuan(dailyLimit)))
        }
        Canvas(
            Modifier.fillMaxWidth().height(130.dp).padding(horizontal = 6.dp, vertical = 10.dp)
                .semantics { contentDescription = "$title: $valueLabel" }
                .pointerInput(values) { detectTapGestures { select(it.x, size.width) } }
                .pointerInput(values) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Move && !event.changes.first().pressed) {
                                select(event.changes.first().position.x, size.width)
                            }
                        }
                    }
                }
                .onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val delta = when (it.key) {
                        Key.DirectionLeft -> -1
                        Key.DirectionRight -> 1
                        else -> return@onKeyEvent false
                    }
                    selection = (selection + delta).coerceIn(values.indices)
                    true
                }.focusable(),
        ) {
            val step = size.width / values.lastIndex.coerceAtLeast(1)
            fun y(cents: Long) = size.height * (1 - cents / max)
            drawLine(colors.outlineVariant, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            if (dailyLimit != null) {
                val limit = y(dailyLimit)
                drawLine(colors.onSurfaceVariant, Offset(0f, limit), Offset(size.width, limit), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            }
            val line = Path().apply {
                moveTo(0f, y(values.first()))
                for (i in 1..values.lastIndex) lineTo(i * step, y(values[i]))
            }
            drawPath(line, colors.primary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val point = Offset(selection * step, y(values[selection]))
            drawLine(colors.outline, point, Offset(point.x, size.height), 1.dp.toPx())
            drawCircle(colors.primary, 4.dp.toPx(), point)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val steps = minOf(values.lastIndex, 4)
            for (i in 0..steps) Caption(labels[(i * values.lastIndex.toFloat() / steps.coerceAtLeast(1)).roundToInt()])
        }
    }
}
