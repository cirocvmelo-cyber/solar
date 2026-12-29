package com.example.domain

import com.example.data.model.AmortizationScope
import com.example.data.model.MonthlyCycle
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import kotlin.math.abs

enum class AuditSeverity {
    INFO, WARNING, ERROR
}

data class AuditAlert(
    val title: String,
    val message: String,
    val severity: AuditSeverity
)

data class BillMetrics(
    val unitKey: UnitKey,
    val networkConsumptionKwh: Double,
    val metersCalculatedConsumptionKwh: Double,
    val compensatedKwh: Double,
    val residualBilledKwh: Double,
    val fullTariffWithTax: Double,
    val tusdGrossBrl: Double,
    val teGrossBrl: Double,
    val grossSavingsBrl: Double,
    val fioBBrl: Double,
    val fioBPerKwh: Double,
    val netSavingsBrl: Double,
    val netTariffPerKwh: Double,
    val nonSolarTotalBrl: Double,
    val hasMeterSwap: Boolean,
    val hasPenaltyOrInterest: Boolean,
    val meterVsConsumptionDiffKwh: Double
)

data class MicrogenSplitItem(
    val unitKey: UnitKey,
    val isGenerator: Boolean,
    val quotaPercent: Double,
    val expectedSurplusKwh: Double,
    val actualReceivedKwh: Double,
    val compensatedKwh: Double,
    val balanceKwh: Double,
    val matchesQuota: Boolean
)

data class MicrogenSplitSummary(
    val fromReport: Boolean,
    val injectedKwh: Double,
    val generatorLocalCompensatedKwh: Double,
    val surplusForRateioKwh: Double,
    val generatorReserveQuotaUsedKwh: Double,
    val generatorNewReserveCreditKwh: Double,
    val generatorReserveUntouched: Boolean,
    val totalQuotaPercent: Double,
    val items: List<MicrogenSplitItem>
) {
    fun itemFor(key: UnitKey): MicrogenSplitItem? = items.firstOrNull { it.unitKey == key }
}

data class InvestorBenefitSummary(
    val partnerName: String,
    val homeUnitKey: UnitKey,
    val homeUnitName: String,
    val homeQuotaPercent: Double,
    val homeConsumptionKwh: Double,
    val homeCompensatedKwh: Double,
    val homeSceeSurplusKwh: Double,
    val homeCreditsUsedKwh: Double,
    val homeResidualKwh: Double,
    val homeBalanceNextKwh: Double,
    val homeGrossSavingsBrl: Double,
    val homeFioBBrl: Double,
    val homeNetSavingsBrl: Double,
    val siteUsedKwhTotal: Double,
    val siteAbatementBrl: Double,
    val siteMaintenanceFullQuotaBrl: Double,
    val netMaintenanceQuotaBrl: Double?,
    val totalRealBenefitBrl: Double,
    val provisioned: Boolean
)

data class EnergyFlowSummary(
    val previousMonthBalanceKwh: Double,
    val injectedKwh: Double,
    val availableTotalKwh: Double,
    val siteUnitName: String,
    val siteConsumptionKwh: Double,
    val siteUsedKwh: Double,
    val siteResidualKwh: Double,
    val siteNetSavingsBrl: Double,
    val siteAbatementPerInvestorBrl: Double,
    val surplusForSplitKwh: Double,
    val generatorPrintedSurplusKwh: Double,
    val siteReservePercent: Double,
    val siteReserveBalanceKwh: Double,
    val creditExpirationMonth: String,
    val fromMicrogenReport: Boolean
)

