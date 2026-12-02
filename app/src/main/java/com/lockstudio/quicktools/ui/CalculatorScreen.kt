package com.lockstudio.quicktools.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.MathContext

@Composable
fun CalculatorScreen(modifier: Modifier = Modifier) {
    var expression by remember { mutableStateOf("") }
    var lastHistory by remember { mutableStateOf("") }

    val buttons = listOf(
        listOf("C", "⌫", "%", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"),
        listOf("0", ".", "=", "")
    )

    fun onKeyPress(key: String) {
        when (key) {
            "C" -> {
                expression = ""
                lastHistory = ""
            }
            "⌫" -> {
                if (expression.isNotEmpty()) {
                    expression = expression.dropLast(1)
                }
            }
            "=" -> {
                if (expression.isNotBlank()) {
                    val result = evaluateArithmeticExpression(expression)
                    if (result != null) {
                        lastHistory = "$expression ="
                        expression = result
                    }
                }
            }
            "%" -> {
                val result = evaluateArithmeticExpression(expression)
                if (result != null) {
                    val pct = BigDecimal(result).divide(BigDecimal(100), MathContext.DECIMAL64)
                        .stripTrailingZeros().toPlainString()
                    lastHistory = "$expression% ="
                    expression = pct
                }
            }
            else -> {
                val isOperator = key in setOf("+", "−", "×", "÷")
                if (isOperator && expression.isEmpty()) return
                if (isOperator && expression.last().toString() in setOf("+", "−", "×", "÷")) {
                    expression = expression.dropLast(1) + key
                } else {
                    expression += key
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.End
            ) {
                if (lastHistory.isNotEmpty()) {
                    Text(
                        text = lastHistory,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = expression.ifEmpty { "0" },
                    fontSize = 44.sp,
                    lineHeight = 50.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            buttons.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { key ->
                        if (key.isEmpty()) return@forEach
                        val isEquals = key == "="
                        val isOp = key in setOf("÷", "×", "−", "+", "%", "C", "⌫")
                        val weight = if (key == "0") 2f else 1f

                        if (isEquals) {
                            Button(
                                onClick = { onKeyPress(key) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(weight)
                                    .height(64.dp)
                            ) {
                                Text(key, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else if (isOp) {
                            FilledTonalButton(
                                onClick = { onKeyPress(key) },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                modifier = Modifier
                                    .weight(weight)
                                    .height(64.dp)
                            ) {
                                Text(key, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { onKeyPress(key) },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                                modifier = Modifier
                                    .weight(weight)
                                    .height(64.dp)
                            ) {
                                Text(
                                    text = key,
                                    fontSize = 22.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun evaluateArithmeticExpression(raw: String): String? {
    return try {
        val tokens = mutableListOf<String>()
        var currentNumber = StringBuilder()
        for (ch in raw) {
            if (ch.isDigit() || ch == '.') {
                currentNumber.append(ch)
            } else if (ch in setOf('+', '−', '×', '÷')) {
                if (currentNumber.isNotEmpty()) {
                    tokens.add(currentNumber.toString())
                    currentNumber = StringBuilder()
                }
                tokens.add(ch.toString())
            }
        }
        if (currentNumber.isNotEmpty()) tokens.add(currentNumber.toString())
        if (tokens.isEmpty()) return null

        // Pass 1: Multiplication & Division
        val pass1 = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]
            if ((token == "×" || token == "÷") && pass1.isNotEmpty() && i + 1 < tokens.size) {
                val left = BigDecimal(pass1.removeAt(pass1.lastIndex))
                val right = BigDecimal(tokens[i + 1])
                val res = if (token == "×") {
                    left.multiply(right, MathContext.DECIMAL64)
                } else {
                    if (right.compareTo(BigDecimal.ZERO) == 0) return "Error"
                    left.divide(right, MathContext.DECIMAL64)
                }
                pass1.add(res.stripTrailingZeros().toPlainString())
                i += 2
            } else {
                pass1.add(token)
                i++
            }
        }

        // Pass 2: Addition & Subtraction
        var total = BigDecimal(pass1[0])
        var j = 1
        while (j + 1 < pass1.size) {
            val op = pass1[j]
            val rhs = BigDecimal(pass1[j + 1])
            total = if (op == "+") total.add(rhs) else total.subtract(rhs)
            j += 2
        }
        total.stripTrailingZeros().toPlainString()
    } catch (_: Exception) {
        null
    }
}
