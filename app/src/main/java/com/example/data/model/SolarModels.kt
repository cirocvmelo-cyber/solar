package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class UnitKey(val shortLabel: String, val ownerTag: String) {
    CHA_GRANDE("Geradora", "Sítio · Manutenção 50/50"),
    BOA_VIAGEM("Beneficiária 1", "Investidor 2 · 45%"),
    CASA_AMARELA("Beneficiária 2", "Investidor 1 · 45%");

    companion object {
        fun fromRaw(raw: String?): UnitKey =
            entries.firstOrNull { it.name == raw } ?: CHA_GRANDE
    }
}

enum class CycleStatus(val label: String) {
    FECHADO("Fechado"),
    PARCIAL("Parcial");

    companion object {
        fun fromRaw(raw: String?): CycleStatus =
            entries.firstOrNull { it.name == raw } ?: PARCIAL
    }
}

enum class AmortizationScope(val label: String, val shortLabel: String) {
    TOTAL_NET("Economia líquida total do sistema (ambos investidores)", "Economia total"),
    BV_ONLY("Apenas economia da Beneficiária 1 (modo individual)", "Beneficiária 1");

    companion object {
        fun fromRaw(raw: String?): AmortizationScope =
            entries.firstOrNull { it.name == raw } ?: TOTAL_NET
    }
}

enum class ThemePreference(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Escuro")
}

@Keep
@IgnoreExtraProperties
data class ConsumerUnit(
    val unitKey: String = UnitKey.CHA_GRANDE.name,
    val displayName: String = "",
    val ucFormatted: String = "",
    val ucMicrogen: String = "",
    val clientCode: String = "",
    val address: String = "",
    val tariffClass: String = "",
    val supplyType: String = "",
    val currentMeter: String = "",
    val quotaPercent: Double = 0.0,
    val avgReadingDay: Int = 10,
    val financialRole: String = ""
) {
    fun keyEnum(): UnitKey = UnitKey.fromRaw(unitKey)

    fun toMap(): Map<String, Any> = mapOf(
        "unitKey" to unitKey,
        "displayName" to displayName,
        "ucFormatted" to ucFormatted,
        "ucMicrogen" to ucMicrogen,
        "clientCode" to clientCode,
        "address" to address,
        "tariffClass" to tariffClass,
        "supplyType" to supplyType,
        "currentMeter" to currentMeter,
        "quotaPercent" to quotaPercent,
        "avgReadingDay" to avgReadingDay,
        "financialRole" to financialRole
    )
}

@Keep
@IgnoreExtraProperties
data class MeterReading(
    val meterNumber: String = "",
    val previousReading: Double = 0.0,
    val currentReading: Double = 0.0,
    val constant: Double = 1.0,
    val replacedDate: String = ""
) {
    fun consumedKwh(): Double = ((currentReading - previousReading) * constant).coerceAtLeast(0.0)

    fun toMap(): Map<String, Any> = mapOf(
        "meterNumber" to meterNumber,
        "previousReading" to previousReading,
        "currentReading" to currentReading,
        "constant" to constant,
        "replacedDate" to replacedDate
    )
}

@Keep
@IgnoreExtraProperties
data class UnitBill(
    val unitKey: String = UnitKey.CHA_GRANDE.name,
    val previousReadingDate: String = "",
    val currentReadingDate: String = "",
    val nextReadingDate: String = "",
    val dueDate: String = "",
    val daysInCycle: Int = 30,
    val meters: List<MeterReading> = emptyList(),
    val networkConsumptionKwh: Double = 0.0,
    val compensatedKwh: Double = 0.0,
    val residualBilledKwh: Double = 0.0,
    val injectedKwh: Double = 0.0,
    val sceeSurplusKwh: Double = 0.0,
    val creditsUsedKwh: Double = 0.0,
    val generatorSurplusBeforeRateioKwh: Double = 0.0,
    val balanceNextCycleKwh: Double = 0.0,
    val creditExpirationMonth: String = "",
    val tusdUnitPriceWithTax: Double = 0.0,
    val teUnitPriceWithTax: Double = 0.0,
    val tusdBilledValueBrl: Double = 0.0,
    val teBilledValueBrl: Double = 0.0,
    val tusdGdiiValueBrl: Double = 0.0,
    val publicLightingBrl: Double = 0.0,
    val icmsCdeBrl: Double = 0.0,
    val penaltyBrl: Double = 0.0,
    val interestBrl: Double = 0.0,
    val otherAdjustmentsBrl: Double = 0.0,
    val totalItemsBrl: Double = 0.0,
    val boletoTotalBrl: Double = 0.0,
    val provisioned: Boolean = false,
    val invoiceNumber: String = "",
    val invoiceAccessKey: String = "",
    val sourceFileHash: String = "",
    val sourceFileName: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "unitKey" to unitKey,
        "previousReadingDate" to previousReadingDate,
        "currentReadingDate" to currentReadingDate,
        "nextReadingDate" to nextReadingDate,
        "dueDate" to dueDate,
        "daysInCycle" to daysInCycle,
        "meters" to meters.map { it.toMap() },
        "networkConsumptionKwh" to networkConsumptionKwh,
        "compensatedKwh" to compensatedKwh,
        "residualBilledKwh" to residualBilledKwh,
        "injectedKwh" to injectedKwh,
        "sceeSurplusKwh" to sceeSurplusKwh,
        "creditsUsedKwh" to creditsUsedKwh,
        "generatorSurplusBeforeRateioKwh" to generatorSurplusBeforeRateioKwh,
        "balanceNextCycleKwh" to balanceNextCycleKwh,
        "creditExpirationMonth" to creditExpirationMonth,
        "tusdUnitPriceWithTax" to tusdUnitPriceWithTax,
        "teUnitPriceWithTax" to teUnitPriceWithTax,
        "tusdBilledValueBrl" to tusdBilledValueBrl,
        "teBilledValueBrl" to teBilledValueBrl,
        "tusdGdiiValueBrl" to tusdGdiiValueBrl,
        "publicLightingBrl" to publicLightingBrl,
        "icmsCdeBrl" to icmsCdeBrl,
        "penaltyBrl" to penaltyBrl,
        "interestBrl" to interestBrl,
        "otherAdjustmentsBrl" to otherAdjustmentsBrl,
        "totalItemsBrl" to totalItemsBrl,
        "boletoTotalBrl" to boletoTotalBrl,
        "provisioned" to provisioned,
        "invoiceNumber" to invoiceNumber,
        "invoiceAccessKey" to invoiceAccessKey,
        "sourceFileHash" to sourceFileHash,
        "sourceFileName" to sourceFileName
    )
}

