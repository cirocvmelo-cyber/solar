package com.example

import com.example.data.model.SeedData
import com.example.data.model.SolarWorkspace
import com.example.domain.GdiiCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GdiiCalculatorTest {

    @Test
    fun dec2026SeedMatchesAuditedKpisExactToTheCent() {
        val workspace = SolarWorkspace(
            ownerUid = "ciro",
            memberUids = listOf("ciro")
        )
        val cycle = SeedData.createDec2026Cycle(ownerUid = "ciro", memberUids = listOf("ciro"))
        val summary = GdiiCalculator.computeCycleSummary(cycle, workspace)

        // Chã Grande
        assertEquals(487.00, summary.chaGrande.networkConsumptionKwh, 0.001)
        assertEquals(487.00, summary.chaGrande.metersCalculatedConsumptionKwh, 0.001)
        assertEquals(536.69, summary.chaGrande.grossSavingsBrl, 0.001)
        assertEquals(436.58, summary.chaGrande.netSavingsBrl, 0.001)
        assertEquals(218.29, summary.siteDiscountPerPartnerBrl, 0.001)
        assertTrue(summary.chaGrande.hasMeterSwap)

        // Boa Viagem Ap-42
        assertEquals(726.00, summary.boaViagem.networkConsumptionKwh, 0.001)
        assertEquals(436.88, summary.boaViagem.grossSavingsBrl, 0.001)
        assertEquals(355.52, summary.boaViagem.netSavingsBrl, 0.001)
        assertEquals(355.52, summary.joaoToCiroTransferBrl, 0.001)

        // Casa Amarela Ap-702
        assertEquals(858.00, summary.casaAmarela.networkConsumptionKwh, 0.001)
        assertEquals(439.01, summary.casaAmarela.grossSavingsBrl, 0.001)
        assertEquals(357.65, summary.casaAmarela.netSavingsBrl, 0.001)
        assertTrue(summary.casaAmarela.hasPenaltyOrInterest)

        // Totals
        assertEquals(1333.00, summary.totalInjectedKwh, 0.001)
        assertEquals(2071.00, summary.totalNetworkConsumptionKwh, 0.001)
        assertEquals(1247.21, summary.totalCompensatedKwh, 0.001)
        assertEquals(823.79, summary.totalResidualBilledKwh, 0.001)
        assertEquals(85.80, summary.totalBalanceKwh, 0.001)
        assertEquals(1412.58, summary.totalGrossSavingsBrl, 0.001)
        assertEquals(262.83, summary.totalFioBBrl, 0.001)
        assertEquals(1149.75, summary.totalNetSavingsBrl, 0.001)
        assertEquals(573.81, summary.joaoTotalBenefitBrl, 0.001)
        assertEquals(575.94, summary.ciroTotalBenefitBrl, 0.001)

        // Generator immediate offset does NOT consume the 10% surplus reserve
        assertEquals(475.05, summary.microgenSplit.generatorLocalCompensatedKwh, 0.001)
        assertEquals(857.95, summary.microgenSplit.surplusForRateioKwh, 0.001)
        assertEquals(0.0, summary.microgenSplit.generatorReserveQuotaUsedKwh, 0.001)
        assertEquals(85.80, summary.microgenSplit.generatorNewReserveCreditKwh, 0.001)
        assertTrue(summary.microgenSplit.generatorReserveUntouched)
    }

    @Test
    fun secondMonthCarryForwardReconcilesCumulativeGeneratorReserve() {
        val workspace = SolarWorkspace(ownerUid = "ciro", memberUids = listOf("ciro"))
        val decCycle = SeedData.createDec2026Cycle(ownerUid = "ciro", memberUids = listOf("ciro"))
        val decSummary = GdiiCalculator.computeCycleSummary(decCycle, workspace)

        // Month 2: 1400 injected, 500 immediate generator offset -> 900 surplus -> 10% = 90 new reserve (total 175.80), 45% = 405 each
        val janCycle = decCycle.copy(
            id = "2027-01",
            referenceMonth = "01/2027",
            sortKey = "2027-01",
            totalInjectedKwh = 1400.0,
            microReport = null,
            bills = mapOf(
                com.example.data.model.UnitKey.CHA_GRANDE.name to decCycle.billFor(com.example.data.model.UnitKey.CHA_GRANDE)!!.copy(
                    compensatedKwh = 500.0,
                    networkConsumptionKwh = 520.0,
                    residualBilledKwh = 20.0,
                    injectedKwh = 1400.0,
                    balanceNextCycleKwh = 175.80
                ),
                com.example.data.model.UnitKey.BOA_VIAGEM.name to decCycle.billFor(com.example.data.model.UnitKey.BOA_VIAGEM)!!.copy(
                    compensatedKwh = 405.0,
                    networkConsumptionKwh = 600.0,
                    residualBilledKwh = 195.0,
                    balanceNextCycleKwh = 0.0
                ),
                com.example.data.model.UnitKey.CASA_AMARELA.name to decCycle.billFor(com.example.data.model.UnitKey.CASA_AMARELA)!!.copy(
                    compensatedKwh = 405.0,
                    networkConsumptionKwh = 700.0,
                    residualBilledKwh = 295.0,
                    balanceNextCycleKwh = 0.0
                )
            )
        )
        val janSummary = GdiiCalculator.computeCycleSummary(janCycle, workspace, previousSummary = decSummary)
        assertEquals(0.0, janSummary.balanceDiscrepancyKwh, 0.01)
        assertEquals(900.0, janSummary.microgenSplit.surplusForRateioKwh, 0.01)
        assertEquals(90.0, janSummary.microgenSplit.generatorNewReserveCreditKwh, 0.01)
        assertTrue(janSummary.microgenSplit.generatorReserveUntouched)
        assertTrue(janSummary.microgenSplit.itemFor(com.example.data.model.UnitKey.CHA_GRANDE)!!.matchesQuota)
    }

    @Test
    fun recoversInjectedKwhFromBillWhenCycleHeaderZeroAndSuppressesMeterSwapReadingWarning() {
        val workspace = SolarWorkspace(ownerUid = "ciro", memberUids = listOf("ciro"))
        val base = SeedData.createDec2026Cycle(ownerUid = "ciro", memberUids = listOf("ciro"))
        val cgWithSwapAndDiff = base.billFor(com.example.data.model.UnitKey.CHA_GRANDE)!!.copy(
            networkConsumptionKwh = 470.0 // differs from 487.0 meter sum during swap
        )
        val cycleWithZeroHeader = base.copy(
            totalInjectedKwh = 0.0,
            microReport = null,
            bills = base.bills + (com.example.data.model.UnitKey.CHA_GRANDE.name to cgWithSwapAndDiff)
        )

        val summary = GdiiCalculator.computeCycleSummary(cycleWithZeroHeader, workspace)
        // Recovers 1333.0 kWh from generator bill even when cycle.totalInjectedKwh is 0
        assertEquals(1333.0, summary.totalInjectedKwh, 0.001)
        // Meter swap emits INFO, never a "Diferença de leitura" WARNING
        assertTrue(summary.alerts.any { it.title.startsWith("Troca de medidor") && it.severity == com.example.domain.AuditSeverity.INFO })
        assertTrue(summary.alerts.none { it.title.startsWith("Diferença de leitura") })
    }

    @Test
    fun coInvestorModelDefaultsToTotalNetPaybackAndAbatesMaintenanceWithoutRepasse() {
        val workspace = SolarWorkspace(
            ownerUid = "u1",
            memberUids = listOf("u1"),
            partnerCiroName = "Ciro",
            partnerJoaoName = "João",
            investedAmountBrl = 11497.50,
            siteMaintenanceQuotaBrl = 500.00,
            units = SeedData.defaultUnits
        )
        val cycle = SeedData.createDec2026Cycle(ownerUid = "u1", memberUids = listOf("u1"))
        val summary = GdiiCalculator.computeCycleSummary(cycle, workspace)
        val amortization = GdiiCalculator.computeAmortization(listOf(summary), workspace)

        // Both partners are co-investors -> default amortization uses total system net savings
        assertEquals(com.example.data.model.AmortizationScope.TOTAL_NET, workspace.scopeEnum())
        assertEquals(1149.75, amortization.totalAmortizedBrl, 0.001)
        assertEquals(10.0, amortization.percentAmortized, 0.01)

        // Each investor abates 50% of sítio net savings (218.29) from the 500.00 general maintenance quota
        assertEquals(218.29, summary.siteDiscountPerPartnerBrl, 0.001)
        assertEquals(281.71, summary.netMaintenanceQuotaBrl!!, 0.001)

        // WhatsApp closing message reflects co-investors with zero one-way "Repasse"
        val msg = com.example.domain.WhatsAppMessageBuilder.buildClosingMessage(summary, workspace, amortization)
        assertTrue(!msg.contains("Repasse", ignoreCase = true))
        assertTrue(msg.contains("Abatimento nas despesas do sítio"))
        assertTrue(msg.contains("Ciro:"))
        assertTrue(msg.contains("João:"))
        assertTrue(msg.contains("475,05"))

        // Verify InvestorBenefitSummary & EnergyFlowSummary exact values
        assertEquals(575.94, summary.investor1.totalRealBenefitBrl, 0.001)
        assertEquals(357.65, summary.investor1.homeNetSavingsBrl, 0.001)
        assertEquals(386.08, summary.investor1.homeSceeSurplusKwh, 0.001)
        assertEquals(0.0, summary.investor1.homeCreditsUsedKwh, 0.001)
        assertEquals(475.05, summary.investor1.siteUsedKwhTotal, 0.001)

        assertEquals(573.81, summary.investor2.totalRealBenefitBrl, 0.001)
        assertEquals(355.52, summary.investor2.homeNetSavingsBrl, 0.001)
        assertEquals(386.08, summary.investor2.homeSceeSurplusKwh, 0.001)
        assertEquals(0.0, summary.investor2.homeCreditsUsedKwh, 0.001)

        assertEquals(1333.0, summary.energyFlow.injectedKwh, 0.001)
        assertEquals(475.05, summary.energyFlow.siteUsedKwh, 0.001)
        assertEquals(857.95, summary.energyFlow.surplusForSplitKwh, 0.001)
        assertEquals(857.95, summary.energyFlow.generatorPrintedSurplusKwh, 0.001)
        assertEquals(85.80, summary.energyFlow.siteReserveBalanceKwh, 0.001)
    }

    @Test
    fun reconcilesGeneratorPreRateioSurplusToPostRateioReserveEvenWithoutMicrogenReport() {
        val workspace = SolarWorkspace(ownerUid = "u1", memberUids = listOf("u1"), units = SeedData.defaultUnits)
        val base = SeedData.createDec2026Cycle(ownerUid = "u1", memberUids = listOf("u1"))
        val cgWithDanfePrintedBalance = base.billFor(com.example.data.model.UnitKey.CHA_GRANDE)!!.copy(
            balanceNextCycleKwh = 857.95, // DANFE prints pre-rateio surplus 1333 - 475.05
            generatorSurplusBeforeRateioKwh = 0.0
        )
        val danfeOnlyCycle = base.copy(
            microReport = null,
            bills = base.bills + (com.example.data.model.UnitKey.CHA_GRANDE.name to cgWithDanfePrintedBalance)
        )

        val summary = GdiiCalculator.computeCycleSummary(danfeOnlyCycle, workspace)
        // Reconciled automatically to 10% post-rateio reserve (85.80) while preserving 857.95 printed surplus explanation
        assertEquals(85.80, summary.totalBalanceKwh, 0.01)
        assertEquals(85.80, summary.energyFlow.siteReserveBalanceKwh, 0.01)
        assertEquals(857.95, summary.energyFlow.generatorPrintedSurplusKwh, 0.01)
        assertTrue(kotlin.math.abs(summary.balanceDiscrepancyKwh) <= 0.05)
    }
}