data class CycleSummary(
    val cycle: MonthlyCycle,
    val chaGrande: BillMetrics,
    val boaViagem: BillMetrics,
    val casaAmarela: BillMetrics,
    val totalInjectedKwh: Double,
    val totalNetworkConsumptionKwh: Double,
    val totalCompensatedKwh: Double,
    val totalResidualBilledKwh: Double,
    val totalBalanceKwh: Double,
    val totalGrossSavingsBrl: Double,
    val totalFioBBrl: Double,
    val totalNetSavingsBrl: Double,
    val avgFioBPerKwh: Double,
    val avgNetTariffPerKwh: Double,
    val siteDiscountPerPartnerBrl: Double,
    val joaoToCiroTransferBrl: Double,
    val joaoTotalBenefitBrl: Double,
    val ciroTotalBenefitBrl: Double,
    val netMaintenanceQuotaBrl: Double?,
    val balanceDiscrepancyKwh: Double,
    val microgenSplit: MicrogenSplitSummary,
    val investor1: InvestorBenefitSummary,
    val investor2: InvestorBenefitSummary,
    val energyFlow: EnergyFlowSummary,
    val alerts: List<AuditAlert>
) {
    fun effectiveQuotaPercent(key: UnitKey, workspace: SolarWorkspace): Double =
        microgenSplit.itemFor(key)?.quotaPercent ?: workspace.unitFor(key).quotaPercent
}

data class AmortizationSummary(
    val investedAmountBrl: Double,
    val scope: AmortizationScope,
    val totalAmortizedBrl: Double,
    val remainingDebtBrl: Double,
    val percentAmortized: Double,
    val estimatedMonthsRemaining: Int?,
    val monthlySeries: List<Pair<String, Double>>
)

object GdiiCalculator {

    fun computeBillMetrics(bill: UnitBill): BillMetrics {
        val unitKey = UnitKey.fromRaw(bill.unitKey)
        val metersSum = if (bill.meters.isNotEmpty()) {
            Formatters.round2(bill.meters.sumOf { it.consumedKwh() })
        } else {
            Formatters.round2(bill.networkConsumptionKwh)
        }
        val effectiveNetwork = if (bill.networkConsumptionKwh > 0.0) {
            bill.networkConsumptionKwh
        } else {
            metersSum
        }
        val compensated = bill.compensatedKwh
        val residual = if (bill.residualBilledKwh > 0.0) {
            bill.residualBilledKwh
        } else {
            Formatters.round2((effectiveNetwork - compensated).coerceAtLeast(0.0))
        }

        val fullTariff = bill.tusdUnitPriceWithTax + bill.teUnitPriceWithTax
        val tusdGross = Formatters.round2(compensated * bill.tusdUnitPriceWithTax)
        val teGross = Formatters.round2(compensated * bill.teUnitPriceWithTax)
        val grossSavings = Formatters.round2(tusdGross + teGross)
        val fioB = Formatters.round2(bill.tusdGdiiValueBrl)
        val netSavings = Formatters.round2(grossSavings - fioB)
        val fioBPerKwh = if (compensated > 0.0) fioB / compensated else 0.0
        val netTariffPerKwh = if (compensated > 0.0) netSavings / compensated else 0.0
        val nonSolarTotal = Formatters.round2(
            bill.publicLightingBrl +
                bill.icmsCdeBrl +
                bill.penaltyBrl +
                bill.interestBrl +
                bill.otherAdjustmentsBrl
        )

        return BillMetrics(
            unitKey = unitKey,
            networkConsumptionKwh = effectiveNetwork,
            metersCalculatedConsumptionKwh = metersSum,
            compensatedKwh = compensated,
            residualBilledKwh = residual,
            fullTariffWithTax = fullTariff,
            tusdGrossBrl = tusdGross,
            teGrossBrl = teGross,
            grossSavingsBrl = grossSavings,
            fioBBrl = fioB,
            fioBPerKwh = fioBPerKwh,
            netSavingsBrl = netSavings,
            netTariffPerKwh = netTariffPerKwh,
            nonSolarTotalBrl = nonSolarTotal,
            hasMeterSwap = bill.meters.size > 1 || bill.meters.any { it.replacedDate.isNotBlank() },
            hasPenaltyOrInterest = bill.penaltyBrl > 0.0 || bill.interestBrl > 0.0,
            meterVsConsumptionDiffKwh = Formatters.round2(abs(metersSum - effectiveNetwork))
        )
    }

