package com.example.data.model

object SeedData {

    /** Neutral starter units for any new user or solar partnership. */
    val genericTemplateUnits: List<ConsumerUnit> = listOf(
        ConsumerUnit(
            unitKey = UnitKey.CHA_GRANDE.name,
            displayName = "Unidade Geradora",
            ucFormatted = "000.000.000-00",
            ucMicrogen = "",
            clientCode = "",
            address = "Configure o endereço em Ajustes",
            tariffClass = "B1 / B2",
            supplyType = "Monômia",
            currentMeter = "",
            quotaPercent = 10.0,
            avgReadingDay = 10,
            financialRole = "Consumo local abatido na hora; economia líquida dividida 50%/50% para abater a manutenção geral"
        ),
        ConsumerUnit(
            unitKey = UnitKey.BOA_VIAGEM.name,
            displayName = "Beneficiária 1",
            ucFormatted = "000.000.000-01",
            ucMicrogen = "",
            clientCode = "",
            address = "Configure o endereço em Ajustes",
            tariffClass = "B1 Residencial",
            supplyType = "Monômia",
            currentMeter = "",
            quotaPercent = 45.0,
            avgReadingDay = 10,
            financialRole = "45% do excedente na casa do Investidor 2 (benefício direto na própria fatura)"
        ),
        ConsumerUnit(
            unitKey = UnitKey.CASA_AMARELA.name,
            displayName = "Beneficiária 2",
            ucFormatted = "000.000.000-02",
            ucMicrogen = "",
            clientCode = "",
            address = "Configure o endereço em Ajustes",
            tariffClass = "B1 Residencial",
            supplyType = "Monômia",
            currentMeter = "",
            quotaPercent = 45.0,
            avgReadingDay = 20,
            financialRole = "45% do excedente na casa do Investidor 1 (benefício direto na própria fatura)"
        )
    )

    /** Audited Neoenergia PE example units (optional demo dataset). */
    val defaultUnits: List<ConsumerUnit> = listOf(
        ConsumerUnit(
            unitKey = UnitKey.CHA_GRANDE.name,
            displayName = "Chã Grande — Sítio",
            ucFormatted = "695.351.014-30",
            ucMicrogen = "000069535101430",
            clientCode = "7069654244",
            address = "Sítio Tipim, 230, Rural/Santa Luzia, Chã Grande/PE, 55636-000",
            tariffClass = "B2 Rural - Agropecuária Rural",
            supplyType = "Conv. Monômia - Trifásico (mínimo 100 kWh)",
            currentMeter = "5260388411",
            quotaPercent = 10.0,
            avgReadingDay = 9,
            financialRole = "Consumo local abatido na hora; economia líquida abatida 50%/50% na manutenção geral do sítio entre os investidores"
        ),
        ConsumerUnit(
            unitKey = UnitKey.BOA_VIAGEM.name,
            displayName = "Boa Viagem — Ap-42",
            ucFormatted = "2.056.915.014-59",
            ucMicrogen = "000205691501459",
            clientCode = "007039833012",
            address = "Rua Prof. Gondim Filho, 71, Ap-42, Cond. Edif. Colônia, Boa Viagem, Recife/PE, 51111-120",
            tariffClass = "B1 Residencial",
            supplyType = "Conv. Monômia - Monofásico (mínimo 30 kWh)",
            currentMeter = "C30791",
            quotaPercent = 45.0,
            avgReadingDay = 10,
            financialRole = "45% do excedente na residência de João (benefício direto na própria fatura)"
        ),
        ConsumerUnit(
            unitKey = UnitKey.CASA_AMARELA.name,
            displayName = "Casa Amarela — Ap-702",
            ucFormatted = "2.486.646.014-17",
            ucMicrogen = "000248664601417",
            clientCode = "007069665041",
            address = "Rua Abel de Sá Bezerra Cavalcanti, 115, Ap-702, Casa Amarela, Recife/PE, 52051-270",
            tariffClass = "B1 Residencial",
            supplyType = "Conv. Monômia - Monofásico (mínimo 30 kWh)",
            currentMeter = "3193397840",
            quotaPercent = 45.0,
            avgReadingDay = 22,
            financialRole = "45% do excedente na residência de Ciro (benefício direto na própria fatura)"
        )
    )

    const val SEED_CYCLE_ID = "2026-12"

