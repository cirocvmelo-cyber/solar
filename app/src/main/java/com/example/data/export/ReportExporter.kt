package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.AmortizationScope
import com.example.data.model.ConsumerUnit
import com.example.data.model.CycleStatus
import com.example.data.model.MeterReading
import com.example.data.model.MicrogenReport
import com.example.data.model.MonthlyCycle
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import com.example.domain.AmortizationSummary
import com.example.domain.CycleSummary
import com.example.domain.Formatters
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    /** Exports semicolon-separated UTF-8 BOM CSV compatible with Brazilian Excel. */
    fun exportAndShareCsv(context: Context, summaries: List<CycleSummary>, workspace: SolarWorkspace) {
        val file = File(exportsDir(context), "solarcontrol_historico.csv")
        val sb = StringBuilder()
        sb.append('\uFEFF')
        val cgName = workspace.unitFor(UnitKey.CHA_GRANDE).displayName.replace(";", ",")
        val bvName = workspace.unitFor(UnitKey.BOA_VIAGEM).displayName.replace(";", ",")
        val caName = workspace.unitFor(UnitKey.CASA_AMARELA).displayName.replace(";", ",")
        val p1 = workspace.partnerCiroName.ifBlank { "Sócio 1" }
        val p2 = workspace.partnerJoaoName.ifBlank { "Sócio 2" }
        sb.appendLine("Referência;Status;Injetado (kWh);Consumo Rede (kWh);Compensado (kWh);Residual (kWh);Saldo (kWh);Bruta Total (R$);Fio B Total (R$);Líquida Total (R$);Abat. Manut. $cgName/Investidor (R$);Casa $p1 - $caName (R$);Casa $p2 - $bvName (R$);Total $p1 (R$);Total $p2 (R$);Acerto Manutenção;Nota Auditoria")
        for (s in summaries.sortedByDescending { it.cycle.sortKey }) {
            val paid = if (s.cycle.transferPaid) "Acertado" else "Pendente"
            val note = s.cycle.auditNote.replace(";", ",").replace("\n", " ")
            sb.appendLine(
                listOf(
                    s.cycle.referenceMonth,
                    s.cycle.statusEnum().label,
                    Formatters.kwhPlain(s.totalInjectedKwh),
                    Formatters.kwhPlain(s.totalNetworkConsumptionKwh),
                    Formatters.kwhPlain(s.totalCompensatedKwh),
                    Formatters.kwhPlain(s.totalResidualBilledKwh),
                    Formatters.kwhPlain(s.totalBalanceKwh),
                    Formatters.brlPlain(s.totalGrossSavingsBrl),
                    Formatters.brlPlain(s.totalFioBBrl),
                    Formatters.brlPlain(s.totalNetSavingsBrl),
                    Formatters.brlPlain(s.siteDiscountPerPartnerBrl),
                    Formatters.brlPlain(s.casaAmarela.netSavingsBrl),
                    Formatters.brlPlain(s.boaViagem.netSavingsBrl),
                    Formatters.brlPlain(s.ciroTotalBenefitBrl),
                    Formatters.brlPlain(s.joaoTotalBenefitBrl),
                    paid,
                    note
                ).joinToString(";")
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "Compartilhar histórico CSV")
    }

    /** Generates a clean native printable PDF report for the selected cycle and history. */
    fun exportAndSharePdf(
        context: Context,
        summary: CycleSummary,
        allSummaries: List<CycleSummary>,
        workspace: SolarWorkspace,
        amortization: AmortizationSummary
    ) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 72dpi
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val headerBg = Paint().apply { color = Color.parseColor("#0F4C5C") }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#BCEAF5")
            textSize = 11f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#0F4C5C")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#102026")
            textSize = 10.5f
            isAntiAlias = true
        }
        val boldBodyPaint = Paint().apply {
            color = Color.parseColor("#102026")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#546E7A")
            textSize = 9.5f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D7E2E5")
            strokeWidth = 1f
        }
        val cardBg = Paint().apply { color = Color.parseColor("#F3F7F8") }

        // Header banner
        canvas.drawRect(0f, 0f, 595f, 92f, headerBg)
        canvas.drawText("SolarControl — Relatório de Fechamento", 32f, 44f, titlePaint)
        canvas.drawText(
            "Referência ${summary.cycle.referenceMonth} · Status: ${summary.cycle.statusEnum().label} · Neoenergia PE (GDII / Lei 14.300)",
            32f, 66f, subtitlePaint
        )

        var y = 122f
        canvas.drawText("1. Resumo Executivo do Mês", 32f, y, sectionPaint)
        y += 14f
        canvas.drawRoundRect(32f, y, 563f, y + 64f, 8f, 8f, cardBg)
        canvas.drawText("Energia Injetada", 46f, y + 22f, mutedPaint)
        canvas.drawText(Formatters.kwh(summary.totalInjectedKwh), 46f, y + 42f, boldBodyPaint)
        canvas.drawText("Economia Líquida", 180f, y + 22f, mutedPaint)
        canvas.drawText(Formatters.brl(summary.totalNetSavingsBrl), 180f, y + 42f, boldBodyPaint)
        canvas.drawText("Fio B (TUSD GDII)", 315f, y + 22f, mutedPaint)
        canvas.drawText(Formatters.brl(summary.totalFioBBrl), 315f, y + 42f, boldBodyPaint)
        canvas.drawText("Saldo Créditos", 450f, y + 22f, mutedPaint)
        canvas.drawText(Formatters.kwh(summary.totalBalanceKwh), 450f, y + 42f, boldBodyPaint)

        y += 88f
        canvas.drawText("2. Detalhamento por Unidade Consumidora", 32f, y, sectionPaint)
        y += 18f
        canvas.drawText("Unidade", 32f, y, boldBodyPaint)
        canvas.drawText("Rede", 205f, y, boldBodyPaint)
        canvas.drawText("Comp.", 275f, y, boldBodyPaint)
        canvas.drawText("Bruta", 345f, y, boldBodyPaint)
        canvas.drawText("Fio B", 420f, y, boldBodyPaint)
        canvas.drawText("Líquida", 495f, y, boldBodyPaint)
        y += 6f
        canvas.drawLine(32f, y, 563f, y, linePaint)
        y += 18f

        val cgUnit = workspace.unitFor(UnitKey.CHA_GRANDE)
        val bvUnit = workspace.unitFor(UnitKey.BOA_VIAGEM)
        val caUnit = workspace.unitFor(UnitKey.CASA_AMARELA)
        val p1 = workspace.partnerCiroName.ifBlank { "Sócio 1" }
        val p2 = workspace.partnerJoaoName.ifBlank { "Sócio 2" }

        val rows = listOf(
            "${cgUnit.displayName} (${cgUnit.quotaPercent.toInt()}%)" to summary.chaGrande,
            "${bvUnit.displayName} ($p2)" to summary.boaViagem,
            "${caUnit.displayName} ($p1)" to summary.casaAmarela
        )
        for ((label, m) in rows) {
            canvas.drawText(label, 32f, y, bodyPaint)
            canvas.drawText(Formatters.kwhPlain(m.networkConsumptionKwh), 205f, y, bodyPaint)
            canvas.drawText(Formatters.kwhPlain(m.compensatedKwh), 275f, y, bodyPaint)
            canvas.drawText(Formatters.brlPlain(m.grossSavingsBrl), 345f, y, bodyPaint)
            canvas.drawText(Formatters.brlPlain(m.fioBBrl), 420f, y, bodyPaint)
            canvas.drawText(Formatters.brlPlain(m.netSavingsBrl), 495f, y, boldBodyPaint)
            y += 20f
        }

        y += 14f
        canvas.drawText("3. Divisão entre Investidores & Manutenção do Sítio", 32f, y, sectionPaint)
        y += 20f
        val flow = summary.energyFlow
        canvas.drawText("Sítio utilizou ${Formatters.kwh(flow.siteUsedKwh)} → Abatimento manutenção (50% cada): ${Formatters.brl(summary.siteDiscountPerPartnerBrl)} (${if (summary.cycle.transferPaid) "Acertado" else "Pendente"})", 32f, y, boldBodyPaint); y += 17f
        val expLabel = flow.creditExpirationMonth.takeIf { it.isNotBlank() }?.let { " (expira $it)" } ?: ""
        canvas.drawText("Excedente dividido: ${Formatters.kwh(flow.surplusForSplitKwh)} | Reserva Sítio (${Formatters.percent(flow.siteReservePercent)}): ${Formatters.kwh(flow.siteReserveBalanceKwh)}$expLabel", 32f, y, bodyPaint); y += 17f
        if (workspace.siteMaintenanceQuotaBrl > 0.0 && summary.netMaintenanceQuotaBrl != null) {
            canvas.drawText("Cota cheia manutenção: ${Formatters.brl(workspace.siteMaintenanceQuotaBrl)} → Líquida por investidor: ${Formatters.brl(summary.netMaintenanceQuotaBrl)}", 32f, y, bodyPaint); y += 17f
        }
        canvas.drawText("$p1: Casa ${Formatters.brl(summary.investor1.homeNetSavingsBrl)} + ½ Sítio ${Formatters.brl(summary.siteDiscountPerPartnerBrl)} = ${Formatters.brl(summary.ciroTotalBenefitBrl)}  |  $p2: Casa ${Formatters.brl(summary.investor2.homeNetSavingsBrl)} + ½ Sítio = ${Formatters.brl(summary.joaoTotalBenefitBrl)}", 32f, y, bodyPaint); y += 17f
        if (amortization.investedAmountBrl > 0.0) {
            canvas.drawText("Investimento: ${Formatters.brl(amortization.investedAmountBrl)} | Retorno: ${Formatters.brl(amortization.totalAmortizedBrl)} (${Formatters.percent(amortization.percentAmortized)}) | Restante: ${Formatters.brl(amortization.remainingDebtBrl)}", 32f, y, bodyPaint); y += 17f
        }

        if (summary.cycle.auditNote.isNotBlank()) {
            y += 12f
            canvas.drawText("4. Nota de Auditoria", 32f, y, sectionPaint)
            y += 16f
            val words = summary.cycle.auditNote.split(" ")
            var line = ""
            for (w in words) {
                val test = if (line.isEmpty()) w else "$line $w"
                if (mutedPaint.measureText(test) > 525f) {
                    canvas.drawText(line, 32f, y, mutedPaint)
                    y += 14f
                    line = w
                } else line = test
            }
            if (line.isNotEmpty()) {
                canvas.drawText(line, 32f, y, mutedPaint)
                y += 18f
            }
        }

        y += 16f
        canvas.drawText("5. Histórico Consolidado (${allSummaries.size} ciclos)", 32f, y, sectionPaint)
        y += 18f
        for (h in allSummaries.take(12)) {
            canvas.drawText(
                "${h.cycle.referenceMonth} [${h.cycle.statusEnum().label}]  ·  Injetado: ${Formatters.kwhPlain(h.totalInjectedKwh)}  ·  Líquida: ${Formatters.brl(h.totalNetSavingsBrl)}  ·  Abat./invest.: ${Formatters.brl(h.siteDiscountPerPartnerBrl)}",
                32f, y, bodyPaint
            )
            y += 16f
            if (y > 790f) break
        }

        canvas.drawText("Gerado por SolarControl · Neoenergia PE GDII", 32f, 816f, mutedPaint)
        doc.finishPage(page)

        val safeMonth = summary.cycle.sortKey.ifBlank { "relatorio" }
        val file = File(exportsDir(context), "solarcontrol_$safeMonth.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf", "Compartilhar relatório PDF")
    }

    /** Exports full versioned JSON backup and triggers share sheet. */
    fun exportAndShareBackupJson(
        context: Context,
        workspace: SolarWorkspace,
        cycles: List<MonthlyCycle>
    ) {
        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("app", "SolarControl")
            put("workspace", JSONObject().apply {
                put("partnerCiroName", workspace.partnerCiroName)
                put("partnerJoaoName", workspace.partnerJoaoName)
                put("investedAmountBrl", workspace.investedAmountBrl)
                put("amortizationScope", workspace.amortizationScope)
                put("siteMaintenanceQuotaBrl", workspace.siteMaintenanceQuotaBrl)
                put("units", JSONArray(workspace.units.map { JSONObject(it.toMap()) }))
            })
            put("cycles", JSONArray(cycles.map { c ->
                JSONObject().apply {
                    put("referenceMonth", c.referenceMonth)
                    put("sortKey", c.sortKey)
                    put("status", c.status)
                    put("transferPaid", c.transferPaid)
                    put("totalInjectedKwh", c.totalInjectedKwh)
                    put("auditNote", c.auditNote)
                    c.microReport?.let { put("microReport", JSONObject(it.toMap())) }
                    put("bills", JSONObject().apply {
                        c.bills.forEach { (k, b) ->
                            put(k, JSONObject(b.toMap().toMutableMap().apply {
                                put("meters", JSONArray(b.meters.map { JSONObject(it.toMap()) }))
                            }))
                        }
                    })
                }
            }))
        }
        val file = File(exportsDir(context), "solarcontrol_backup.json")
        file.writeText(root.toString(2), Charsets.UTF_8)
        shareFile(context, file, "application/json", "Exportar backup JSON")
    }

    data class ParsedBackup(
        val partnerCiroName: String,
        val partnerJoaoName: String,
        val investedAmountBrl: Double,
        val amortizationScope: AmortizationScope,
        val siteMaintenanceQuotaBrl: Double,
        val units: List<ConsumerUnit>,
        val cycles: List<MonthlyCycle>
    )

    fun parseBackupJson(rawJson: String): ParsedBackup {
        val root = JSONObject(rawJson)
        val ws = root.getJSONObject("workspace")
        val unitsArr = ws.optJSONArray("units")
        val units = mutableListOf<ConsumerUnit>()
        if (unitsArr != null) {
            for (i in 0 until unitsArr.length()) {
                val u = unitsArr.getJSONObject(i)
                units += ConsumerUnit(
                    unitKey = u.optString("unitKey"),
                    displayName = u.optString("displayName"),
                    ucFormatted = u.optString("ucFormatted"),
                    ucMicrogen = u.optString("ucMicrogen"),
                    clientCode = u.optString("clientCode"),
                    address = u.optString("address"),
                    tariffClass = u.optString("tariffClass"),
                    supplyType = u.optString("supplyType"),
                    currentMeter = u.optString("currentMeter"),
                    quotaPercent = u.optDouble("quotaPercent", 0.0),
                    avgReadingDay = u.optInt("avgReadingDay", 10),
                    financialRole = u.optString("financialRole")
                )
            }
        }
        val cyclesArr = root.optJSONArray("cycles") ?: JSONArray()
        val cycles = mutableListOf<MonthlyCycle>()
        for (i in 0 until cyclesArr.length()) {
            val c = cyclesArr.getJSONObject(i)
            val billsObj = c.optJSONObject("bills") ?: JSONObject()
            val bills = mutableMapOf<String, UnitBill>()
            billsObj.keys().forEach { key ->
                val b = billsObj.getJSONObject(key)
                val metersArr = b.optJSONArray("meters") ?: JSONArray()
                val meters = (0 until metersArr.length()).map { idx ->
                    val m = metersArr.getJSONObject(idx)
                    MeterReading(
                        meterNumber = m.optString("meterNumber"),
                        previousReading = m.optDouble("previousReading", 0.0),
                        currentReading = m.optDouble("currentReading", 0.0),
                        constant = m.optDouble("constant", 1.0),
                        replacedDate = m.optString("replacedDate")
                    )
                }
                bills[key] = UnitBill(
                    unitKey = b.optString("unitKey", key),
                    previousReadingDate = b.optString("previousReadingDate"),
                    currentReadingDate = b.optString("currentReadingDate"),
                    nextReadingDate = b.optString("nextReadingDate"),
                    dueDate = b.optString("dueDate"),
                    daysInCycle = b.optInt("daysInCycle", 30),
                    meters = meters,
                    networkConsumptionKwh = b.optDouble("networkConsumptionKwh", 0.0),
                    compensatedKwh = b.optDouble("compensatedKwh", 0.0),
                    residualBilledKwh = b.optDouble("residualBilledKwh", 0.0),
                    injectedKwh = b.optDouble("injectedKwh", 0.0),
                    sceeSurplusKwh = b.optDouble("sceeSurplusKwh", 0.0),
                    creditsUsedKwh = b.optDouble("creditsUsedKwh", 0.0),
                    generatorSurplusBeforeRateioKwh = b.optDouble("generatorSurplusBeforeRateioKwh", 0.0),
                    balanceNextCycleKwh = b.optDouble("balanceNextCycleKwh", 0.0),
                    creditExpirationMonth = b.optString("creditExpirationMonth"),
                    tusdUnitPriceWithTax = b.optDouble("tusdUnitPriceWithTax", 0.0),
                    teUnitPriceWithTax = b.optDouble("teUnitPriceWithTax", 0.0),
                    tusdBilledValueBrl = b.optDouble("tusdBilledValueBrl", 0.0),
                    teBilledValueBrl = b.optDouble("teBilledValueBrl", 0.0),
                    tusdGdiiValueBrl = b.optDouble("tusdGdiiValueBrl", 0.0),
                    publicLightingBrl = b.optDouble("publicLightingBrl", 0.0),
                    icmsCdeBrl = b.optDouble("icmsCdeBrl", 0.0),
                    penaltyBrl = b.optDouble("penaltyBrl", 0.0),
                    interestBrl = b.optDouble("interestBrl", 0.0),
                    otherAdjustmentsBrl = b.optDouble("otherAdjustmentsBrl", 0.0),
                    totalItemsBrl = b.optDouble("totalItemsBrl", 0.0),
                    boletoTotalBrl = b.optDouble("boletoTotalBrl", 0.0),
                    provisioned = b.optBoolean("provisioned", false),
                    invoiceNumber = b.optString("invoiceNumber"),
                    invoiceAccessKey = b.optString("invoiceAccessKey"),
                    sourceFileHash = b.optString("sourceFileHash"),
                    sourceFileName = b.optString("sourceFileName")
                )
            }
            val mr = c.optJSONObject("microReport")?.let {
                MicrogenReport(
                    periodLabel = it.optString("periodLabel"),
                    injectedKwh = it.optDouble("injectedKwh", 0.0),
                    previousMonthBalanceKwh = it.optDouble("previousMonthBalanceKwh", 0.0),
                    injectedAccumulatedKwh = it.optDouble("injectedAccumulatedKwh", 0.0),
                    creditExpirationMonth = it.optString("creditExpirationMonth"),
                    chaGrandeConsumedKwh = it.optDouble("chaGrandeConsumedKwh", 0.0),
                    chaGrandeCompensatedKwh = it.optDouble("chaGrandeCompensatedKwh", 0.0),
                    chaGrandeBalanceKwh = it.optDouble("chaGrandeBalanceKwh", 0.0),
                    chaGrandePct = it.optDouble("chaGrandePct", 10.0),
                    boaViagemConsumedKwh = it.optDouble("boaViagemConsumedKwh", 0.0),
                    boaViagemCompensatedKwh = it.optDouble("boaViagemCompensatedKwh", 0.0),
                    boaViagemBalanceKwh = it.optDouble("boaViagemBalanceKwh", 0.0),
                    boaViagemPct = it.optDouble("boaViagemPct", 45.0),
                    casaAmarelaConsumedKwh = it.optDouble("casaAmarelaConsumedKwh", 0.0),
                    casaAmarelaCompensatedKwh = it.optDouble("casaAmarelaCompensatedKwh", 0.0),
                    casaAmarelaBalanceKwh = it.optDouble("casaAmarelaBalanceKwh", 0.0),
                    casaAmarelaPct = it.optDouble("casaAmarelaPct", 45.0),
                    sourceFileHash = it.optString("sourceFileHash"),
                    sourceFileName = it.optString("sourceFileName")
                )
            }
            val ref = c.getString("referenceMonth")
            cycles += MonthlyCycle(
                id = c.optString("sortKey").ifBlank { Formatters.refMonthToSortKey(ref) },
                referenceMonth = ref,
                sortKey = c.optString("sortKey").ifBlank { Formatters.refMonthToSortKey(ref) },
                status = CycleStatus.fromRaw(c.optString("status")).name,
                transferPaid = c.optBoolean("transferPaid", false),
                totalInjectedKwh = c.optDouble("totalInjectedKwh", 0.0),
                microReport = mr,
                bills = bills,
                auditNote = c.optString("auditNote")
            )
        }
        return ParsedBackup(
            partnerCiroName = ws.optString("partnerCiroName", "Sócio 1"),
            partnerJoaoName = ws.optString("partnerJoaoName", "Sócio 2"),
            investedAmountBrl = ws.optDouble("investedAmountBrl", 0.0),
            amortizationScope = AmortizationScope.fromRaw(ws.optString("amortizationScope")),
            siteMaintenanceQuotaBrl = ws.optDouble("siteMaintenanceQuotaBrl", 0.0),
            units = units,
            cycles = cycles
        )
    }

    fun shareText(context: Context, text: String, title: String = "Enviar resumo") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun openWhatsApp(context: Context, message: String) {
        val encoded = android.net.Uri.encode(message)
        val waIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/?text=$encoded"))
        try {
            context.startActivity(waIntent)
        } catch (_: Exception) {
            shareText(context, message, "Abrir no WhatsApp")
        }
    }
}
