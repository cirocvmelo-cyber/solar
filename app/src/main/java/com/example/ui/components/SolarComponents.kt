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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConsumerUnit
import com.example.data.model.CycleStatus
import com.example.data.model.UnitKey
import com.example.domain.AuditAlert
import com.example.domain.AuditSeverity
import com.example.domain.BillMetrics
import com.example.domain.Formatters
import com.example.domain.MicrogenSplitSummary
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular

@Composable
fun SolarCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, SolarTheme.colors.cardBorder)
    ) {
        content()
    }
}

@Composable
fun KpiTile(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color,
    accentContainer: Color,
    modifier: Modifier = Modifier
) {
    SolarCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusBadge(
    status: CycleStatus,
    modifier: Modifier = Modifier
) {
    val isClosed = status == CycleStatus.FECHADO
    val bg = if (isClosed) SolarTheme.colors.economyEmeraldContainer else SolarTheme.colors.solarAmberContainer
    val fg = if (isClosed) SolarTheme.colors.economyEmerald else SolarTheme.colors.solarAmber
    val icon = if (isClosed) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun MonthSelectorBar(
    referenceMonth: String,
    status: CycleStatus,
    canGoOlder: Boolean,
    canGoNewer: Boolean,
    onOlder: () -> Unit,
    onNewer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, SolarTheme.colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onOlder,
                enabled = canGoOlder,
                modifier = Modifier.testTag("month_prev_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = stringResource(R.string.cd_previous_month)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = Formatters.monthNamePtBr(referenceMonth),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                StatusBadge(status = status)
            }
            IconButton(
                onClick = onNewer,
                enabled = canGoNewer,
                modifier = Modifier.testTag("month_next_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = stringResource(R.string.cd_next_month)
                )
            }
        }
    }
}