    fun createDec2026Cycle(
        ownerUid: String = "",
        memberUids: List<String> = emptyList(),
        allowedEmails: List<String> = emptyList()
    ): MonthlyCycle = MonthlyCycle(
        id = SEED_CYCLE_ID,
        ownerUid = ownerUid,
        memberUids = memberUids,
        allowedEmails = allowedEmails,
        referenceMonth = "12/2026",
        sortKey = "2026-12",
        status = CycleStatus.FECHADO.name,
        transferPaid = false,
        totalInjectedKwh = 1333.00,
        microReport = MicrogenReport(
            periodLabel = "12/2026",
            injectedKwh = 1333.00,
            previousMonthBalanceKwh = 0.0,
            injectedAccumulatedKwh = 1333.00,
            creditExpirationMonth = "01/2032",
            chaGrandeConsumedKwh = 487.00,
            chaGrandeCompensatedKwh = 475.05,
            chaGrandeBalanceKwh = 85.80,
            chaGrandePct = 10.0,
            boaViagemConsumedKwh = 726.00,
            boaViagemCompensatedKwh = 386.08,
            boaViagemBalanceKwh = 0.0,
            boaViagemPct = 45.0,
            casaAmarelaConsumedKwh = 0.0,
            casaAmarelaCompensatedKwh = 386.08,
            casaAmarelaBalanceKwh = 0.0,
            casaAmarelaPct = 45.0
        ),
        bills = mapOf(
            UnitKey.CHA_GRANDE.name to UnitBill(
                unitKey = UnitKey.CHA_GRANDE.name,
                previousReadingDate = "06/11/2026",
                currentReadingDate = "09/12/2026",
                nextReadingDate = "09/01/2027",
                dueDate = "28/12/2026",
                daysInCycle = 33,
                meters = listOf(
                    MeterReading(
                        meterNumber = "3193256740",
                        previousReading = 33721.0,
                        currentReading = 33947.0,
                        constant = 1.0,
                        replacedDate = "17/11/2026"
                    ),
                    MeterReading(
                        meterNumber = "5260388411",
                        previousReading = 0.0,
                        currentReading = 261.0,
                        constant = 1.0,
                        replacedDate = ""
                    )
                ),
                networkConsumptionKwh = 487.00,
                compensatedKwh = 475.05,
                residualBilledKwh = 11.95,
                injectedKwh = 1333.00,
                generatorSurplusBeforeRateioKwh = 857.95,
                balanceNextCycleKwh = 85.80,
                creditExpirationMonth = "01/2032",
                tusdUnitPriceWithTax = 0.72234527,
                teUnitPriceWithTax = 0.40740575,
                tusdGdiiValueBrl = 100.11,
                publicLightingBrl = 0.0,
                icmsCdeBrl = 0.0,
                penaltyBrl = 0.0,
                interestBrl = 0.0,
                otherAdjustmentsBrl = 0.0,
                totalItemsBrl = 113.60,
                boletoTotalBrl = 0.0,
                provisioned = false
            ),
            UnitKey.BOA_VIAGEM.name to UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                previousReadingDate = "07/11/2026",
                currentReadingDate = "10/12/2026",
                nextReadingDate = "11/01/2027",
                dueDate = "18/01/2027",
                daysInCycle = 33,
                meters = listOf(
                    MeterReading(
                        meterNumber = "C30791",
                        previousReading = 3816.0,
                        currentReading = 4542.0,
                        constant = 1.0
                    )
                ),
                networkConsumptionKwh = 726.00,
                compensatedKwh = 386.08,
                residualBilledKwh = 339.92,
                injectedKwh = 0.0,
                sceeSurplusKwh = 386.08,
                creditsUsedKwh = 0.0,
                balanceNextCycleKwh = 0.0,
                creditExpirationMonth = "",
                tusdUnitPriceWithTax = 0.72238284,
                teUnitPriceWithTax = 0.40920257,
                tusdGdiiValueBrl = 81.36,
                publicLightingBrl = 36.82,
                icmsCdeBrl = 13.12,
                penaltyBrl = 0.0,
                interestBrl = 0.0,
                otherAdjustmentsBrl = 0.0,
                totalItemsBrl = 515.94,
                boletoTotalBrl = 0.0,
                provisioned = false
            ),
            UnitKey.CASA_AMARELA.name to UnitBill(
                unitKey = UnitKey.CASA_AMARELA.name,
                previousReadingDate = "19/11/2026",
                currentReadingDate = "22/12/2026",
                nextReadingDate = "22/01/2027",
                dueDate = "18/01/2027",
                daysInCycle = 33,
                meters = listOf(
                    MeterReading(
                        meterNumber = "3193397840",
                        previousReading = 32620.0,
                        currentReading = 33478.0,
                        constant = 1.0
                    )
                ),
                networkConsumptionKwh = 858.00,
                compensatedKwh = 386.08,
                residualBilledKwh = 471.92,
                injectedKwh = 0.0,
                sceeSurplusKwh = 386.08,
                creditsUsedKwh = 0.0,
                balanceNextCycleKwh = 0.0,
                creditExpirationMonth = "",
                tusdUnitPriceWithTax = 0.72249556,
                teUnitPriceWithTax = 0.41459302,
                tusdGdiiValueBrl = 81.36,
                publicLightingBrl = 36.82,
                icmsCdeBrl = 25.73,
                penaltyBrl = 15.31,
                interestBrl = 1.27,
                otherAdjustmentsBrl = 0.0,
                totalItemsBrl = 697.10,
                boletoTotalBrl = 697.10,
                provisioned = false
            )
        ),
        auditNote = "Diferença de R$ 2,13 entre Ap-702 e Ap-42 porque Casa Amarela rodou o ciclo inteiro após o reajuste tarifário de 11/11/2026 (Despacho 4.226/2026), além da presença de multa (R$ 15,31) e juros (R$ 1,27) fora do cálculo solar."
    )
}
