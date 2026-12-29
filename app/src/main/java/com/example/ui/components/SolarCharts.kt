package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AmortizationSummary
import com.example.domain.CycleSummary
import com.example.domain.Formatters
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular

/**
 * 1. Grouped bars: Geração Injetada vs. Consumo por UC
 */
@Composable
fun GenerationVsConsumptionChart(
    summariesDesc: List<CycleSummary>,
    modifier: Modifier = Modifier,
    cgLabel: String = "Geradora",
    bvLabel: String = "Beneficiária 1",
    caLabel: String = "Beneficiária 2"
) {
    val data = summariesDesc.sortedBy { it.cycle.sortKey }.takeLast(6)
    val injectedColor = SolarTheme.colors.solarAmber
    val cgColor = MaterialTheme.colorScheme.primary
    val bvColor = SolarTheme.colors.economyEmerald
    val caColor = SolarTheme.colors.infoBlue
    val gridColor = SolarTheme.colors.chartGrid

    SolarCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Geração Injetada vs. Consumo por UC",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Comparativo mensal em kWh (até 6 últimos ciclos)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            ChartLegend(
                items = listOf(
                    "Injetado" to injectedColor,
                    cgLabel.take(14) to cgColor,
                    bvLabel.take(14) to bvColor,
                    caLabel.take(14) to caColor
                )
            )
            Spacer(Modifier.height(12.dp))

            val maxVal = data.maxOfOrNull { s ->
                maxOf(
                    s.totalInjectedKwh,
                    s.chaGrande.networkConsumptionKwh,
                    s.boaViagem.networkConsumptionKwh,
                    s.casaAmarela.networkConsumptionKwh
                )
            }?.coerceAtLeast(100.0) ?: 100.0

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                val steps = 4
                for (i in 0..steps) {
                    val y = size.height * (1f - i.toFloat() / steps)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                val groupWidth = size.width / data.size.coerceAtLeast(1)
                val barCount = 4
                val barGap = 4.dp.toPx()
                val innerWidth = (groupWidth * 0.72f).coerceAtMost(140.dp.toPx())
                val barWidth = ((innerWidth - barGap * (barCount - 1)) / barCount).coerceAtLeast(6.dp.toPx())

                data.forEachIndexed { idx, s ->
                    val startX = idx * groupWidth + (groupWidth - (barWidth * barCount + barGap * (barCount - 1))) / 2f
                    val values = listOf(
                        s.totalInjectedKwh to injectedColor,
                        s.chaGrande.networkConsumptionKwh to cgColor,
                        s.boaViagem.networkConsumptionKwh to bvColor,
                        s.casaAmarela.networkConsumptionKwh to caColor
                    )
                    values.forEachIndexed { bIdx, (v, c) ->
                        val h = ((v / maxVal).toFloat() * (size.height - 8.dp.toPx())).coerceAtLeast(2f)
                        val x = startX + bIdx * (barWidth + barGap)
                        drawRoundRect(
                            color = c,
                            topLeft = Offset(x, size.height - h),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                data.forEach { s ->
                    Text(
                        text = s.cycle.referenceMonth,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            data.lastOrNull()?.let { latest ->
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Injetado: ${Formatters.kwhPlain(latest.totalInjectedKwh)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = injectedColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Consumo 3 UCs: ${Formatters.kwh(latest.totalNetworkConsumptionKwh)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * 2. Stacked bars: Economia Líquida vs. Custo Fio B
 */
@Composable
fun NetSavingsVsFioBChart(
    summariesDesc: List<CycleSummary>,
    modifier: Modifier = Modifier
) {
    val data = summariesDesc.sortedBy { it.cycle.sortKey }.takeLast(6)
    val netColor = SolarTheme.colors.economyEmerald
    val fioBColor = SolarTheme.colors.fioBCoral
    val gridColor = SolarTheme.colors.chartGrid

    SolarCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Economia Líquida vs. Custo Fio B",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Composição da economia bruta mensal (R$)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            ChartLegend(
                items = listOf(
                    "Economia Líquida" to netColor,
                    "Fio B (TUSD GDII)" to fioBColor
                )
            )
            Spacer(Modifier.height(12.dp))

            val maxGross = data.maxOfOrNull { it.totalGrossSavingsBrl }?.coerceAtLeast(100.0) ?: 100.0
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                for (i in 0..3) {
                    val y = size.height * (1f - i / 3f)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                val groupWidth = size.width / data.size.coerceAtLeast(1)
                val barWidth = (groupWidth * 0.42f).coerceIn(18.dp.toPx(), 54.dp.toPx())
                val chartH = size.height - 8.dp.toPx()

                data.forEachIndexed { idx, s ->
                    val x = idx * groupWidth + (groupWidth - barWidth) / 2f
                    val netH = ((s.totalNetSavingsBrl / maxGross).toFloat() * chartH).coerceAtLeast(2f)
                    val fioBH = ((s.totalFioBBrl / maxGross).toFloat() * chartH).coerceAtLeast(2f)
                    // Bottom: Net savings
                    drawRoundRect(
                        color = netColor,
                        topLeft = Offset(x, size.height - netH),
                        size = Size(barWidth, netH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    // Top: Fio B
                    drawRoundRect(
                        color = fioBColor,
                        topLeft = Offset(x, (size.height - netH - fioBH - 2.dp.toPx()).coerceAtLeast(0f)),
                        size = Size(barWidth, fioBH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                data.forEach { s ->
                    Text(
                        text = s.cycle.referenceMonth,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            data.lastOrNull()?.let { latest ->
                Spacer(Modifier.height(10.dp))
                val fioBPct = if (latest.totalGrossSavingsBrl > 0) (latest.totalFioBBrl / latest.totalGrossSavingsBrl) * 100.0 else 0.0
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Líquida: ${Formatters.brl(latest.totalNetSavingsBrl)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = netColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Fio B: ${Formatters.brl(latest.totalFioBBrl)} (${Formatters.percent(fioBPct)})",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = fioBColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * 3. Evolution of net kWh value vs effective Fio B (R$/kWh) — Lei 14.300 tracker
 */
@Composable
fun TariffEvolutionChart(
    summariesDesc: List<CycleSummary>,
    modifier: Modifier = Modifier
) {
    val data = summariesDesc.sortedBy { it.cycle.sortKey }.takeLast(8)
    val netTariffColor = MaterialTheme.colorScheme.primary
    val fioBTariffColor = SolarTheme.colors.fioBCoral
    val gridColor = SolarTheme.colors.chartGrid

    SolarCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Valor Líquido do kWh vs. Fio B (R$/kWh)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Acompanhamento do escalonamento anual da Lei 14.300",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            ChartLegend(
                items = listOf(
                    "kWh Líquido" to netTariffColor,
                    "Fio B efetivo" to fioBTariffColor
                )
            )
            Spacer(Modifier.height(12.dp))

            val maxTariff = data.maxOfOrNull { maxOf(it.avgNetTariffPerKwh, it.avgFioBPerKwh) }
                ?.coerceAtLeast(0.5) ?: 1.2
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                for (i in 0..3) {
                    val y = size.height * (1f - i / 3f)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                val count = data.size.coerceAtLeast(1)
                fun xAt(i: Int): Float = if (count == 1) size.width / 2f else (i.toFloat() / (count - 1)) * (size.width - 24.dp.toPx()) + 12.dp.toPx()
                fun yAt(v: Double): Float = size.height - ((v / (maxTariff * 1.15)).toFloat() * (size.height - 12.dp.toPx())) - 6.dp.toPx()

                if (data.size >= 2) {
                    val netPath = Path()
                    val fioPath = Path()
                    data.forEachIndexed { idx, s ->
                        val x = xAt(idx)
                        if (idx == 0) {
                            netPath.moveTo(x, yAt(s.avgNetTariffPerKwh))
                            fioPath.moveTo(x, yAt(s.avgFioBPerKwh))
                        } else {
                            netPath.lineTo(x, yAt(s.avgNetTariffPerKwh))
                            fioPath.lineTo(x, yAt(s.avgFioBPerKwh))
                        }
                    }
                    drawPath(netPath, netTariffColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(fioPath, fioBTariffColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                data.forEachIndexed { idx, s ->
                    val x = xAt(idx)
                    drawCircle(netTariffColor, radius = 5.dp.toPx(), center = Offset(x, yAt(s.avgNetTariffPerKwh)))
                    drawCircle(fioBTariffColor, radius = 5.dp.toPx(), center = Offset(x, yAt(s.avgFioBPerKwh)))
                }
            }
            data.lastOrNull()?.let { latest ->
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "kWh líquido: ${Formatters.tariffPerKwh(latest.avgNetTariffPerKwh)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = netTariffColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Fio B: ${Formatters.tariffPerKwh(latest.avgFioBPerKwh)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = fioBTariffColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * 4. Cumulative investment amortization chart (shown only when investedAmountBrl > 0)
 */
@Composable
fun AmortizationChart(
    amortization: AmortizationSummary,
    modifier: Modifier = Modifier
) {
    val lineColor = SolarTheme.colors.economyEmerald
    val targetColor = SolarTheme.colors.solarAmber
    val gridColor = SolarTheme.colors.chartGrid

    SolarCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Amortização Acumulada do Investimento",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Base: ${amortization.scope.shortLabel} · Meta ${Formatters.brl(amortization.investedAmountBrl)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            val series = amortization.monthlySeries
            val maxVal = maxOf(amortization.investedAmountBrl, series.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                for (i in 0..3) {
                    val y = size.height * (1f - i / 3f)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                val targetY = size.height - ((amortization.investedAmountBrl / maxVal).toFloat() * (size.height - 10.dp.toPx())) - 4.dp.toPx()
                drawLine(targetColor, Offset(0f, targetY), Offset(size.width, targetY), strokeWidth = 2.dp.toPx())

                val count = series.size.coerceAtLeast(1)
                fun xAt(i: Int): Float = if (count == 1) size.width / 2f else (i.toFloat() / (count - 1)) * (size.width - 20.dp.toPx()) + 10.dp.toPx()
                fun yAt(v: Double): Float = size.height - ((v / maxVal).toFloat() * (size.height - 10.dp.toPx())) - 4.dp.toPx()

                if (series.size >= 2) {
                    val path = Path()
                    series.forEachIndexed { idx, (_, valBrl) ->
                        if (idx == 0) path.moveTo(xAt(idx), yAt(valBrl))
                        else path.lineTo(xAt(idx), yAt(valBrl))
                    }
                    drawPath(path, lineColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
                series.forEachIndexed { idx, (_, valBrl) ->
                    drawCircle(lineColor, radius = 5.dp.toPx(), center = Offset(xAt(idx), yAt(valBrl)))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "Amortizado: ${Formatters.brl(amortization.totalAmortizedBrl)} (${Formatters.percent(amortization.percentAmortized)})",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = lineColor,
                    fontWeight = FontWeight.SemiBold
                )
                val paybackText = amortization.estimatedMonthsRemaining?.let { "~$it meses restantes" } ?: "Quitado"
                Text(
                    text = paybackText,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChartLegend(items: List<Pair<String, Color>>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (label, color) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