@Composable
fun AuditAlertBanner(
    alert: AuditAlert,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (alert.severity) {
        AuditSeverity.ERROR -> Triple(
            SolarTheme.colors.fioBCoralContainer,
            SolarTheme.colors.fioBCoral,
            Icons.Rounded.ErrorOutline
        )
        AuditSeverity.WARNING -> Triple(
            SolarTheme.colors.solarAmberContainer,
            SolarTheme.colors.solarAmber,
            Icons.Rounded.WarningAmber
        )
        AuditSeverity.INFO -> Triple(
            SolarTheme.colors.infoBlueContainer,
            SolarTheme.colors.infoBlue,
            Icons.Rounded.Info
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = bg,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = fg
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun UnitSummaryCard(
    unitTitle: String,
    ownerSubtitle: String,
    quotaPercent: Double,
    metrics: BillMetrics,
    provisioned: Boolean,
    balanceKwh: Double,
    expirationMonth: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isGenerator: Boolean = false
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, SolarTheme.colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = unitTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isGenerator) {
                            "$ownerSubtitle · Abat. imediato + reserva ${Formatters.percent(quotaPercent)}"
                        } else {
                            "$ownerSubtitle · Cota ${Formatters.percent(quotaPercent)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.brl(metrics.netSavingsBrl),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = SolarTheme.colors.economyEmerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Economia líquida",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniMetric("Consumo Rede", Formatters.kwh(metrics.networkConsumptionKwh))
                MiniMetric("Compensado", Formatters.kwh(metrics.compensatedKwh))
                MiniMetric("Fio B", Formatters.brl(metrics.fioBBrl), valueColor = SolarTheme.colors.fioBCoral)
            }

            if (balanceKwh > 0.0) {
                Spacer(Modifier.height(8.dp))
                val balancePrefix = if (isGenerator) {
                    "Reserva ${Formatters.percent(quotaPercent)} acumulada (não usada no mês)"
                } else {
                    "Saldo p/ próximo ciclo"
                }
                Text(
                    text = "$balancePrefix: ${Formatters.kwh(balanceKwh)}" +
                        if (expirationMonth.isNotBlank()) " · expira $expirationMonth" else "",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (metrics.hasMeterSwap || metrics.hasPenaltyOrInterest || provisioned) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (provisioned) {
                        SmallPill("Provisionado", SolarTheme.colors.solarAmberContainer, SolarTheme.colors.solarAmber, Icons.Rounded.Schedule)
                    }
                    if (metrics.hasMeterSwap) {
                        SmallPill("Troca medidor", SolarTheme.colors.infoBlueContainer, SolarTheme.colors.infoBlue, Icons.Rounded.SwapHoriz)
                    }
                    if (metrics.hasPenaltyOrInterest) {
                        SmallPill("Multa/Juros", SolarTheme.colors.fioBCoralContainer, SolarTheme.colors.fioBCoral, Icons.Rounded.WarningAmber)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.tabular(),
            color = valueColor
        )
    }
}

@Composable
fun SmallPill(
    label: String,
    background: Color,
    foreground: Color,
    icon: ImageVector? = null
) {
    Surface(color = background, shape = RoundedCornerShape(999.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = foreground, modifier = Modifier.size(12.dp))
            } else {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(foreground))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = foreground,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun MicrogenRateioCard(
    split: MicrogenSplitSummary,
    units: List<ConsumerUnit>,
    modifier: Modifier = Modifier
) {
    fun unitFor(key: UnitKey): ConsumerUnit? = units.firstOrNull { it.keyEnum() == key }
    val segmentColors = mapOf(
        UnitKey.CHA_GRANDE to SolarTheme.colors.solarAmber,
        UnitKey.BOA_VIAGEM to SolarTheme.colors.economyEmerald,
        UnitKey.CASA_AMARELA to SolarTheme.colors.infoBlue
    )
    val segmentContainers = mapOf(
        UnitKey.CHA_GRANDE to SolarTheme.colors.solarAmberContainer,
        UnitKey.BOA_VIAGEM to SolarTheme.colors.economyEmeraldContainer,
        UnitKey.CASA_AMARELA to SolarTheme.colors.infoBlueContainer
    )
    val genPct = split.itemFor(UnitKey.CHA_GRANDE)?.quotaPercent ?: 10.0

    SolarCard(modifier = modifier.testTag("microgen_rateio_card")) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Compensação Local & Rateio",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "1º abate a geradora · 2º rateia o excedente entre as UCs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                SmallPill(
                    label = if (split.fromReport) "Relatório PDF" else "Cotas",
                    background = MaterialTheme.colorScheme.primaryContainer,
                    foreground = MaterialTheme.colorScheme.primary
                )
            }

            // Step 1: Immediate generator offset BEFORE surplus split
            if (split.injectedKwh > 0.0 || split.generatorLocalCompensatedKwh > 0.0) {
                Surface(
                    color = SolarTheme.colors.solarAmberContainer.copy(alpha = 0.42f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SolarTheme.colors.solarAmber.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiniMetric("Injetado na rede", Formatters.kwh(split.injectedKwh))
                            MiniMetric(
                                "Abatido imediato",
                                "-${Formatters.kwhPlain(split.generatorLocalCompensatedKwh)} kWh",
                                valueColor = SolarTheme.colors.solarAmber
                            )
                            MiniMetric(
                                "Excedente rateio",
                                Formatters.kwh(split.surplusForRateioKwh),
                                valueColor = SolarTheme.colors.economyEmerald
                            )
                        }
                        Text(
                            text = if (split.generatorReserveQuotaUsedKwh > 0.0) {
                                "O consumo da geradora superou a injeção do mês em ${Formatters.kwh(split.generatorReserveQuotaUsedKwh)}, utilizando parte da reserva acumulada."
                            } else {
                                "Consumo na geradora abatido de imediato (sem usar os ${Formatters.percent(genPct)} de reserva, além do consumo instantâneo durante o sol)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Step 2: Proportional segmented split bar of surplus (e.g. 10% Reserva | 45% | 45%)
            val totalWeight = split.items.sumOf { it.quotaPercent }.coerceAtLeast(1.0)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                split.items.forEach { item ->
                    val weight = (item.quotaPercent / totalWeight).toFloat().coerceAtLeast(0.04f)
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(10.dp)
                            .background(segmentColors[item.unitKey] ?: MaterialTheme.colorScheme.primary)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                split.items.forEach { item ->
                    val unit = unitFor(item.unitKey)
                    val color = segmentColors[item.unitKey] ?: MaterialTheme.colorScheme.primary
                    val container = segmentContainers[item.unitKey] ?: MaterialTheme.colorScheme.primaryContainer
                    val roleTag = if (item.isGenerator) "Geradora · Abat. imediato" else "Consumidora · Excedente"
                    val ucText = unit?.ucFormatted?.takeIf { !Formatters.isPlaceholderUc(it) }
                        ?.let { " · UC $it" }.orEmpty()
                    val pillText = if (item.isGenerator) {
                        "Reserva ${Formatters.percent(item.quotaPercent)}"
                    } else {
                        Formatters.percent(item.quotaPercent)
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Column {
                                        Text(
                                            text = unit?.displayName ?: item.unitKey.shortLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$roleTag$ucText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                SmallPill(
                                    label = pillText,
                                    background = container,
                                    foreground = color
                                )
                            }

                            if (split.surplusForRateioKwh > 0.0) {
                                val detailText = if (item.isGenerator) {
                                    "Abatido imediato: ${Formatters.kwhPlain(item.compensatedKwh)} kWh (sem usar os ${Formatters.percent(item.quotaPercent)}) · Reserva ${Formatters.percent(item.quotaPercent)}: +${Formatters.kwhPlain(item.expectedSurplusKwh)} kWh (saldo ${Formatters.kwhPlain(item.balanceKwh)} kWh)"
                                } else {
                                    "Cota ${Formatters.percent(item.quotaPercent)} do excedente: ${Formatters.kwhPlain(item.expectedSurplusKwh)} kWh · Recebido: ${Formatters.kwhPlain(item.actualReceivedKwh)} kWh"
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.matchesQuota) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = if (item.matchesQuota) SolarTheme.colors.economyEmerald else SolarTheme.colors.solarAmber,
                                        modifier = Modifier.padding(top = 2.dp).size(14.dp)
                                    )
                                    Text(
                                        text = detailText,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else if (item.isGenerator) {
                                Text(
                                    text = "Consumo abatido de imediato antes do rateio · ${Formatters.percent(item.quotaPercent)} do excedente vira reserva de crédito.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
