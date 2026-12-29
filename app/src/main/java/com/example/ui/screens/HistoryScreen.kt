package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.MonthlyCycle
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitKey
import com.example.domain.AuditAlert
import com.example.domain.AuditSeverity
import com.example.domain.BillMetrics
import com.example.domain.CycleSummary
import com.example.domain.DuplicateGuard
import com.example.domain.Formatters
import com.example.ui.components.AuditAlertBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmallPill
import com.example.ui.components.SolarCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.SolarUiState

@Composable
fun HistoryScreen(
    state: SolarUiState.Ready,
    onExportCsv: () -> Unit,
    onExportPdf: (CycleSummary) -> Unit,
    onOpenDetail: (CycleSummary) -> Unit,
    onTogglePaid: (MonthlyCycle) -> Unit,
    modifier: Modifier = Modifier
) {
    val historyDuplicates = DuplicateGuard.findHistoryDuplicates(state.cycles, state.workspace)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Histórico & Auditoria",
                subtitle = "${state.summariesDesc.size} ciclo(s) registrado(s) · Toque em um mês para auditar tarifas e notas"
            )
        }

        if (historyDuplicates.isNotEmpty()) {
            items(historyDuplicates.size) { idx ->
                val dup = historyDuplicates[idx]
                AuditAlertBanner(
                    alert = AuditAlert(
                        title = dup.title,
                        message = dup.message,
                        severity = AuditSeverity.ERROR
                    )
                )
            }
        }

        // Export action buttons
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onExportCsv,
                    enabled = state.summariesDesc.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_csv_button")
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = stringResource(R.string.cd_export_csv), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar CSV")
                }
                Button(
                    onClick = { state.selectedSummary?.let(onExportPdf) },
                    enabled = state.selectedSummary != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_pdf_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = stringResource(R.string.cd_export_pdf), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gerar PDF")
                }
            }
        }

        // Compact scrollable summary table
        if (state.summariesDesc.isNotEmpty()) {
            item {
                SolarCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val cgShort = state.workspace.unitFor(UnitKey.CHA_GRANDE).displayName.take(9)
                        val bvShort = state.workspace.unitFor(UnitKey.BOA_VIAGEM).displayName.take(8)
                        val caShort = state.workspace.unitFor(UnitKey.CASA_AMARELA).displayName.take(8)
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            TableCell("Mês", 70, bold = true)
                            TableCell("Injetado", 90, bold = true)
                            TableCell("$cgShort/2", 90, bold = true)
                            TableCell("$bvShort", 90, bold = true)
                            TableCell("$caShort", 90, bold = true)
                            TableCell("Líquida", 100, bold = true)
                            TableCell("Saldo kWh", 85, bold = true)
                        }
                        HorizontalDivider(color = SolarTheme.colors.cardBorder)
                        state.summariesDesc.forEach { s ->
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                TableCell(s.cycle.referenceMonth, 70, bold = true)
                                TableCell(Formatters.kwhPlain(s.totalInjectedKwh), 90)
                                TableCell(Formatters.brl(s.siteDiscountPerPartnerBrl), 90)
                                TableCell(Formatters.brl(s.boaViagem.netSavingsBrl), 90)
                                TableCell(Formatters.brl(s.casaAmarela.netSavingsBrl), 90)
                                TableCell(Formatters.brl(s.totalNetSavingsBrl), 100, bold = true)
                                TableCell(Formatters.kwhPlain(s.totalBalanceKwh), 85)
                            }
                        }
                    }
                }
            }
        }

        // Detailed interactive row cards
        items(state.summariesDesc, key = { it.cycle.sortKey }) { s ->
            Card(
                onClick = { onOpenDetail(s) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, SolarTheme.colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_row_${s.cycle.sortKey}")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = s.cycle.referenceMonth,
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                fontWeight = FontWeight.Bold
                            )
                            StatusBadge(status = s.cycle.statusEnum())
                        }
                        SmallPill(
                            label = if (s.cycle.transferPaid) "Acertado" else "Pendente",
                            background = if (s.cycle.transferPaid) SolarTheme.colors.economyEmeraldContainer else SolarTheme.colors.solarAmberContainer,
                            foreground = if (s.cycle.transferPaid) SolarTheme.colors.economyEmerald else SolarTheme.colors.solarAmber,
                            icon = if (s.cycle.transferPaid) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Economia líquida", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.brl(s.totalNetSavingsBrl), style = MaterialTheme.typography.titleMedium.tabular(), color = SolarTheme.colors.economyEmerald)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Abat. Sítio (cada)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.brl(s.siteDiscountPerPartnerBrl), style = MaterialTheme.typography.titleSmall.tabular())
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Injetado", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.kwhPlain(s.totalInjectedKwh) + " kWh", style = MaterialTheme.typography.labelLarge.tabular())
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onTogglePaid(s.cycle) }) {
                            Text(if (s.cycle.transferPaid) "Reabrir acerto" else "Confirmar acerto")
                        }
                        TextButton(onClick = { onOpenDetail(s) }) {
                            Text("Ver auditoria")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun TableCell(text: String, widthDp: Int, bold: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.tabular(),
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.width(widthDp.dp)
    )
}