    fun computeCycleSummary(
        cycle: MonthlyCycle,
        workspace: SolarWorkspace,
        previousSummary: CycleSummary? = null
    ): CycleSummary {
        val cgBill = cycle.billFor(UnitKey.CHA_GRANDE)
        val bvBill = cycle.billFor(UnitKey.BOA_VIAGEM)
        val caBill = cycle.billFor(UnitKey.CASA_AMARELA)
        val mr = cycle.microReport

        val cg = computeBillMetrics(cgBill ?: UnitBill(unitKey = UnitKey.CHA_GRANDE.name))
        val bv = computeBillMetrics(bvBill ?: UnitBill(unitKey = UnitKey.BOA_VIAGEM.name))
        val ca = computeBillMetrics(caBill ?: UnitBill(unitKey = UnitKey.CASA_AMARELA.name))

        val effectiveInjectedKwh = when {
            cycle.totalInjectedKwh > 0.0 -> cycle.totalInjectedKwh
            (cgBill?.injectedKwh ?: 0.0) > 0.0 -> cgBill!!.injectedKwh
            (mr?.injectedKwh ?: 0.0) > 0.0 -> mr!!.injectedKwh
            else -> cycle.bills.values.maxOfOrNull { it.injectedKwh } ?: 0.0
        }

        val cgPct = mr?.chaGrandePct?.takeIf { it > 0.0 } ?: workspace.unitFor(UnitKey.CHA_GRANDE).quotaPercent
        val bvPct = mr?.boaViagemPct?.takeIf { it > 0.0 } ?: workspace.unitFor(UnitKey.BOA_VIAGEM).quotaPercent
        val caPct = mr?.casaAmarelaPct?.takeIf { it > 0.0 } ?: workspace.unitFor(UnitKey.CASA_AMARELA).quotaPercent

        val rawSurplus = Formatters.round2((effectiveInjectedKwh - cg.compensatedKwh).coerceAtLeast(0.0))
        val rawCgBal = cgBill?.balanceNextCycleKwh ?: 0.0
        val rawCgPrintedSurplus = cgBill?.generatorSurplusBeforeRateioKwh ?: 0.0
        val cgBalLooksLikePreRateioSurplus = rawSurplus > 5.0 &&
            abs(rawCgBal - rawSurplus) <= 2.5 &&
            cgPct < 99.0

        val prevCgBalance = previousSummary?.energyFlow?.siteReserveBalanceKwh
            ?: previousSummary?.microgenSplit?.itemFor(UnitKey.CHA_GRANDE)?.balanceKwh
            ?: 0.0

        val effectiveCgBalanceKwh = when {
            cgBalLooksLikePreRateioSurplus -> {
                mr?.chaGrandeBalanceKwh?.takeIf { it > 0.0 && abs(it - rawSurplus) > 2.5 }
                    ?: Formatters.round2(prevCgBalance + rawSurplus * (cgPct / 100.0))
            }
            rawCgBal > 0.0 -> rawCgBal
            (mr?.chaGrandeBalanceKwh ?: 0.0) > 0.0 -> mr!!.chaGrandeBalanceKwh
            else -> 0.0
        }
        val generatorPrintedSurplusKwh = when {
            rawCgPrintedSurplus > 0.0 -> rawCgPrintedSurplus
            cgBalLooksLikePreRateioSurplus -> rawCgBal
            else -> rawSurplus
        }
        val effectiveBvBalanceKwh = bvBill?.balanceNextCycleKwh ?: mr?.boaViagemBalanceKwh ?: 0.0
        val effectiveCaBalanceKwh = caBill?.balanceNextCycleKwh ?: mr?.casaAmarelaBalanceKwh ?: 0.0

        val totalNetwork = Formatters.round2(cg.networkConsumptionKwh + bv.networkConsumptionKwh + ca.networkConsumptionKwh)
        val totalCompensated = Formatters.round2(cg.compensatedKwh + bv.compensatedKwh + ca.compensatedKwh)
        val totalResidual = Formatters.round2(cg.residualBilledKwh + bv.residualBilledKwh + ca.residualBilledKwh)
        val totalBalance = Formatters.round2(effectiveCgBalanceKwh + effectiveBvBalanceKwh + effectiveCaBalanceKwh)

        val totalGross = Formatters.round2(cg.grossSavingsBrl + bv.grossSavingsBrl + ca.grossSavingsBrl)
        val totalFioB = Formatters.round2(cg.fioBBrl + bv.fioBBrl + ca.fioBBrl)
        val totalNet = Formatters.round2(totalGross - totalFioB)
        val avgFioBPerKwh = if (totalCompensated > 0.0) totalFioB / totalCompensated else 0.0
        val avgNetPerKwh = if (totalCompensated > 0.0) totalNet / totalCompensated else 0.0

        val siteDiscountEach = Formatters.round2(cg.netSavingsBrl / 2.0)
        val joaoTransfer = bv.netSavingsBrl
        val joaoTotal = Formatters.round2(bv.netSavingsBrl + siteDiscountEach)
        val ciroTotal = Formatters.round2(ca.netSavingsBrl + siteDiscountEach)

        val netQuota = if (workspace.siteMaintenanceQuotaBrl > 0.0) {
            Formatters.round2((workspace.siteMaintenanceQuotaBrl - siteDiscountEach).coerceAtLeast(0.0))
        } else null

        val prevTotalBalance = when {
            (mr?.previousMonthBalanceKwh ?: 0.0) > 0.0 -> mr!!.previousMonthBalanceKwh
            previousSummary != null -> previousSummary.totalBalanceKwh
            else -> 0.0
        }
        val balanceDiscrepancy = Formatters.round2(
            (effectiveInjectedKwh + prevTotalBalance) - (totalCompensated + totalBalance)
        )

        val microgenSplit = computeMicrogenSplit(
            cycle = cycle,
            cgPct = cgPct,
            bvPct = bvPct,
            caPct = caPct,
            cg = cg,
            bv = bv,
            ca = ca,
            effectiveInjectedKwh = effectiveInjectedKwh,
            effectiveCgBalanceKwh = effectiveCgBalanceKwh,
            effectiveBvBalanceKwh = effectiveBvBalanceKwh,
            effectiveCaBalanceKwh = effectiveCaBalanceKwh,
            previousSummary = previousSummary
        )

        fun buildInvestorSummary(
            partnerName: String,
            unitKey: UnitKey,
            quotaPct: Double,
            bill: UnitBill?,
            metrics: BillMetrics,
            effectiveHomeBalance: Double,
            totalBenefitBrl: Double
        ): InvestorBenefitSummary {
            val creditsUsed = bill?.creditsUsedKwh ?: 0.0
            val sceeSurplus = bill?.sceeSurplusKwh?.takeIf { it > 0.0 }
                ?: Formatters.round2((metrics.compensatedKwh - creditsUsed).coerceAtLeast(0.0))
            return InvestorBenefitSummary(
                partnerName = partnerName.ifBlank {
                    if (unitKey == UnitKey.CASA_AMARELA) "Investidor 1" else "Investidor 2"
                },
                homeUnitKey = unitKey,
                homeUnitName = workspace.unitFor(unitKey).displayName,
                homeQuotaPercent = quotaPct,
                homeConsumptionKwh = metrics.networkConsumptionKwh,
                homeCompensatedKwh = metrics.compensatedKwh,
                homeSceeSurplusKwh = sceeSurplus,
                homeCreditsUsedKwh = creditsUsed,
                homeResidualKwh = metrics.residualBilledKwh,
                homeBalanceNextKwh = effectiveHomeBalance,
                homeGrossSavingsBrl = metrics.grossSavingsBrl,
                homeFioBBrl = metrics.fioBBrl,
                homeNetSavingsBrl = metrics.netSavingsBrl,
                siteUsedKwhTotal = cg.compensatedKwh,
                siteAbatementBrl = siteDiscountEach,
                siteMaintenanceFullQuotaBrl = workspace.siteMaintenanceQuotaBrl,
                netMaintenanceQuotaBrl = netQuota,
                totalRealBenefitBrl = totalBenefitBrl,
                provisioned = bill?.provisioned == true
            )
        }

        val investor1 = buildInvestorSummary(
            partnerName = workspace.partnerCiroName,
            unitKey = UnitKey.CASA_AMARELA,
            quotaPct = caPct,
            bill = caBill,
            metrics = ca,
            effectiveHomeBalance = effectiveCaBalanceKwh,
            totalBenefitBrl = ciroTotal
        )
        val investor2 = buildInvestorSummary(
            partnerName = workspace.partnerJoaoName,
            unitKey = UnitKey.BOA_VIAGEM,
            quotaPct = bvPct,
            bill = bvBill,
            metrics = bv,
            effectiveHomeBalance = effectiveBvBalanceKwh,
            totalBenefitBrl = joaoTotal
        )

        val expirationMonth = cgBill?.creditExpirationMonth
            ?.ifBlank { mr?.creditExpirationMonth.orEmpty() }
            ?: mr?.creditExpirationMonth.orEmpty()

        val energyFlow = EnergyFlowSummary(
            previousMonthBalanceKwh = prevTotalBalance,
            injectedKwh = effectiveInjectedKwh,
            availableTotalKwh = Formatters.round2(effectiveInjectedKwh + prevTotalBalance),
            siteUnitName = workspace.unitFor(UnitKey.CHA_GRANDE).displayName,
            siteConsumptionKwh = cg.networkConsumptionKwh.takeIf { it > 0.0 } ?: mr?.chaGrandeConsumedKwh ?: 0.0,
            siteUsedKwh = cg.compensatedKwh,
            siteResidualKwh = cg.residualBilledKwh,
            siteNetSavingsBrl = cg.netSavingsBrl,
            siteAbatementPerInvestorBrl = siteDiscountEach,
            surplusForSplitKwh = rawSurplus,
            generatorPrintedSurplusKwh = generatorPrintedSurplusKwh,
            siteReservePercent = cgPct,
            siteReserveBalanceKwh = effectiveCgBalanceKwh,
            creditExpirationMonth = expirationMonth,
            fromMicrogenReport = mr != null
        )

        val base = CycleSummary(
            cycle = cycle,
            chaGrande = cg,
            boaViagem = bv,
            casaAmarela = ca,
            totalInjectedKwh = effectiveInjectedKwh,
            totalNetworkConsumptionKwh = totalNetwork,
            totalCompensatedKwh = totalCompensated,
            totalResidualBilledKwh = totalResidual,
            totalBalanceKwh = totalBalance,
            totalGrossSavingsBrl = totalGross,
            totalFioBBrl = totalFioB,
            totalNetSavingsBrl = totalNet,
            avgFioBPerKwh = avgFioBPerKwh,
            avgNetTariffPerKwh = avgNetPerKwh,
            siteDiscountPerPartnerBrl = siteDiscountEach,
            joaoToCiroTransferBrl = joaoTransfer,
            joaoTotalBenefitBrl = joaoTotal,
            ciroTotalBenefitBrl = ciroTotal,
            netMaintenanceQuotaBrl = netQuota,
            balanceDiscrepancyKwh = balanceDiscrepancy,
            microgenSplit = microgenSplit,
            investor1 = investor1,
            investor2 = investor2,
            energyFlow = energyFlow,
            alerts = emptyList()
        )
        return base.copy(alerts = buildAlerts(cycle, base, workspace, previousSummary))
    }

