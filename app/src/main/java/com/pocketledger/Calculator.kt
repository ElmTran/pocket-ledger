package com.pocketledger

import java.io.Serializable
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private const val operators = "+-×÷"

internal data class Calculator(
    val expression: String = "0",
    val replaceOnDigit: Boolean = false,
) : Serializable {
    val pending = expression.last() in operators
    private val result = if (pending) null else evaluate(expression)
    val divisionByZero = !pending && result == null
    val cents = result?.let { Money.parse(it.abs().toPlainString())?.times(it.signum()) }
    val canSave = cents != null && cents > 0

    fun press(key: Char): Calculator {
        when (key) {
            '⌫' -> return Calculator(expression.dropLast(1).takeUnless { it.isEmpty() || it == "-" } ?: "0")
            '=' -> return if (result == null || cents == null) this else Calculator(result.stripTrailingZeros().toPlainString(), true)
            in operators -> return Calculator((if (pending) expression.dropLast(1) else expression) + key)
            !in "0123456789." -> return this
        }
        val base = if (replaceOnDigit) "" else expression
        val operand = base.takeLastWhile { it !in operators }
        val next = when {
            key == '.' && operand.isEmpty() -> "0."
            operand == "0" && key != '.' -> key.toString()
            else -> operand + key
        }
        if (Money.parse(next) == null) return this
        return Calculator(base.dropLast(operand.length) + next)
    }
}

// Accumulate products before adding them; round to cents only at the end.
private fun evaluate(expression: String): BigDecimal? {
    var sum = BigDecimal.ZERO
    var term = BigDecimal.ZERO
    var op = '+'
    var start = 0
    for ((i, ch) in (expression + '+').withIndex()) {
        if (ch !in operators) continue
        if (i > 0) {
            val n = expression.substring(start, i).toBigDecimal()
            when (op) {
                '+', '-' -> {
                    sum += term
                    term = if (op == '-') -n else n
                }
                '×' -> term *= n
                '÷' -> {
                    if (n.signum() == 0) return null
                    term = term.divide(n, MathContext.DECIMAL128)
                }
            }
        }
        op = ch
        start = i + 1
    }
    return (sum + term).setScale(2, RoundingMode.HALF_UP)
}
