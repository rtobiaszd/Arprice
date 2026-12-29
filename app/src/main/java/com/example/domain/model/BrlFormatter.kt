package com.example.domain.model

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BrlFormatter {
    private val ptBr = Locale("pt", "BR")
    private val currencyFormat = NumberFormat.getCurrencyInstance(ptBr)
    private val shortDateFormat = SimpleDateFormat("dd/MM", ptBr)
    private val fullDateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", ptBr)

    fun formatCurrency(value: Double): String = currencyFormat.format(value)

    fun formatUnitPrice(unitPrice: Double, unit: NormalizedUnit): String =
        "${currencyFormat.format(unitPrice)}${unit.displaySuffix}"

    fun formatShortDate(epochMs: Long): String = shortDateFormat.format(Date(epochMs))

    fun formatFullDate(epochMs: Long): String = fullDateFormat.format(Date(epochMs))
}