    private fun computeMicrogenSplit(
        cycle: MonthlyCycle,
        cgPct: Double,
        bvPct: Double,
        caPct: Double,
        cg: BillMetrics,
        bv: BillMetrics,
        ca: BillMetrics,
        effectiveInjectedKwh: Double,
        effectiveCgBalanceKwh: Double,
        effectiveBvBalanceKwh: Double,
        effectiveCaBalanceKwh: Double,
        previousSummary: CycleSummary? = null
    ): MicrogenSplitSummary {
        val mr = cycle.microReport
        val injected = effectiveInjectedKwh
        // Rule (GDII / Neoenergia PE):
        // 1. Instantaneous consumption during solar generation is consumed directly before hitting the meter.
        // 2. Grid consumption on the generator is abated IMMEDIATELY from current-month injection BEFORE the rateio split,
        //    so it does NOT consume the generator's reserved quota (e.g. 10%).
        // 3. Only the remaining surplus (injected - genLocal) enters the 10% / 45% / 45% rateio.
        val genLocal = cg.compensatedKwh
        val surplus = Formatters.round2((injected - genLocal).coerceAtLeast(0.0))
        val reserveQuotaUsed = Formatters.round2((genLocal - injected).coerceAtLeast(0.0))

        val prevCgBal = previousSummary?.energyFlow?.siteReserveBalanceKwh
            ?: previousSummary?.microgenSplit?.itemFor(UnitKey.CHA_GRANDE)?.balanceKwh
            ?: 0.0
        val newGenReserveCredit = if (previousSummary != null && effectiveCgBalanceKwh >= prevCgBal) {
            Formatters.round2(effectiveCgBalanceKwh - prevCgBal)
        } else {
            Formatters.round2(effectiveCgBalanceKwh)
        }
        val reserveUntouched = surplus > 0.0 && reserveQuotaUsed == 0.0

        fun buildItem(
            key: UnitKey,
            isGen: Boolean,
            pct: Double,
            comp: Double,
            bal: Double
        ): MicrogenSplitItem {
            val expected = Formatters.round2(surplus * (pct / 100.0))
            // Generator: immediate local abatement happens BEFORE rateio; its quota% of surplus becomes new credit reserve.
            // Beneficiaries: receive their quota% of the surplus as compensated energy + credit balance.
            val actual = if (isGen) newGenReserveCredit else Formatters.round2(comp + bal)
            val matches = surplus <= 0.0 || abs(expected - actual) <= 1.5
            return MicrogenSplitItem(
                unitKey = key,
                isGenerator = isGen,
                quotaPercent = pct,
                expectedSurplusKwh = expected,
                actualReceivedKwh = actual,
                compensatedKwh = comp,
                balanceKwh = bal,
                matchesQuota = matches
            )
        }

        val items = listOf(
            buildItem(UnitKey.CHA_GRANDE, isGen = true, pct = cgPct, comp = cg.compensatedKwh, bal = effectiveCgBalanceKwh),
            buildItem(UnitKey.BOA_VIAGEM, isGen = false, pct = bvPct, comp = bv.compensatedKwh, bal = effectiveBvBalanceKwh),
            buildItem(UnitKey.CASA_AMARELA, isGen = false, pct = caPct, comp = ca.compensatedKwh, bal = effectiveCaBalanceKwh)
        )
        return MicrogenSplitSummary(
            fromReport = mr != null,
            injectedKwh = injected,
            generatorLocalCompensatedKwh = genLocal,
            surplusForRateioKwh = surplus,
            generatorReserveQuotaUsedKwh = reserveQuotaUsed,
            generatorNewReserveCreditKwh = newGenReserveCredit,
            generatorReserveUntouched = reserveUntouched,
            totalQuotaPercent = Formatters.round2(cgPct + bvPct + caPct),
            items = items
        )
    }