@Keep
@IgnoreExtraProperties
data class MicrogenReport(
    val periodLabel: String = "",
    val injectedKwh: Double = 0.0,
    val previousMonthBalanceKwh: Double = 0.0,
    val injectedAccumulatedKwh: Double = 0.0,
    val creditExpirationMonth: String = "",
    val chaGrandeConsumedKwh: Double = 0.0,
    val chaGrandeCompensatedKwh: Double = 0.0,
    val chaGrandeBalanceKwh: Double = 0.0,
    val chaGrandePct: Double = 10.0,
    val boaViagemConsumedKwh: Double = 0.0,
    val boaViagemCompensatedKwh: Double = 0.0,
    val boaViagemBalanceKwh: Double = 0.0,
    val boaViagemPct: Double = 45.0,
    val casaAmarelaConsumedKwh: Double = 0.0,
    val casaAmarelaCompensatedKwh: Double = 0.0,
    val casaAmarelaBalanceKwh: Double = 0.0,
    val casaAmarelaPct: Double = 45.0,
    val sourceFileHash: String = "",
    val sourceFileName: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "periodLabel" to periodLabel,
        "injectedKwh" to injectedKwh,
        "previousMonthBalanceKwh" to previousMonthBalanceKwh,
        "injectedAccumulatedKwh" to injectedAccumulatedKwh,
        "creditExpirationMonth" to creditExpirationMonth,
        "chaGrandeConsumedKwh" to chaGrandeConsumedKwh,
        "chaGrandeCompensatedKwh" to chaGrandeCompensatedKwh,
        "chaGrandeBalanceKwh" to chaGrandeBalanceKwh,
        "chaGrandePct" to chaGrandePct,
        "boaViagemConsumedKwh" to boaViagemConsumedKwh,
        "boaViagemCompensatedKwh" to boaViagemCompensatedKwh,
        "boaViagemBalanceKwh" to boaViagemBalanceKwh,
        "boaViagemPct" to boaViagemPct,
        "casaAmarelaConsumedKwh" to casaAmarelaConsumedKwh,
        "casaAmarelaCompensatedKwh" to casaAmarelaCompensatedKwh,
        "casaAmarelaBalanceKwh" to casaAmarelaBalanceKwh,
        "casaAmarelaPct" to casaAmarelaPct,
        "sourceFileHash" to sourceFileHash,
        "sourceFileName" to sourceFileName
    )
}

@Keep
@IgnoreExtraProperties
data class MonthlyCycle(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    val referenceMonth: String = "",
    val sortKey: String = "",
    val status: String = CycleStatus.PARCIAL.name,
    val transferPaid: Boolean = false,
    val totalInjectedKwh: Double = 0.0,
    val microReport: MicrogenReport? = null,
    val bills: Map<String, UnitBill> = emptyMap(),
    val auditNote: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun statusEnum(): CycleStatus = CycleStatus.fromRaw(status)

    fun billFor(key: UnitKey): UnitBill? = bills[key.name]
}

@Keep
@IgnoreExtraProperties
data class SolarWorkspace(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    val partnerCiroName: String = "Sócio 1",
    val partnerJoaoName: String = "Sócio 2",
    val investedAmountBrl: Double = 0.0,
    val amortizationScope: String = AmortizationScope.TOTAL_NET.name,
    val siteMaintenanceQuotaBrl: Double = 0.0,
    val units: List<ConsumerUnit> = SeedData.genericTemplateUnits,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun scopeEnum(): AmortizationScope = AmortizationScope.fromRaw(amortizationScope)

    fun unitFor(key: UnitKey): ConsumerUnit =
        units.firstOrNull { it.unitKey == key.name }
            ?: SeedData.genericTemplateUnits.first { it.unitKey == key.name }
}
