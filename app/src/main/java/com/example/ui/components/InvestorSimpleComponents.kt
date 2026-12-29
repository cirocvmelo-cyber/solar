package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CycleSummary
import com.example.domain.EnergyFlowSummary
import com.example.domain.Formatters
import com.example.domain.InvestorBenefitSummary
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular
import kotlin.math.abs

@Composable
fun SimpleHeroOverviewCard(
    summary: CycleSummary,
    cumulativeInjectedKwh: Double,
    cumulativeNetSavingsBrl: Double,
    onTogglePaid: () -> Unit,
    onGoToWhatsApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(SolarTheme.colors.heroStart, SolarTheme.colors.heroEnd)
                )
            )
            .padding(20.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Economia Total do Mês",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.88f)
                )
                Surface(
                    color = if (summary.cycle.transferPaid) SolarTheme.colors.economyEmerald else SolarTheme.colors.solarAmber,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (summary.cycle.transferPaid) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (summary.cycle.transferPaid) "Manutenção Acertada" else "Acerto Pendente",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = Formatters.brl(summary.totalNetSavingsBrl),
                style = MaterialTheme.typography.displaySmall.tabular(),
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Já descontado o Fio B · ${Formatters.kwh(summary.totalInjectedKwh)} injetados neste mês",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = Color.White.copy(alpha = 0.84f)
            )

            Spacer(Modifier.height(14.dp))
            Surface(
                color = Color.White.copy(alpha = 0.13f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Acumulado Gerado",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.74f)
                        )
                        Text(
                            text = Formatters.kwh(cumulativeInjectedKwh),
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Economia Acumulada",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.74f)
                        )
                        Text(
                            text = Formatters.brl(cumulativeNetSavingsBrl),
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onTogglePaid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.18f),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dashboard_toggle_paid_button")
                ) {
                    Text(
                        text = if (summary.cycle.transferPaid) "Reabrir acerto" else "Confirmar acerto",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Button(
                    onClick = onGoToWhatsApp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SolarTheme.colors.solarAmber,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dashboard_whatsapp_button")
                ) {
                    Text("Resumo WhatsApp", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun InvestorBenefitCard(
    investor: InvestorBenefitSummary,
    accentColor: Color,
    accentContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("investor_benefit_card_${investor.homeUnitKey.name.lowercase()}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, SolarTheme.colors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = investor.partnerName.firstOrNull()?.uppercase() ?: "I",
                            style = MaterialTheme.typography.titleMedium,
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = investor.partnerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${investor.homeUnitName} · ${Formatters.percent(investor.homeQuotaPercent)} + ½ Sítio",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Ganho no mês",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.brl(investor.totalRealBenefitBrl),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        color = SolarTheme.colors.economyEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (investor.provisioned) {
                SmallPill(
                    label = "Estimativa parcial (aguardando fatura)",
                    background = SolarTheme.colors.solarAmberContainer,
                    foreground = SolarTheme.colors.solarAmber,
                    icon = Icons.Rounded.Schedule
                )
            }

            // 1. Direct Home Savings
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Na sua casa",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "+${Formatters.brl(investor.homeNetSavingsBrl)}",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = SolarTheme.colors.economyEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Consumiu ${Formatters.kwhPlain(investor.homeConsumptionKwh)} kWh · Solar abateu ${Formatters.kwh(investor.homeCompensatedKwh)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Excedente do mês: ${Formatters.kwhPlain(investor.homeSceeSurplusKwh)} kWh · Créditos ant.: ${Formatters.kwhPlain(investor.homeCreditsUsedKwh)} kWh · Saldo: ${Formatters.kwh(investor.homeBalanceNextKwh)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Sítio Maintenance Abatement
            Surface(
                color = SolarTheme.colors.infoBlueContainer.copy(alpha = 0.42f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = SolarTheme.colors.infoBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Abate nas despesas do sítio",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "+${Formatters.brl(investor.siteAbatementBrl)}",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = SolarTheme.colors.infoBlue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Metade da economia dos ${Formatters.kwh(investor.siteUsedKwhTotal)} que o sítio usou da usina",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (investor.netMaintenanceQuotaBrl != null && investor.siteMaintenanceFullQuotaBrl > 0.0) {
                        Text(
                            text = "Cota manutenção: ${Formatters.brl(investor.siteMaintenanceFullQuotaBrl)} → Paga ${Formatters.brl(investor.netMaintenanceQuotaBrl)}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = SolarTheme.colors.infoBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EnergyFlowCard(
    flow: EnergyFlowSummary,
    investor1: InvestorBenefitSummary,
    investor2: InvestorBenefitSummary,
    modifier: Modifier = Modifier
) {
    SolarCard(modifier = modifier.testTag("energy_flow_card")) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Para onde foi a energia do mês?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Passo a passo simples da usina até as contas",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                SmallPill(
                    label = if (flow.fromMicrogenReport) "Relatório PDF" else "Faturas",
                    background = MaterialTheme.colorScheme.primaryContainer,
                    foreground = MaterialTheme.colorScheme.primary
                )
            }

            // STEP 1: Generation
            FlowStepBox(
                stepNumber = "1",
                stepColor = SolarTheme.colors.solarAmber,
                stepContainer = SolarTheme.colors.solarAmberContainer,
                title = "A usina injetou na rede",
                highlightValue = Formatters.kwh(flow.injectedKwh)
            ) {
                Text(
                    text = "Saldo que veio do mês anterior: ${Formatters.kwh(flow.previousMonthBalanceKwh)} · Total disponível: ${Formatters.kwh(flow.availableTotalKwh)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // STEP 2: Sítio local immediate consumption
            FlowStepBox(
                stepNumber = "2",
                stepColor = SolarTheme.colors.infoBlue,
                stepContainer = SolarTheme.colors.infoBlueContainer,
                title = "Primeiro abateu o Sítio (${flow.siteUnitName})",
                highlightValue = "-${Formatters.kwh(flow.siteUsedKwh)}"
            ) {
                Text(
                    text = "Sítio consumiu ${Formatters.kwh(flow.siteConsumptionKwh)} da rede e usou ${Formatters.kwh(flow.siteUsedKwh)} da usina (antes de dividir as cotas).",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = SolarTheme.colors.economyEmeraldContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Economia no sítio: ${Formatters.brl(flow.siteNetSavingsBrl)} → cada sócio abate ${Formatters.brl(flow.siteAbatementPerInvestorBrl)} das despesas do sítio.",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = SolarTheme.colors.economyEmerald,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
                Text(
                    text = "Sobrou ${Formatters.kwh(flow.surplusForSplitKwh)} de excedente para dividir entre as 3 unidades.",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
            }

            // STEP 3: Surplus Split 45% / 45% / 10%
            FlowStepBox(
                stepNumber = "3",
                stepColor = SolarTheme.colors.economyEmerald,
                stepContainer = SolarTheme.colors.economyEmeraldContainer,
                title = "Divisão do excedente (${Formatters.kwh(flow.surplusForSplitKwh)})",
                highlightValue = null
            ) {
                val totalPct = (investor1.homeQuotaPercent + investor2.homeQuotaPercent + flow.siteReservePercent).coerceAtLeast(1.0)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight((investor1.homeQuotaPercent / totalPct).toFloat().coerceAtLeast(0.05f))
                            .height(10.dp)
                            .background(SolarTheme.colors.infoBlue)
                    )
                    Box(
                        modifier = Modifier
                            .weight((investor2.homeQuotaPercent / totalPct).toFloat().coerceAtLeast(0.05f))
                            .height(10.dp)
                            .background(SolarTheme.colors.economyEmerald)
                    )
                    Box(
                        modifier = Modifier
                            .weight((flow.siteReservePercent / totalPct).toFloat().coerceAtLeast(0.05f))
                            .height(10.dp)
                            .background(SolarTheme.colors.solarAmber)
                    )
                }

                Spacer(Modifier.height(2.dp))

                FlowShareRow(
                    dotColor = SolarTheme.colors.infoBlue,
                    pillContainer = SolarTheme.colors.infoBlueContainer,
                    title = "${investor1.partnerName} · ${investor1.homeUnitName}",
                    pillText = Formatters.percent(investor1.homeQuotaPercent),
                    detail = "Consumiu ${Formatters.kwhPlain(investor1.homeConsumptionKwh)} kWh · Abateu ${Formatters.kwh(investor1.homeCompensatedKwh)} (excedente ${Formatters.kwhPlain(investor1.homeSceeSurplusKwh)} · créditos ant. ${Formatters.kwhPlain(investor1.homeCreditsUsedKwh)}) · Saldo: ${Formatters.kwh(investor1.homeBalanceNextKwh)}"
                )

                HorizontalDivider(color = SolarTheme.colors.cardBorder.copy(alpha = 0.6f))

                FlowShareRow(
                    dotColor = SolarTheme.colors.economyEmerald,
                    pillContainer = SolarTheme.colors.economyEmeraldContainer,
                    title = "${investor2.partnerName} · ${investor2.homeUnitName}",
                    pillText = Formatters.percent(investor2.homeQuotaPercent),
                    detail = "Consumiu ${Formatters.kwhPlain(investor2.homeConsumptionKwh)} kWh · Abateu ${Formatters.kwh(investor2.homeCompensatedKwh)} (excedente ${Formatters.kwhPlain(investor2.homeSceeSurplusKwh)} · créditos ant. ${Formatters.kwhPlain(investor2.homeCreditsUsedKwh)}) · Saldo: ${Formatters.kwh(investor2.homeBalanceNextKwh)}"
                )

                HorizontalDivider(color = SolarTheme.colors.cardBorder.copy(alpha = 0.6f))

                val expirationText = if (flow.creditExpirationMonth.isNotBlank()) {
                    " · Expira em ${flow.creditExpirationMonth}"
                } else {
                    ""
                }
                FlowShareRow(
                    dotColor = SolarTheme.colors.solarAmber,
                    pillContainer = SolarTheme.colors.solarAmberContainer,
                    title = "Reserva no ${flow.siteUnitName}",
                    pillText = "Reserva ${Formatters.percent(flow.siteReservePercent)}",
                    detail = "Guardado para próximos meses: ${Formatters.kwh(flow.siteReserveBalanceKwh)}$expirationText"
                )
            }

            // Helpful plain explanation for generator DANFE printed surplus vs post-rateio reserve
            if (flow.generatorPrintedSurplusKwh > 0.0 &&
                abs(flow.generatorPrintedSurplusKwh - flow.siteReserveBalanceKwh) > 2.0
            ) {
                Surface(
                    color = SolarTheme.colors.infoBlueContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = SolarTheme.colors.infoBlue,
                            modifier = Modifier.padding(top = 1.dp).size(16.dp)
                        )
                        Text(
                            text = "Por que a conta do sítio mostra ${Formatters.kwh(flow.generatorPrintedSurplusKwh)}? É o excedente total antes de mandar ${Formatters.percent(investor1.homeQuotaPercent)} + ${Formatters.percent(investor2.homeQuotaPercent)} para as casas. Depois da divisão, ficam ${Formatters.kwh(flow.siteReserveBalanceKwh)} guardados na reserva do sítio.",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowStepBox(
    stepNumber: String,
    stepColor: Color,
    stepContainer: Color,
    title: String,
    highlightValue: String?,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(stepContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stepNumber,
                            style = MaterialTheme.typography.labelMedium,
                            color = stepColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!highlightValue.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = highlightValue,
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        color = stepColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun FlowShareRow(
    dotColor: Color,
    pillContainer: Color,
    title: String,
    pillText: String,
    detail: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            SmallPill(
                label = pillText,
                background = pillContainer,
                foreground = dotColor
            )
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun TechnicalDetailsToggleCard(
    expanded: Boolean,
    alertCount: Int,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onToggle,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("toggle_technical_details_button"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, SolarTheme.colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (expanded) "Ocultar detalhes técnicos" else "Ver detalhes técnicos e gráficos",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!expanded && alertCount > 0) {
                            SmallPill(
                                label = "$alertCount avisos",
                                background = SolarTheme.colors.solarAmberContainer,
                                foreground = SolarTheme.colors.solarAmber
                            )
                        }
                    }
                    Text(
                        text = "Tarifas, Fio B, auditoria das 3 contas e evolução mensal",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Recolher detalhes técnicos" else "Expandir detalhes técnicos",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