    private fun buildAlerts(
        cycle: MonthlyCycle,
        summary: CycleSummary,
        workspace: SolarWorkspace,
        previousSummary: CycleSummary?
    ): List<AuditAlert> {
        val alerts = mutableListOf<AuditAlert>()

        // 1. Energy balance audit
        if (summary.totalInjectedKwh > 0.0 && abs(summary.balanceDiscrepancyKwh) > 0.1) {
            alerts += AuditAlert(
                title = "Divergência no balanço energético",
                message = "Injetado (${Formatters.kwh(summary.totalInjectedKwh)}) difere de Compensado + Saldo (${Formatters.kwh(summary.totalCompensatedKwh + summary.totalBalanceKwh)}) em ${Formatters.kwh(abs(summary.balanceDiscrepancyKwh))}.",
                severity = AuditSeverity.ERROR
            )
        }

        // 2. Meter swap & reading cross-check
        listOf(summary.chaGrande, summary.boaViagem, summary.casaAmarela).forEach { m ->
            val uName = workspace.unitFor(m.unitKey).displayName
            if (m.hasMeterSwap) {
                alerts += AuditAlert(
                    title = "Troca de medidor em $uName",
                    message = "Diferença de leitura normal neste ciclo devido à troca de medidor (total somado: ${Formatters.kwh(m.metersCalculatedConsumptionKwh)}).",
                    severity = AuditSeverity.INFO
                )
            } else if (m.meterVsConsumptionDiffKwh > 0.5) {
                alerts += AuditAlert(
                    title = "Diferença de leitura em $uName",
                    message = "Soma dos medidores (${Formatters.kwh(m.metersCalculatedConsumptionKwh)}) difere do consumo de rede (${Formatters.kwh(m.networkConsumptionKwh)}).",
                    severity = AuditSeverity.WARNING
                )
            }
            val bill = cycle.billFor(m.unitKey)
            if (bill?.provisioned == true) {
                alerts += AuditAlert(
                    title = "$uName provisionada (parcial)",
                    message = "Estimativa calculada com tarifa B1 vigente. Envie o PDF final quando chegar para fechar o ciclo.",
                    severity = AuditSeverity.WARNING
                )
            }
            if (m.hasPenaltyOrInterest && bill != null) {
                alerts += AuditAlert(
                    title = "Multa/Juros em $uName",
                    message = "Multa ${Formatters.brl(bill.penaltyBrl)} e juros ${Formatters.brl(bill.interestBrl)} detectados (mantidos fora do cálculo solar).",
                    severity = AuditSeverity.WARNING
                )
            }
            val unitBalance = summary.microgenSplit.itemFor(m.unitKey)?.balanceKwh ?: bill?.balanceNextCycleKwh ?: 0.0
            val expMonth = bill?.creditExpirationMonth?.ifBlank {
                if (m.unitKey == UnitKey.CHA_GRANDE) summary.energyFlow.creditExpirationMonth else ""
            }.orEmpty()
            if (unitBalance > 0.0 && expMonth.isNotBlank()) {
                val monthsLeft = Formatters.monthsBetween(cycle.referenceMonth, expMonth)
                if (monthsLeft != null && monthsLeft < 6) {
                    alerts += AuditAlert(
                        title = "Créditos próximos do vencimento",
                        message = "Saldo de ${Formatters.kwh(unitBalance)} em $uName expira em $expMonth (${monthsLeft} meses).",
                        severity = AuditSeverity.ERROR
                    )
                }
            }
        }

        // 3. Expected difference between beneficiary units (different closing dates, tariffs & available balances)
        val bvName = workspace.unitFor(UnitKey.BOA_VIAGEM).displayName
        val caName = workspace.unitFor(UnitKey.CASA_AMARELA).displayName
        val bvCaDiff = abs(summary.casaAmarela.netSavingsBrl - summary.boaViagem.netSavingsBrl)
        if (summary.boaViagem.compensatedKwh > 0.0 && summary.casaAmarela.compensatedKwh > 0.0 && bvCaDiff >= 0.5) {
            alerts += AuditAlert(
                title = "Diferença entre beneficiárias (esperada)",
                message = "Diferença líquida de ${Formatters.brl(bvCaDiff)} entre $caName (${Formatters.brl(summary.casaAmarela.netSavingsBrl)}) e $bvName (${Formatters.brl(summary.boaViagem.netSavingsBrl)}). Cada conta fecha em um dia diferente e depende das tarifas e saldos de crédito disponíveis na data da leitura.",
                severity = AuditSeverity.INFO
            )
        }

        // 4. Fio B variation vs previous month
        if (previousSummary != null && previousSummary.avgFioBPerKwh > 0.0 && summary.avgFioBPerKwh > 0.0) {
            val pctChange = ((summary.avgFioBPerKwh - previousSummary.avgFioBPerKwh) / previousSummary.avgFioBPerKwh) * 100.0
            if (abs(pctChange) >= 10.0) {
                val dir = if (pctChange > 0) "alta" else "queda"
                alerts += AuditAlert(
                    title = "Variação expressiva no Fio B",
                    message = "O Fio B efetivo teve $dir de ${Formatters.percent(abs(pctChange))} (${Formatters.tariffPerKwh(previousSummary.avgFioBPerKwh)} → ${Formatters.tariffPerKwh(summary.avgFioBPerKwh)}).",
                    severity = AuditSeverity.WARNING
                )
            }
        }

        // 5. Microgeneration quota split validation (e.g. 10% generator + 45% / 45% beneficiaries)
        val split = summary.microgenSplit
        if (split.totalQuotaPercent > 0.0 && abs(split.totalQuotaPercent - 100.0) > 0.5) {
            alerts += AuditAlert(
                title = "Soma das cotas diferente de 100%",
                message = "As cotas de compensação somam ${Formatters.percent(split.totalQuotaPercent)}. Confira o Relatório de Microgeração e os Ajustes.",
                severity = AuditSeverity.WARNING
            )
        }
        if (split.surplusForRateioKwh > 0.0) {
            split.items.filter { !it.isGenerator && it.actualReceivedKwh > 0.0 && !it.matchesQuota }.forEach { item ->
                val uName = workspace.unitFor(item.unitKey).displayName
                alerts += AuditAlert(
                    title = "Variação de compensação em $uName (${Formatters.percent(item.quotaPercent)})",
                    message = "Cota teórica do excedente: ${Formatters.kwh(item.expectedSurplusKwh)} · Compensado/saldo na fatura: ${Formatters.kwh(item.actualReceivedKwh)}. Variações são normais conforme o dia de fechamento de cada conta e os saldos de crédito disponíveis.",
                    severity = AuditSeverity.INFO
                )
            }
        }

        return alerts
    }

