package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object Formatters {
    private val ptBr = Locale("pt", "BR")
    private val symbols = DecimalFormatSymbols(ptBr).apply {
        decimalSeparator = ','
        groupingSeparator = '.'
    }

    private val currencyFormat = DecimalFormat("#,##0.00", symbols)
    private val kwhFormat = DecimalFormat("#,##0.00", symbols)
    private val unitTariffFormat = DecimalFormat("0.0000", symbols)
    private val fullTariffFormat = DecimalFormat("0.00000000", symbols)
    private val pctFormat = DecimalFormat("#,##0.0", symbols)

    fun brl(value: Double): String = "R$ ${currencyFormat.format(round2(value))}"

    fun brlPlain(value: Double): String = currencyFormat.format(round2(value))

    fun kwh(value: Double): String = "${kwhFormat.format(round2(value))} kWh"

    fun kwhPlain(value: Double): String = kwhFormat.format(round2(value))

    fun tariffPerKwh(value: Double): String = "R$ ${unitTariffFormat.format(value)}/kWh"

    fun tariffFull(value: Double): String = "R$ ${fullTariffFormat.format(value)}"

    fun percent(value: Double): String = "${pctFormat.format(value)}%"

    fun round2(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    /** Parse both PT-BR ("1.149,75") and dot-decimal ("1149.75") strings safely. */
    fun parsePtBrDouble(input: String): Double {
        val cleaned = input.trim()
            .replace("R$", "")
            .replace("kWh", "", ignoreCase = true)
            .replace(" ", "")
        if (cleaned.isEmpty()) return 0.0
        val normalized = if (cleaned.contains(",") && cleaned.contains(".")) {
            // Decide which is decimal separator by last occurrence
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(",", ".")
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.contains(",")) {
            cleaned.replace(",", ".")
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull() ?: 0.0
    }

    fun formatEditableNumber(value: Double, decimals: Int = 2): String {
        if (!value.isFinite() || value == 0.0) return "0"
        val pattern = if (decimals <= 0) "0" else "0.${"0".repeat(decimals)}"
        return DecimalFormat(pattern, symbols).apply {
            isGroupingUsed = false
        }.format(value)
    }

    /** Converts "MM/YYYY" -> "YYYY-MM" for sorting & Firestore document IDs. */
    fun refMonthToSortKey(refMonth: String): String {
        val parts = refMonth.trim().split("/")
        if (parts.size != 2) return "0000-00"
        val month = parts[0].padStart(2, '0')
        val year = parts[1].padStart(4, '0')
        return "$year-$month"
    }

    fun isValidRefMonth(refMonth: String): Boolean {
        val regex = Regex("^(0[1-9]|1[0-2])/20[2-9][0-9]$")
        return regex.matches(refMonth.trim())
    }

    /** Normalizes labels like "dezembro de 2026", "dez/2026", or "12/2026" into "MM/YYYY". */
    fun normalizeRefMonth(raw: String): String {
        val cleaned = raw.trim().lowercase(ptBr)
        if (cleaned.isEmpty()) return ""
        if (isValidRefMonth(cleaned)) return cleaned

        Regex("\\b(0?[1-9]|1[0-2])\\s*/\\s*(20[2-9][0-9])\\b").find(cleaned)?.let { m ->
            return "${m.groupValues[1].padStart(2, '0')}/${m.groupValues[2]}"
        }

        val monthMap = mapOf(
            "janeiro" to "01", "jan" to "01",
            "fevereiro" to "02", "fev" to "02",
            "março" to "03", "marco" to "03", "mar" to "03",
            "abril" to "04", "abr" to "04",
            "maio" to "05", "mai" to "05",
            "junho" to "06", "jun" to "06",
            "julho" to "07", "jul" to "07",
            "agosto" to "08", "ago" to "08",
            "setembro" to "09", "set" to "09",
            "outubro" to "10", "out" to "10",
            "novembro" to "11", "nov" to "11",
            "dezembro" to "12", "dez" to "12"
        )
        val yearMatch = Regex("\\b(20[2-9][0-9])\\b").find(cleaned)
        if (yearMatch != null) {
            val year = yearMatch.groupValues[1]
            for ((name, mm) in monthMap) {
                if (Regex("\\b$name\\b").containsMatchIn(cleaned)) {
                    return "$mm/$year"
                }
            }
        }
        return raw.trim()
    }

    /** Months between referenceMonth ("MM/YYYY") and expirationMonth ("MM/YYYY"). */
    fun monthsBetween(fromMmYyyy: String, toMmYyyy: String): Int? {
        val from = fromMmYyyy.trim().split("/")
        val to = toMmYyyy.trim().split("/")
        if (from.size != 2 || to.size != 2) return null
        val fm = from[0].toIntOrNull() ?: return null
        val fy = from[1].toIntOrNull() ?: return null
        val tm = to[0].toIntOrNull() ?: return null
        val ty = to[1].toIntOrNull() ?: return null
        return (ty - fy) * 12 + (tm - fm)
    }

    fun monthNamePtBr(refMonth: String): String {
        val parts = refMonth.split("/")
        if (parts.size != 2) return refMonth
        val names = listOf(
            "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
            "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
        )
        val idx = (parts[0].toIntOrNull() ?: return refMonth) - 1
        return if (idx in names.indices) "${names[idx]}/${parts[1]}" else refMonth
    }

    /** True for blank or template placeholder UCs like "000.000.000-00", "000.000.000-01", "000.000.000-02". */
    fun isPlaceholderUc(raw: String): Boolean =
        raw.filter { it.isDigit() }.trimStart('0').length < 4
}
