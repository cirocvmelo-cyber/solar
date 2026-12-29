package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.UnitKey
import com.example.domain.AmortizationSummary
import com.example.domain.CycleSummary
import com.example.domain.Formatters
import com.example.ui.components.AmortizationChart
import com.example.ui.components.AuditAlertBanner
import com.example.ui.components.EnergyFlowCard
import com.example.ui.components.GenerationVsConsumptionChart
import com.example.ui.components.InvestorBenefitCard
import com.example.ui.components.KpiTile
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.NetSavingsVsFioBChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimpleHeroOverviewCard
import com.example.ui.components.SolarCard
import com.example.ui.components.TariffEvolutionChart
import com.example.ui.components.TechnicalDetailsToggleCard
import com.example.ui.components.UnitSummaryCard
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.SolarUiState

@Composable
fun DashboardScreen(
    state: SolarUiState.Ready,
    onSelectCycle: (String) -> Unit,
    onTogglePaid: (CycleSummary) -> Unit,
    onOpenUnitDetail: (CycleSummary) -> Unit,
    onGoToImport: () -> Unit,
    onGoToWhatsApp: () -> Unit,
    onGoToSettings: () -> Unit = {},
    onLoadDemo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val selected = state.selectedSummary
    val summaries = state.summariesDesc
    val currentIdx = summaries.indexOfFirst { it.cycle.sortKey == selected?.cycle?.sortKey }
    var showTechnicalDetails by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (selected == null) {
            item {
                SolarCard {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = SolarTheme.colors.solarAmber,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Nenhum fechamento cadastrado", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Configure suas unidades consumidoras e lance suas faturas — ou carregue um exemplo demonstrativo para explorar o painel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onGoToImport,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("empty_import_button")
                        ) {
                            Text("Lançar primeiro mês")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onGoToSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("empty_settings_button")
                        ) {
                            Text("Configurar unidades e sócios")
                        }
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = onLoadDemo,
                            modifier = Modifier.testTag("empty_load_demo_button")
                        ) {
                            Text("Carregar exemplo demonstrativo (12/2026)")
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // 1. Month Selector
        item {
            MonthSelectorBar(
                referenceMonth = selected.cycle.referenceMonth,
                status = selected.cycle.statusEnum(),
                canGoOlder = currentIdx in 0 until summaries.lastIndex,
                canGoNewer = currentIdx > 0,
                onOlder = {
                    if (currentIdx in 0 until summaries.lastIndex) {
                        onSelectCycle(summaries[currentIdx + 1].cycle.sortKey)
                    }
                },
                onNewer = {
                    if (currentIdx > 0) {
                        onSelectCycle(summaries[currentIdx - 1].cycle.sortKey)
                    }
                }
            )
        }

        // 2. Simple Hero Card (Month Economy + Cumulative + Settlement Action)
        item {
            val cumulativeInjectedKwh = Formatters.round2(summaries.sumOf { it.totalInjectedKwh })
            val cumulativeNetSavingsBrl = Formatters.round2(summaries.sumOf { it.totalNetSavingsBrl })
            SimpleHeroOverviewCard(
                summary = selected,
                cumulativeInjectedKwh = cumulativeInjectedKwh,
                cumulativeNetSavingsBrl = cumulativeNetSavingsBrl,
                onTogglePaid = { onTogglePaid(selected) },
                onGoToWhatsApp = onGoToWhatsApp
            )
        }

        // 3. Individual Investor Real Benefit Cards (Casa + Abatimento Sítio)
        item {
            SectionHeader(
                title = "Ganho Real de Cada Investidor",
                subtitle = "Economia na conta de casa + abatimento no rateio do sítio"
            )
        }
        item {
            InvestorBenefitCard(
                investor = selected.investor1,
                accentColor = SolarTheme.colors.infoBlue,
                accentContainer = SolarTheme.colors.infoBlueContainer,
                onClick = { onOpenUnitDetail(selected) }
            )
        }
        item {
            InvestorBenefitCard(
                investor = selected.investor2,
                accentColor = SolarTheme.colors.economyEmerald,
                accentContainer = SolarTheme.colors.economyEmeraldContainer,
                onClick = { onOpenUnitDetail(selected) }
            )
        }

        // 4. Visual Energy Flow (Injetado -> Sítio -> Excedente 45%/45%/10% + Reserva)
        item {
            EnergyFlowCard(
                flow = selected.energyFlow,
                investor1 = selected.investor1,
                investor2 = selected.investor2
            )
        }

        // 5. Optional Investment Amortization Banner (when investment > 0)
        if (state.amortization.investedAmountBrl > 0.0) {
            item {
                AmortizationProgressBanner(amortization = state.amortization)
            }
        }

        // 6. Optional Technical Details, Individual Bills, Audit & Charts (collapsed by default for simplicity)
        item {
            TechnicalDetailsToggleCard(
                expanded = showTechnicalDetails,
                alertCount = selected.alerts.size,
                onToggle = { showTechnicalDetails = !showTechnicalDetails }
            )
        }

        item {
            AnimatedVisibility(
                visible = showTechnicalDetails,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Technical KPIs (Credit Balance + Avg Net Tariff / Fio B)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val exp = selected.energyFlow.creditExpirationMonth
                        KpiTile(
                            title = "Saldo de Créditos",
                            value = Formatters.kwh(selected.totalBalanceKwh),
                            subtitle = if (exp.isNotBlank()) "Expira em $exp" else "Residual: ${Formatters.kwhPlain(selected.totalResidualBilledKwh)}",
                            icon = Icons.Rounded.ElectricBolt,
                            accentColor = SolarTheme.colors.solarAmber,
                            accentContainer = SolarTheme.colors.solarAmberContainer,
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            title = "kWh Líquido Médio",
                            value = Formatters.tariffPerKwh(selected.avgNetTariffPerKwh),
                            subtitle = "Fio B: ${Formatters.tariffPerKwh(selected.avgFioBPerKwh)}",
                            icon = Icons.Rounded.Percent,
                            accentColor = SolarTheme.colors.fioBCoral,
                            accentContainer = SolarTheme.colors.fioBCoralContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Automatic Audit Alerts & Note
                    if (selected.alerts.isNotEmpty() || selected.cycle.auditNote.isNotBlank()) {
                        SectionHeader(
                            title = "Auditoria do Mês",
                            subtitle = "Verificações automáticas de balanço, tarifas e faturas"
                        )
                        selected.alerts.forEach { alert ->
                            AuditAlertBanner(alert = alert)
                        }
                        if (selected.cycle.auditNote.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Nota de auditoria (${selected.cycle.referenceMonth})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = selected.cycle.auditNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // 3 Consumer Units Detailed Cards
                    SectionHeader(
                        title = "Contas Individuais (3 UCs)",
                        subtitle = "Toque em qualquer conta para ver tarifas e Informações Importantes"
                    )
                    val cgUnit = state.workspace.unitFor(UnitKey.CHA_GRANDE)
                    val cgBill = selected.cycle.billFor(UnitKey.CHA_GRANDE)
                    UnitSummaryCard(
                        unitTitle = cgUnit.displayName,
                        ownerSubtitle = "Geradora · Abat. manutenção 50/50 · UC ${cgUnit.ucFormatted}",
                        quotaPercent = selected.effectiveQuotaPercent(UnitKey.CHA_GRANDE, state.workspace),
                        metrics = selected.chaGrande,
                        provisioned = cgBill?.provisioned == true,
                        balanceKwh = selected.energyFlow.siteReserveBalanceKwh,
                        expirationMonth = selected.energyFlow.creditExpirationMonth,
                        isGenerator = true,
                        onClick = { onOpenUnitDetail(selected) }
                    )

                    val caUnit = state.workspace.unitFor(UnitKey.CASA_AMARELA)
                    val caBill = selected.cycle.billFor(UnitKey.CASA_AMARELA)
                    UnitSummaryCard(
                        unitTitle = caUnit.displayName,
                        ownerSubtitle = "${state.workspace.partnerCiroName} (Investidor) · Casa · UC ${caUnit.ucFormatted}",
                        quotaPercent = selected.effectiveQuotaPercent(UnitKey.CASA_AMARELA, state.workspace),
                        metrics = selected.casaAmarela,
                        provisioned = caBill?.provisioned == true,
                        balanceKwh = selected.investor1.homeBalanceNextKwh,
                        expirationMonth = caBill?.creditExpirationMonth.orEmpty(),
                        onClick = { onOpenUnitDetail(selected) }
                    )

                    val bvUnit = state.workspace.unitFor(UnitKey.BOA_VIAGEM)
                    val bvBill = selected.cycle.billFor(UnitKey.BOA_VIAGEM)
                    UnitSummaryCard(
                        unitTitle = bvUnit.displayName,
                        ownerSubtitle = "${state.workspace.partnerJoaoName} (Investidor) · Casa · UC ${bvUnit.ucFormatted}",
                        quotaPercent = selected.effectiveQuotaPercent(UnitKey.BOA_VIAGEM, state.workspace),
                        metrics = selected.boaViagem,
                        provisioned = bvBill?.provisioned == true,
                        balanceKwh = selected.investor2.homeBalanceNextKwh,
                        expirationMonth = bvBill?.creditExpirationMonth.orEmpty(),
                        onClick = { onOpenUnitDetail(selected) }
                    )

                    // Analytics Charts
                    SectionHeader(
                        title = "Gráficos & Evolução",
                        subtitle = "Histórico mensal de geração, Fio B e amortização"
                    )
                    GenerationVsConsumptionChart(
                        summariesDesc = summaries,
                        cgLabel = cgUnit.displayName,
                        bvLabel = bvUnit.displayName,
                        caLabel = caUnit.displayName
                    )
                    NetSavingsVsFioBChart(summariesDesc = summaries)
                    TariffEvolutionChart(summariesDesc = summaries)
                    if (state.amortization.investedAmountBrl > 0.0) {
                        AmortizationChart(amortization = state.amortization)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun AmortizationProgressBanner(amortization: AmortizationSummary) {
    SolarCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Retorno do Investimento (${amortization.scope.shortLabel})", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = Formatters.percent(amortization.percentAmortized),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = SolarTheme.colors.economyEmerald,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (amortization.percentAmortized / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = SolarTheme.colors.economyEmerald,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "Amortizado: ${Formatters.brl(amortization.totalAmortizedBrl)}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Restante: ${Formatters.brl(amortization.remainingDebtBrl)}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