    fun computeAllSummaries(
        cycles: List<MonthlyCycle>,
        workspace: SolarWorkspace
    ): List<CycleSummary> {
        val sortedAsc = cycles.sortedBy { it.sortKey }
        val result = mutableListOf<CycleSummary>()
        for (cycle in sortedAsc) {
            result += computeCycleSummary(cycle, workspace, result.lastOrNull())
        }
        return result.sortedByDescending { it.cycle.sortKey }
    }

    fun computeAmortization(
        summariesDesc: List<CycleSummary>,
        workspace: SolarWorkspace
    ): AmortizationSummary {
        val invested = workspace.investedAmountBrl
        val scope = workspace.scopeEnum()
        val asc = summariesDesc.sortedBy { it.cycle.sortKey }
        var running = 0.0
        val series = asc.map { s ->
            val contribution = when (scope) {
                AmortizationScope.BV_ONLY -> s.joaoToCiroTransferBrl
                AmortizationScope.TOTAL_NET -> s.totalNetSavingsBrl
            }
            running = Formatters.round2(running + contribution)
            s.cycle.referenceMonth to running
        }
        val remaining = Formatters.round2((invested - running).coerceAtLeast(0.0))
        val pct = if (invested > 0.0) ((running / invested) * 100.0).coerceIn(0.0, 999.0) else 0.0
        val avgMonthly = if (asc.isNotEmpty()) running / asc.size else 0.0
        val monthsLeft = if (invested > 0.0 && remaining > 0.0 && avgMonthly > 0.0) {
            kotlin.math.ceil(remaining / avgMonthly).toInt()
        } else null

        return AmortizationSummary(
            investedAmountBrl = invested,
            scope = scope,
            totalAmortizedBrl = running,
            remainingDebtBrl = remaining,
            percentAmortized = pct,
            estimatedMonthsRemaining = monthsLeft,
            monthlySeries = series
        )
    }

