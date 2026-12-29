package com.example.domain

import com.example.data.model.CycleStatus
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitKey
import kotlin.math.abs

object WhatsAppMessageBuilder {

    fun buildClosingMessage(
        summary: CycleSummary,
        workspace: SolarWorkspace,
        amortization: AmortizationSummary
    ): String {
        val cycle = summary.cycle
        val inv1 = summary.investor1
        val inv2 = summary.investor2
        val flow = summary.energyFlow
        val cgUnit = workspace.unitFor(UnitKey.CHA_GRANDE)
        val statusLabel = if (cycle.statusEnum() == CycleStatus.FECHADO) "DEFINITIVO" else "PARCIAL"
        val diffBvCa = abs(summary.casaAmarela.netSavingsBrl - summary.boaViagem.netSavingsBrl)
        val paidTag = if (cycle.transferPaid) "✅ MANUTENÇÃO ACERTADA" else "⏳ ACERTO PENDENTE"

        return buildString {
            appendLine("☀️ *Resumo Solar — ${cycle.referenceMonth}* ($statusLabel)")
            appendLine("_SolarControl · Rateio Simplificado (GDII / Lei 14.300)_")
            appendLine()

            appendLine("*1. Ganho Real no Mês (por Investidor)*")
            appendLine("• *Economia Líquida Total: ${Formatters.brl(summary.totalNetSavingsBrl)}*")
            appendLine("• 👤 *${inv1.partnerName}: ${Formatters.brl(inv1.totalRealBenefitBrl)}* (Casa ${Formatters.brl(inv1.homeNetSavingsBrl)} + ½ Sítio ${Formatters.brl(inv1.siteAbatementBrl)})")
            appendLine("• 👤 *${inv2.partnerName}: ${Formatters.brl(inv2.totalRealBenefitBrl)}* (Casa ${Formatters.brl(inv2.homeNetSavingsBrl)} + ½ Sítio ${Formatters.brl(inv2.siteAbatementBrl)})")
            appendLine("• *Abatimento nas despesas do sítio:* ${Formatters.brl(summary.siteDiscountPerPartnerBrl)} para cada [$paidTag]")
            if (workspace.siteMaintenanceQuotaBrl > 0.0 && summary.netMaintenanceQuotaBrl != null) {
                appendLine("• Manutenção cheia: ${Formatters.brl(workspace.siteMaintenanceQuotaBrl)} → *Cada um paga: ${Formatters.brl(summary.netMaintenanceQuotaBrl)}*")
            }
            appendLine()

            appendLine("*2. Para onde foi a energia (${cgUnit.displayName})*")
            appendLine("• Usina injetou no mês: *${Formatters.kwh(flow.injectedKwh)}* (saldo mês ant.: ${Formatters.kwh(flow.previousMonthBalanceKwh)})")
            appendLine("• Abatido direto no Sítio: *${Formatters.kwh(flow.siteUsedKwh)}* de ${Formatters.kwh(flow.siteConsumptionKwh)} consumidos → economia de *${Formatters.brl(flow.siteNetSavingsBrl)}* (${Formatters.brl(flow.siteAbatementPerInvestorBrl)} cada no rateio do sítio)")
            appendLine("• Excedente dividido (${Formatters.percent(inv1.homeQuotaPercent)} / ${Formatters.percent(inv2.homeQuotaPercent)} / ${Formatters.percent(flow.siteReservePercent)} reserva): *${Formatters.kwh(flow.surplusForSplitKwh)}*")
            val exp = flow.creditExpirationMonth.takeIf { it.isNotBlank() }?.let { " · expira $it" } ?: ""
            appendLine("• Reserva guardada no Sítio (${Formatters.percent(flow.siteReservePercent)}): *${Formatters.kwh(flow.siteReserveBalanceKwh)}*$exp")
            if (flow.generatorPrintedSurplusKwh > 0.0 && abs(flow.generatorPrintedSurplusKwh - flow.siteReserveBalanceKwh) > 2.0) {
                appendLine("  _(Na conta do sítio aparece ${Formatters.kwh(flow.generatorPrintedSurplusKwh)} porque é a sobra antes de enviar ${Formatters.percent(inv1.homeQuotaPercent)}+${Formatters.percent(inv2.homeQuotaPercent)} para as casas)_")
            }
            appendLine()

            appendLine("*3. Detalhe de Cada Casa*")
            listOf(inv1, inv2).forEach { inv ->
                val prov = if (inv.provisioned) " _(estimativa parcial)_" else ""
                appendLine("🏠 *${inv.homeUnitName} — ${inv.partnerName} (${Formatters.percent(inv.homeQuotaPercent)})*$prov")
                appendLine("• Consumiu ${Formatters.kwh(inv.homeConsumptionKwh)} | Solar abateu ${Formatters.kwh(inv.homeCompensatedKwh)} (excedente ${Formatters.kwhPlain(inv.homeSceeSurplusKwh)} + créditos ant. ${Formatters.kwhPlain(inv.homeCreditsUsedKwh)})")
                appendLine("• Residual faturado: ${Formatters.kwh(inv.homeResidualKwh)} | Saldo p/ próx. ciclo: ${Formatters.kwh(inv.homeBalanceNextKwh)}")
                appendLine("• Bruta ${Formatters.brl(inv.homeGrossSavingsBrl)} − Fio B ${Formatters.brl(inv.homeFioBBrl)} = *Líquida ${Formatters.brl(inv.homeNetSavingsBrl)}*")
            }

            if (diffBvCa >= 0.05) {
                appendLine()
                val reason = if (cycle.auditNote.isNotBlank()) {
                    cycle.auditNote
                } else {
                    "Diferença de ${Formatters.brl(diffBvCa)} entre as casas é normal porque cada conta fecha em dia diferente e depende das tarifas e saldos disponíveis."
                }
                appendLine("ℹ️ _Obs.: ${reason}_")
            }

            if (amortization.investedAmountBrl > 0.0) {
                appendLine()
                appendLine("*4. Retorno do Investimento*")
                appendLine("• Acumulado recuperado: ${Formatters.brl(amortization.totalAmortizedBrl)} (${Formatters.percent(amortization.percentAmortized)})")
                appendLine("• *Falta para pagar o investimento: ${Formatters.brl(amortization.remainingDebtBrl)}*")
            }
        }.trimEnd()
    }
}