@Composable
fun CycleAuditDetailDialog(
    summary: CycleSummary,
    workspace: SolarWorkspace,
    onDismiss: () -> Unit,
    onEdit: (MonthlyCycle) -> Unit,
    onExportPdf: (CycleSummary) -> Unit,
    onDelete: (MonthlyCycle) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Auditoria ${summary.cycle.referenceMonth}", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Injetado: ${Formatters.kwh(summary.totalInjectedKwh)} · Balanço: ${Formatters.kwh(summary.balanceDiscrepancyKwh)}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close_dialog))
                    }
                }

                summary.alerts.forEach { alert -> AuditAlertBanner(alert = alert) }

                if (summary.cycle.auditNote.isNotBlank()) {
                    SolarCard {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Observação", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(summary.cycle.auditNote, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                SolarCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val p1 = workspace.partnerCiroName.ifBlank { "Sócio 1" }
                        val p2 = workspace.partnerJoaoName.ifBlank { "Sócio 2" }
                        Text("Divisão dos Investidores", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        AuditLine("Sítio utilizou da usina (base do abatimento)", Formatters.kwh(summary.energyFlow.siteUsedKwh))
                        AuditLine("Abatimento manutenção (50% cada)", Formatters.brl(summary.siteDiscountPerPartnerBrl))
                        summary.netMaintenanceQuotaBrl?.let {
                            AuditLine("Cota líquida manutenção (por investidor)", Formatters.brl(it))
                        }
                        AuditLine("Benefício total $p1 (casa + ½ sítio)", Formatters.brl(summary.ciroTotalBenefitBrl))
                        AuditLine("Benefício total $p2 (casa + ½ sítio)", Formatters.brl(summary.joaoTotalBenefitBrl))
                    }
                }

                AuditUnitCard(
                    title = workspace.unitFor(UnitKey.CHA_GRANDE).displayName,
                    metrics = summary.chaGrande,
                    bill = summary.cycle.billFor(UnitKey.CHA_GRANDE),
                    isGenerator = true,
                    reconciledBalanceKwh = summary.energyFlow.siteReserveBalanceKwh,
                    printedPreRateioSurplusKwh = summary.energyFlow.generatorPrintedSurplusKwh,
                    creditExpirationMonth = summary.energyFlow.creditExpirationMonth
                )
                AuditUnitCard(
                    title = "${workspace.unitFor(UnitKey.CASA_AMARELA).displayName} (${workspace.partnerCiroName})",
                    metrics = summary.casaAmarela,
                    bill = summary.cycle.billFor(UnitKey.CASA_AMARELA),
                    isGenerator = false,
                    reconciledBalanceKwh = summary.investor1.homeBalanceNextKwh,
                    sceeSurplusKwh = summary.investor1.homeSceeSurplusKwh,
                    creditsUsedKwh = summary.investor1.homeCreditsUsedKwh
                )
                AuditUnitCard(
                    title = "${workspace.unitFor(UnitKey.BOA_VIAGEM).displayName} (${workspace.partnerJoaoName})",
                    metrics = summary.boaViagem,
                    bill = summary.cycle.billFor(UnitKey.BOA_VIAGEM),
                    isGenerator = false,
                    reconciledBalanceKwh = summary.investor2.homeBalanceNextKwh,
                    sceeSurplusKwh = summary.investor2.homeSceeSurplusKwh,
                    creditsUsedKwh = summary.investor2.homeCreditsUsedKwh
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onEdit(summary.cycle) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Editar")
                    }
                    Button(
                        onClick = { onExportPdf(summary) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                }
                TextButton(
                    onClick = { onDelete(summary.cycle) },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Excluir ciclo", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun AuditUnitCard(
    title: String,
    metrics: BillMetrics,
    bill: com.example.data.model.UnitBill?,
    isGenerator: Boolean,
    reconciledBalanceKwh: Double,
    printedPreRateioSurplusKwh: Double = 0.0,
    creditExpirationMonth: String = "",
    sceeSurplusKwh: Double = 0.0,
    creditsUsedKwh: Double = 0.0
) {
    SolarCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (bill != null && (bill.invoiceNumber.isNotBlank() || bill.invoiceAccessKey.isNotBlank() || bill.sourceFileName.isNotBlank())) {
                val metaParts = buildList {
                    if (bill.invoiceNumber.isNotBlank()) add("Nota: ${bill.invoiceNumber}")
                    if (bill.invoiceAccessKey.isNotBlank()) add("NF3-e: …${bill.invoiceAccessKey.takeLast(8)}")
                    if (bill.sourceFileName.isNotBlank()) add("PDF: ${bill.sourceFileName}")
                }
                Text(
                    metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (bill != null && bill.previousReadingDate.isNotBlank()) {
                Text(
                    "Leitura: ${bill.previousReadingDate} a ${bill.currentReadingDate} (${bill.daysInCycle} dias) · Venc.: ${bill.dueDate}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            bill?.meters?.forEach { m ->
                Text(
                    "Medidor ${m.meterNumber}: ${Formatters.kwhPlain(m.previousReading)} → ${Formatters.kwhPlain(m.currentReading)} (×${Formatters.formatEditableNumber(m.constant, 0)}) = ${Formatters.kwh(m.consumedKwh())}" +
                        if (m.replacedDate.isNotBlank()) " [subst. ${m.replacedDate}]" else "",
                    style = MaterialTheme.typography.labelSmall.tabular()
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = SolarTheme.colors.cardBorder)
            AuditLine("Rede / Compensado / Residual", "${Formatters.kwhPlain(metrics.networkConsumptionKwh)} / ${Formatters.kwhPlain(metrics.compensatedKwh)} / ${Formatters.kwhPlain(metrics.residualBilledKwh)} kWh")

            // Informações Importantes da Fatura (SCEE / MMGD)
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = SolarTheme.colors.cardBorder)
            Text(
                text = "Informações Importantes da Fatura:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            if (isGenerator) {
                if ((bill?.injectedKwh ?: 0.0) > 0.0) {
                    AuditLine("MMGD Injetado no mês", Formatters.kwh(bill!!.injectedKwh))
                }
                AuditLine("Ajuste CAT (abatido no sítio)", "-${Formatters.kwh(metrics.compensatedKwh)}")
                if (printedPreRateioSurplusKwh > 0.0) {
                    AuditLine("Excedente pré-rateio (DANFE)", Formatters.kwh(printedPreRateioSurplusKwh))
                }
                val expSuffix = if (creditExpirationMonth.isNotBlank()) " (expira $creditExpirationMonth)" else ""
                AuditLine("Reserva pós-rateio (10%)", "${Formatters.kwh(reconciledBalanceKwh)}$expSuffix")
            } else {
                AuditLine("Ajuste CAT (compensado)", "-${Formatters.kwh(metrics.compensatedKwh)}")
                AuditLine("SCEE Excedente do mês", Formatters.kwh(sceeSurplusKwh))
                AuditLine("Créditos anteriores usados", Formatters.kwh(creditsUsedKwh))
                AuditLine("Saldo p/ próximo ciclo", Formatters.kwh(reconciledBalanceKwh))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = SolarTheme.colors.cardBorder)
            if (bill != null) {
                AuditLine("Tarifa TUSD c/ trib.", Formatters.tariffFull(bill.tusdUnitPriceWithTax))
                AuditLine("Tarifa TE c/ trib.", Formatters.tariffFull(bill.teUnitPriceWithTax))
            }
            AuditLine("Economia Bruta", Formatters.brl(metrics.grossSavingsBrl))
            AuditLine("TUSD GDII / Fio B (${Formatters.tariffPerKwh(metrics.fioBPerKwh)})", "-${Formatters.brl(metrics.fioBBrl)}")
            AuditLine("Economia Líquida (${Formatters.tariffPerKwh(metrics.netTariffPerKwh)})", Formatters.brl(metrics.netSavingsBrl))
            if (bill != null && metrics.nonSolarTotalBrl > 0.0) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = SolarTheme.colors.cardBorder)
                Text("Fora do cálculo solar:", style = MaterialTheme.typography.labelSmall, color = SolarTheme.colors.fioBCoral, fontWeight = FontWeight.SemiBold)
                if (bill.publicLightingBrl > 0) AuditLine("Iluminação Pública", Formatters.brl(bill.publicLightingBrl))
                if (bill.icmsCdeBrl > 0) AuditLine("ICMS-CDE", Formatters.brl(bill.icmsCdeBrl))
                if (bill.penaltyBrl > 0) AuditLine("Multa", Formatters.brl(bill.penaltyBrl))
                if (bill.interestBrl > 0) AuditLine("Juros", Formatters.brl(bill.interestBrl))
                if (bill.otherAdjustmentsBrl != 0.0) AuditLine("Outros ajustes", Formatters.brl(bill.otherAdjustmentsBrl))
            }
            if (bill != null && bill.boletoTotalBrl > 0.0) {
                AuditLine("Total Boleto", Formatters.brl(bill.boletoTotalBrl))
            }
        }
    }
}

@Composable
private fun AuditLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.tabular(), fontWeight = FontWeight.Medium)
    }
}