    /** Creates an estimated provisioned bill using a reference B1 bill (for partial closings). */
    fun provisionBillFromReference(
        unitKey: UnitKey,
        compensatedKwh: Double,
        referenceBill: UnitBill?,
        balanceNextCycleKwh: Double = 0.0,
        expirationMonth: String = ""
    ): UnitBill {
        val tusd = referenceBill?.tusdUnitPriceWithTax ?: 0.72238284
        val te = referenceBill?.teUnitPriceWithTax ?: 0.40920257
        val refFioBPerKwh = if (referenceBill != null && referenceBill.compensatedKwh > 0.0) {
            referenceBill.tusdGdiiValueBrl / referenceBill.compensatedKwh
        } else {
            0.2107
        }
        return UnitBill(
            unitKey = unitKey.name,
            compensatedKwh = Formatters.round2(compensatedKwh),
            networkConsumptionKwh = Formatters.round2(compensatedKwh),
            residualBilledKwh = 0.0,
            balanceNextCycleKwh = Formatters.round2(balanceNextCycleKwh),
            creditExpirationMonth = expirationMonth,
            tusdUnitPriceWithTax = tusd,
            teUnitPriceWithTax = te,
            tusdGdiiValueBrl = Formatters.round2(compensatedKwh * refFioBPerKwh),
            provisioned = true
        )
    }
}
