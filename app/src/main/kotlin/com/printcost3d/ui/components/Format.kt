package com.printcost3d.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Formatage des montants dans la devise choisie. */
data class MoneyFormat(val symbol: String = "€") {
    private val prefix = symbol in setOf("$", "£", "US$", "CA$", "CHF")

    fun format(v: Double, decimals: Int = 2): String {
        val nf = NumberFormat.getNumberInstance(Locale.FRANCE).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        val s = nf.format(if (v.isFinite()) v else 0.0)
        return if (prefix) "$symbol$s" else "$s $symbol"
    }
}

val LocalMoney = staticCompositionLocalOf { MoneyFormat() }

@Composable
fun Double.money(decimals: Int = 2): String = LocalMoney.current.format(this, decimals)

fun Double.fmt(decimals: Int = 1): String {
    val nf = NumberFormat.getNumberInstance(Locale.FRANCE).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = decimals
    }
    return nf.format(if (isFinite()) this else 0.0)
}

fun Double.pct(decimals: Int = 1): String = "${fmt(decimals)} %"

/** 125,5 min → « 2 h 06 ». */
fun formatMinutes(minutes: Double): String {
    val total = minutes.roundToInt().coerceAtLeast(0)
    val h = total / 60
    val m = total % 60
    return when {
        h == 0 -> "$m min"
        else -> "$h h ${m.toString().padStart(2, '0')}"
    }
}

fun formatHours(hours: Double): String = formatMinutes(hours * 60)

fun parseDecimal(raw: String): Double? = raw.trim().replace(" ", "").replace(' ', ' ').replace(" ", "").replace(',', '.').toDoubleOrNull()
