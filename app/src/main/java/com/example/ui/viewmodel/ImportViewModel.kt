package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.ExtractedDocument
import com.example.data.ai.InvoiceAiExtractor
import com.example.data.ai.PdfInput
import com.example.data.model.ConsumerUnit
import com.example.data.model.CycleStatus
import com.example.data.model.MeterReading
import com.example.data.model.MicrogenReport
import com.example.data.model.MonthlyCycle
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import com.example.domain.Formatters
import com.example.domain.GdiiCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ImportViewModel"

sealed interface ImportPhase {
    data object Idle : ImportPhase
    data class Processing(val currentFile: String, val index: Int, val total: Int) : ImportPhase
    data object Review : ImportPhase
    data class Error(val message: String) : ImportPhase
}

data class ImportUiState(
    val selectedPdfs: List<PdfInput> = emptyList(),
    val phase: ImportPhase = ImportPhase.Idle,
    val draftCycle: MonthlyCycle = emptyDraftCycle(),
    val extractedTags: List<String> = emptyList(),
    val failedFiles: List<String> = emptyList(),
    val detectedUnits: List<ConsumerUnit>? = null,
    val syncUnitsOnSave: Boolean = true,
    val activeEditorUnit: UnitKey = UnitKey.CHA_GRANDE
)

private fun emptyDraftCycle(referenceMonth: String = "01/2027"): MonthlyCycle = MonthlyCycle(
    id = Formatters.refMonthToSortKey(referenceMonth),
    referenceMonth = referenceMonth,
    sortKey = Formatters.refMonthToSortKey(referenceMonth),
    status = CycleStatus.PARCIAL.name,
    transferPaid = false,
    totalInjectedKwh = 0.0,
    bills = mapOf(
        UnitKey.CHA_GRANDE.name to UnitBill(
            unitKey = UnitKey.CHA_GRANDE.name,
            meters = listOf(MeterReading(meterNumber = "", constant = 1.0))
        ),
        UnitKey.BOA_VIAGEM.name to UnitBill(
            unitKey = UnitKey.BOA_VIAGEM.name,
            meters = listOf(MeterReading(meterNumber = "", constant = 1.0))
        ),
        UnitKey.CASA_AMARELA.name to UnitBill(
            unitKey = UnitKey.CASA_AMARELA.name,
            meters = listOf(MeterReading(meterNumber = "", constant = 1.0))
        )
    )
)

class ImportViewModel(
    private val extractor: InvoiceAiExtractor = InvoiceAiExtractor()
) : ViewModel() {

    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    /** Adds PDFs while deduplicating by SHA-256 hash so the same file cannot be queued twice. Returns skipped count. */
    fun addPdfs(inputs: List<PdfInput>): Int {
        var skipped = 0
        _state.update { current ->
            val seenHashes = current.selectedPdfs.map { it.fileHash }.toMutableSet()
            val added = mutableListOf<PdfInput>()
            for (input in inputs) {
                if (input.fileHash.isNotBlank() && !seenHashes.add(input.fileHash)) {
                    skipped++
                } else {
                    added += input
                }
            }
            val merged = (current.selectedPdfs + added).take(4)
            current.copy(
                selectedPdfs = merged,
                phase = if (current.phase is ImportPhase.Error) ImportPhase.Idle else current.phase
            )
        }
        return skipped
    }

    fun removePdf(fileHashOrName: String) {
        _state.update { current ->
            current.copy(
                selectedPdfs = current.selectedPdfs.filterNot {
                    it.fileHash == fileHashOrName || it.fileName == fileHashOrName
                }
            )
        }
    }

    fun selectEditorUnit(key: UnitKey) {
        _state.update { it.copy(activeEditorUnit = key) }
    }

    fun toggleSyncUnitsOnSave(enabled: Boolean) {
        _state.update { it.copy(syncUnitsOnSave = enabled) }
    }

    fun startManualDraft(
        referenceCycle: MonthlyCycle?,
        units: List<ConsumerUnit> = emptyList()
    ) {
        val nextRef = suggestNextReferenceMonth(referenceCycle?.referenceMonth)
        fun meterFor(key: UnitKey): String =
            referenceCycle?.billFor(key)?.meters?.lastOrNull()?.meterNumber?.takeIf { it.isNotBlank() }
                ?: units.firstOrNull { it.keyEnum() == key }?.currentMeter.orEmpty()

        val prevCg = referenceCycle?.billFor(UnitKey.CHA_GRANDE)
        val prevBv = referenceCycle?.billFor(UnitKey.BOA_VIAGEM)
        val prevCa = referenceCycle?.billFor(UnitKey.CASA_AMARELA)
        val draft = MonthlyCycle(
            id = Formatters.refMonthToSortKey(nextRef),
            referenceMonth = nextRef,
            sortKey = Formatters.refMonthToSortKey(nextRef),
            status = CycleStatus.PARCIAL.name,
            transferPaid = false,
            totalInjectedKwh = 0.0,
            bills = mapOf(
                UnitKey.CHA_GRANDE.name to UnitBill(
                    unitKey = UnitKey.CHA_GRANDE.name,
                    meters = listOf(MeterReading(meterNumber = meterFor(UnitKey.CHA_GRANDE), previousReading = prevCg?.meters?.lastOrNull()?.currentReading ?: 0.0, constant = 1.0)),
                    tusdUnitPriceWithTax = prevCg?.tusdUnitPriceWithTax ?: 0.0,
                    teUnitPriceWithTax = prevCg?.teUnitPriceWithTax ?: 0.0
                ),
                UnitKey.BOA_VIAGEM.name to UnitBill(
                    unitKey = UnitKey.BOA_VIAGEM.name,
                    meters = listOf(MeterReading(meterNumber = meterFor(UnitKey.BOA_VIAGEM), previousReading = prevBv?.meters?.lastOrNull()?.currentReading ?: 0.0, constant = 1.0)),
                    tusdUnitPriceWithTax = prevBv?.tusdUnitPriceWithTax ?: 0.0,
                    teUnitPriceWithTax = prevBv?.teUnitPriceWithTax ?: 0.0
                ),
                UnitKey.CASA_AMARELA.name to UnitBill(
                    unitKey = UnitKey.CASA_AMARELA.name,
                    meters = listOf(MeterReading(meterNumber = meterFor(UnitKey.CASA_AMARELA), previousReading = prevCa?.meters?.lastOrNull()?.currentReading ?: 0.0, constant = 1.0)),
                    tusdUnitPriceWithTax = prevCa?.tusdUnitPriceWithTax ?: 0.0,
                    teUnitPriceWithTax = prevCa?.teUnitPriceWithTax ?: 0.0
                )
            )
        )
        _state.update {
            it.copy(
                phase = ImportPhase.Review,
                draftCycle = draft,
                extractedTags = listOf("Lançamento manual")
            )
        }
    }

    fun editExistingCycle(cycle: MonthlyCycle) {
        _state.update {
            it.copy(
                phase = ImportPhase.Review,
                draftCycle = cycle,
                extractedTags = listOf("Editando ${cycle.referenceMonth}")
            )
        }
    }

    fun processPdfsWithAi(
        units: List<ConsumerUnit>,
        existingCycles: List<MonthlyCycle>
    ) {
        val pdfs = _state.value.selectedPdfs
        if (pdfs.isEmpty()) return

        viewModelScope.launch {
            _state.update {
                it.copy(
                    phase = ImportPhase.Processing(
                        currentFile = if (pdfs.size > 1) "Analisando ${pdfs.size} PDFs em lote…" else pdfs.first().fileName,
                        index = 1,
                        total = pdfs.size
                    )
                )
            }

            val batchResult = try {
                extractor.extractDocumentsBatch(
                    pdfs = pdfs,
                    units = units,
                    onProgress = { label, index, total ->
                        _state.update {
                            it.copy(phase = ImportPhase.Processing(label, index, total))
                        }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI batch PDF extraction failed", e)
                com.example.data.ai.BatchExtractionResult(
                    documents = emptyList(),
                    failures = listOf(e.localizedMessage ?: "Falha ao extrair dados dos PDFs com IA.")
                )
            }

            val results = batchResult.documents
            val failures = batchResult.failures

            if (results.isEmpty()) {
                _state.update {
                    it.copy(
                        phase = ImportPhase.Error(
                            failures.joinToString("\n").ifBlank {
                                "Não foi possível extrair os dados dos PDFs com IA."
                            }
                        ),
                        failedFiles = failures
                    )
                }
                return@launch
            }

            val merged = mergeExtractedIntoDraft(results, existingCycles, units)
            _state.update {
                it.copy(
                    phase = ImportPhase.Review,
                    draftCycle = merged.cycle,
                    extractedTags = merged.tags,
                    failedFiles = failures,
                    detectedUnits = merged.detectedUnits,
                    syncUnitsOnSave = merged.detectedUnits != null,
                    activeEditorUnit = merged.firstReceivedUnit ?: it.activeEditorUnit
                )
            }
        }
    }

    internal data class MergeResult(
        val cycle: MonthlyCycle,
        val tags: List<String>,
        val detectedUnits: List<ConsumerUnit>? = null,
        val firstReceivedUnit: UnitKey? = null
    )

    internal fun mergeExtractedIntoDraft(
        docs: List<ExtractedDocument>,
        existingCycles: List<MonthlyCycle>,
        units: List<ConsumerUnit> = emptyList()
    ): MergeResult {
        fun labelFor(key: UnitKey): String =
            units.firstOrNull { it.keyEnum() == key }?.displayName?.take(18) ?: key.shortLabel

        val tags = mutableListOf<String>()
        val refMonth = docs.firstNotNullOfOrNull { doc ->
            when (doc) {
                is ExtractedDocument.BillDoc -> doc.referenceMonth.takeIf { Formatters.isValidRefMonth(it) }
                is ExtractedDocument.MicrogenDoc -> doc.referenceMonth.takeIf { Formatters.isValidRefMonth(it) }
            }
        } ?: _state.value.draftCycle.referenceMonth

        val sortKey = Formatters.refMonthToSortKey(refMonth)
        // Start from existing saved cycle of the same month (supports incremental partial closing!)
        val base = existingCycles.firstOrNull { it.sortKey == sortKey }
            ?: emptyDraftCycle(refMonth)

        val bills = base.bills.toMutableMap()
        var microReport: MicrogenReport? = base.microReport
        var totalInjected = base.totalInjectedKwh
        val receivedBillKeys = mutableSetOf<UnitKey>()

        // Pre-resolve UC -> UnitKey mapping from Microgeneration Report so bills and report always share identical slots
        val microDocs = docs.filterIsInstance<ExtractedDocument.MicrogenDoc>()
        val primaryMicro = microDocs.firstOrNull()
        val microUcToSlot = mutableMapOf<String, UnitKey>()
        val slotToMicroEntry = mutableMapOf<UnitKey, com.example.data.ai.MicroEntryRaw>()

        if (primaryMicro != null && primaryMicro.entries.isNotEmpty()) {
            val usedMicroSlots = mutableSetOf<UnitKey>()
            val genNorm = normalizeUcDigits(primaryMicro.generatorUc)

            // 1. ALWAYS pin the actual generator UC from the Microgeneration Report (table Injetado or lowest quota%) to CHA_GRANDE
            val genEntry = primaryMicro.entries.firstOrNull { e ->
                val en = normalizeUcDigits(e.ucNumber)
                genNorm.isNotEmpty() && en == genNorm
            } ?: primaryMicro.entries.minByOrNull { if (it.quotaPercent > 0.0) it.quotaPercent else 999.0 }
            if (genEntry != null) {
                val norm = normalizeUcDigits(genEntry.ucNumber)
                if (norm.isNotEmpty()) microUcToSlot[norm] = UnitKey.CHA_GRANDE
                slotToMicroEntry[UnitKey.CHA_GRANDE] = genEntry
                usedMicroSlots += UnitKey.CHA_GRANDE
            }

            // 2. Match remaining beneficiary entries against configured non-generator workspace UCs
            val remainingBeneficiaries = primaryMicro.entries.filter { it !== genEntry }
            for (entry in remainingBeneficiaries) {
                val norm = normalizeUcDigits(entry.ucNumber)
                val configuredKey = matchConfiguredUnitKey(norm, units)
                if (configuredKey != null && configuredKey != UnitKey.CHA_GRANDE && configuredKey !in usedMicroSlots) {
                    if (norm.isNotEmpty()) microUcToSlot[norm] = configuredKey
                    slotToMicroEntry[configuredKey] = entry
                    usedMicroSlots += configuredKey
                }
            }

            // 3. Assign any still-unmatched beneficiary entries deterministically to BOA_VIAGEM / CASA_AMARELA
            val benSlots = listOf(UnitKey.BOA_VIAGEM, UnitKey.CASA_AMARELA, UnitKey.CHA_GRANDE)
            for (entry in remainingBeneficiaries.filter { it !in slotToMicroEntry.values }) {
                val slot = benSlots.firstOrNull { it !in usedMicroSlots } ?: continue
                val norm = normalizeUcDigits(entry.ucNumber)
                if (norm.isNotEmpty()) microUcToSlot[norm] = slot
                slotToMicroEntry[slot] = entry
                usedMicroSlots += slot
            }
        }

        // Resolve unit keys for all BillDocs: physical bill/report truth ALWAYS wins over stale/corrupted workspace UCs
        val billDocs = docs.filterIsInstance<ExtractedDocument.BillDoc>()
        val assigned = mutableMapOf<ExtractedDocument.BillDoc, UnitKey>()
        val usedKeys = mutableSetOf<UnitKey>()

        // Pass 1: cross-link directly with Microgeneration Report UCs (authoritative generator + beneficiaries!)
        for (doc in billDocs) {
            val norm = normalizeUcDigits(doc.ucNumber)
            val microSlot = microUcToSlot[norm]
            if (microSlot != null && microSlot !in usedKeys) {
                assigned[doc] = microSlot
                usedKeys += microSlot
            }
        }
        // Pass 2: generator bills detected directly from the DANFE (MMGD / injectedKwh > 0 / B2 Rural)
        for (doc in billDocs.filter { it !in assigned && it.suggestedRole == "GENERATOR" }) {
            if (UnitKey.CHA_GRANDE !in usedKeys) {
                assigned[doc] = UnitKey.CHA_GRANDE
                usedKeys += UnitKey.CHA_GRANDE
            }
        }
        // Pass 3: match by configured workspace UC or filename (NEVER let a BENEFICIARY steal the generator CHA_GRANDE slot)
        for (doc in billDocs.filter { it !in assigned }) {
            val candidate = doc.unitKey
            val blockedGeneratorSteal = candidate == UnitKey.CHA_GRANDE && doc.suggestedRole == "BENEFICIARY"
            if (candidate != null && !blockedGeneratorSteal && candidate !in usedKeys) {
                assigned[doc] = candidate
                usedKeys += candidate
            }
        }
        // Pass 4: remaining unmatched bills fill open slots (beneficiaries first, then generator)
        val slotOrder = listOf(UnitKey.BOA_VIAGEM, UnitKey.CASA_AMARELA, UnitKey.CHA_GRANDE)
        for (doc in billDocs.filter { it !in assigned }) {
            val slot = slotOrder.firstOrNull { it !in usedKeys } ?: doc.unitKey ?: UnitKey.CHA_GRANDE
            assigned[doc] = slot
            usedKeys += slot
        }

        // Apply bill docs
        val slotToBillDoc = mutableMapOf<UnitKey, ExtractedDocument.BillDoc>()
        for (doc in billDocs) {
            val targetKey = assigned[doc] ?: UnitKey.CHA_GRANDE
            slotToBillDoc[targetKey] = doc
            bills[targetKey.name] = doc.bill.copy(
                unitKey = targetKey.name,
                provisioned = false
            )
            receivedBillKeys += targetKey
            if (doc.bill.injectedKwh > 0.0 && (targetKey == UnitKey.CHA_GRANDE || totalInjected <= 0.0)) {
                totalInjected = doc.bill.injectedKwh
            }
            val pctSuffix = slotToMicroEntry[targetKey]?.quotaPercent?.takeIf { it > 0.0 }
                ?.let { " · ${Formatters.percent(it)}" }.orEmpty()
            val displayLabel = doc.unitLabel.takeIf { it.isNotBlank() && isGenericUnitName(labelFor(targetKey)) }
                ?: labelFor(targetKey)
            tags += "${displayLabel.take(18)}$pctSuffix"
        }

        // Apply microgeneration report & provision missing bills / reconcile generator balance
        val referenceB1 = bills[UnitKey.BOA_VIAGEM.name]?.takeIf { !it.provisioned && it.tusdUnitPriceWithTax > 0 }
            ?: bills[UnitKey.CASA_AMARELA.name]?.takeIf { !it.provisioned && it.tusdUnitPriceWithTax > 0 }
            ?: existingCycles.firstNotNullOfOrNull { c ->
                c.billFor(UnitKey.BOA_VIAGEM)?.takeIf { !it.provisioned && it.tusdUnitPriceWithTax > 0 }
            }

        for (doc in microDocs) {
            val resolvedReport = if (slotToMicroEntry.isNotEmpty()) {
                val cgE = slotToMicroEntry[UnitKey.CHA_GRANDE]
                val bvE = slotToMicroEntry[UnitKey.BOA_VIAGEM]
                val caE = slotToMicroEntry[UnitKey.CASA_AMARELA]
                doc.report.copy(
                    chaGrandeConsumedKwh = cgE?.consumedKwh?.takeIf { it > 0.0 } ?: doc.report.chaGrandeConsumedKwh,
                    chaGrandeCompensatedKwh = cgE?.compensatedKwh ?: doc.report.chaGrandeCompensatedKwh,
                    chaGrandeBalanceKwh = cgE?.balanceKwh ?: doc.report.chaGrandeBalanceKwh,
                    chaGrandePct = cgE?.quotaPercent?.takeIf { it > 0.0 } ?: doc.report.chaGrandePct,
                    boaViagemConsumedKwh = bvE?.consumedKwh?.takeIf { it > 0.0 } ?: doc.report.boaViagemConsumedKwh,
                    boaViagemCompensatedKwh = bvE?.compensatedKwh ?: doc.report.boaViagemCompensatedKwh,
                    boaViagemBalanceKwh = bvE?.balanceKwh ?: doc.report.boaViagemBalanceKwh,
                    boaViagemPct = bvE?.quotaPercent?.takeIf { it > 0.0 } ?: doc.report.boaViagemPct,
                    casaAmarelaConsumedKwh = caE?.consumedKwh?.takeIf { it > 0.0 } ?: doc.report.casaAmarelaConsumedKwh,
                    casaAmarelaCompensatedKwh = caE?.compensatedKwh ?: doc.report.casaAmarelaCompensatedKwh,
                    casaAmarelaBalanceKwh = caE?.balanceKwh ?: doc.report.casaAmarelaBalanceKwh,
                    casaAmarelaPct = caE?.quotaPercent?.takeIf { it > 0.0 } ?: doc.report.casaAmarelaPct
                )
            } else {
                doc.report
            }

            microReport = resolvedReport
            if (resolvedReport.injectedKwh > 0.0) totalInjected = resolvedReport.injectedKwh
            tags += "Microgeração (${Formatters.percent(resolvedReport.chaGrandePct)} / ${Formatters.percent(resolvedReport.boaViagemPct)} / ${Formatters.percent(resolvedReport.casaAmarelaPct)})"

            // Reconcile generator credit balance from report (keeps DANFE's pre-rateio 857.95 kWh in generatorSurplusBeforeRateioKwh
            // while setting balanceNextCycleKwh to the true post-rateio 10% reserve, e.g. 85.80 kWh)
            bills[UnitKey.CHA_GRANDE.name]?.let { cgBill ->
                val printedPreRateio = when {
                    cgBill.generatorSurplusBeforeRateioKwh > 0.0 -> cgBill.generatorSurplusBeforeRateioKwh
                    cgBill.balanceNextCycleKwh > resolvedReport.chaGrandeBalanceKwh + 5.0 -> cgBill.balanceNextCycleKwh
                    else -> 0.0
                }
                if (resolvedReport.chaGrandeBalanceKwh > 0.0 || cgBill.balanceNextCycleKwh > resolvedReport.injectedKwh * 0.5) {
                    bills[UnitKey.CHA_GRANDE.name] = cgBill.copy(
                        generatorSurplusBeforeRateioKwh = printedPreRateio,
                        balanceNextCycleKwh = resolvedReport.chaGrandeBalanceKwh,
                        creditExpirationMonth = cgBill.creditExpirationMonth.ifBlank { resolvedReport.creditExpirationMonth }
                    )
                }
            }

            // If a bill wasn't received (or was previously provisioned), estimate from microgen report
            val candidates = listOf(
                Triple(UnitKey.CHA_GRANDE, resolvedReport.chaGrandeCompensatedKwh, resolvedReport.chaGrandeBalanceKwh),
                Triple(UnitKey.BOA_VIAGEM, resolvedReport.boaViagemCompensatedKwh, resolvedReport.boaViagemBalanceKwh),
                Triple(UnitKey.CASA_AMARELA, resolvedReport.casaAmarelaCompensatedKwh, resolvedReport.casaAmarelaBalanceKwh)
            )
            for ((key, comp, bal) in candidates) {
                val existingBill = bills[key.name]
                val isMissing = existingBill == null ||
                    existingBill.provisioned ||
                    (existingBill.compensatedKwh == 0.0 && existingBill.networkConsumptionKwh == 0.0)
                if (key !in receivedBillKeys && isMissing && comp > 0.0) {
                    bills[key.name] = GdiiCalculator.provisionBillFromReference(
                        unitKey = key,
                        compensatedKwh = comp,
                        referenceBill = referenceB1,
                        balanceNextCycleKwh = bal,
                        expirationMonth = resolvedReport.creditExpirationMonth
                    )
                    tags += "${labelFor(key)} (Provisionada)"
                }
            }
        }

        // Build proposed workspace ConsumerUnits with auto-detected UCs, metadata & % de compensação
        val detectedUnits = buildDetectedUnits(
            existingUnits = units,
            slotToBillDoc = slotToBillDoc,
            slotToMicroEntry = slotToMicroEntry,
            microReport = microReport
        )

        // Closed automatically if all 3 bills are non-provisioned with compensated/network data
        val allClosed = UnitKey.entries.all { k ->
            val b = bills[k.name]
            b != null && !b.provisioned && (b.compensatedKwh > 0.0 || b.networkConsumptionKwh > 0.0)
        }

        return MergeResult(
            cycle = base.copy(
                id = sortKey,
                referenceMonth = refMonth,
                sortKey = sortKey,
                status = if (allClosed) CycleStatus.FECHADO.name else CycleStatus.PARCIAL.name,
                totalInjectedKwh = totalInjected,
                microReport = microReport,
                bills = bills
            ),
            tags = tags.distinct(),
            detectedUnits = detectedUnits,
            firstReceivedUnit = receivedBillKeys.firstOrNull()
        )
    }

    private fun buildDetectedUnits(
        existingUnits: List<ConsumerUnit>,
        slotToBillDoc: Map<UnitKey, ExtractedDocument.BillDoc>,
        slotToMicroEntry: Map<UnitKey, com.example.data.ai.MicroEntryRaw>,
        microReport: MicrogenReport?
    ): List<ConsumerUnit>? {
        if (slotToBillDoc.isEmpty() && slotToMicroEntry.isEmpty()) return null
        val detectedKeys = (slotToBillDoc.keys + slotToMicroEntry.keys)
        val baseUnits = existingUnits.toMutableList()
        var anyChanged = false
        for (template in com.example.data.model.SeedData.genericTemplateUnits) {
            if (template.keyEnum() in detectedKeys && baseUnits.none { it.keyEnum() == template.keyEnum() }) {
                baseUnits += template
                anyChanged = true
            }
        }
        if (baseUnits.isEmpty()) return null

        val updated = baseUnits.map { unit ->
            val key = unit.keyEnum()
            val billDoc = slotToBillDoc[key]
            val microEntry = slotToMicroEntry[key]
            val isPlaceholderUc = Formatters.isPlaceholderUc(unit.ucFormatted)
            val currentUcNorm = normalizeUcDigits(unit.ucFormatted)
            val detectedBillUcNorm = billDoc?.ucNumber?.let { normalizeUcDigits(it) }.orEmpty()
            val detectedMicroUcNorm = microEntry?.ucNumber?.let { normalizeUcDigits(it) }.orEmpty()
            // Self-heal if an authoritative bill/report UC for this slot differs from a previously mis-assigned UC
            val ucNeedsHeal = isPlaceholderUc ||
                (detectedBillUcNorm.length >= 4 && currentUcNorm != detectedBillUcNorm) ||
                (detectedMicroUcNorm.length >= 4 && currentUcNorm != detectedMicroUcNorm)

            val reportPct = microEntry?.quotaPercent?.takeIf { it > 0.0 } ?: when (key) {
                UnitKey.CHA_GRANDE -> microReport?.chaGrandePct?.takeIf { it > 0.0 }
                UnitKey.BOA_VIAGEM -> microReport?.boaViagemPct?.takeIf { it > 0.0 }
                UnitKey.CASA_AMARELA -> microReport?.casaAmarelaPct?.takeIf { it > 0.0 }
            }

            val newUcFormatted = when {
                billDoc != null && billDoc.ucNumber.isNotBlank() && ucNeedsHeal -> billDoc.ucNumber.trim()
                microEntry != null && microEntry.ucNumber.isNotBlank() && ucNeedsHeal -> microEntry.ucNumber.trim()
                unit.ucFormatted.isNotBlank() -> unit.ucFormatted
                else -> unit.ucFormatted
            }
            val newUcMicrogen = when {
                microEntry != null && microEntry.ucNumber.isNotBlank() -> microEntry.ucNumber.trim()
                billDoc != null && billDoc.ucNumber.isNotBlank() && ucNeedsHeal -> billDoc.ucNumber.filter { it.isDigit() }.padStart(15, '0')
                unit.ucMicrogen.isNotBlank() -> unit.ucMicrogen
                billDoc != null && billDoc.ucNumber.isNotBlank() -> billDoc.ucNumber.filter { it.isDigit() }.padStart(15, '0')
                else -> unit.ucMicrogen
            }
            val newDisplayName = if ((isGenericUnitName(unit.displayName) || ucNeedsHeal) && billDoc != null && billDoc.unitLabel.isNotBlank()) {
                billDoc.unitLabel.trim().take(80)
            } else {
                unit.displayName
            }
            val newClientCode = if ((unit.clientCode.isBlank() || ucNeedsHeal) && billDoc != null && billDoc.clientCode.isNotBlank()) {
                billDoc.clientCode.trim()
            } else {
                unit.clientCode
            }
            val newAddress = if ((unit.address.isBlank() || "configure" in unit.address.lowercase() || ucNeedsHeal) && billDoc != null && billDoc.address.isNotBlank()) {
                billDoc.address.trim()
            } else {
                unit.address
            }
            val newTariff = if ((unit.tariffClass.isBlank() || unit.tariffClass == "B1 / B2" || ucNeedsHeal) && billDoc != null && billDoc.tariffClass.isNotBlank()) {
                billDoc.tariffClass.trim()
            } else {
                unit.tariffClass
            }
            val newSupply = if ((unit.supplyType.isBlank() || unit.supplyType == "Monômia" || ucNeedsHeal) && billDoc != null && billDoc.supplyType.isNotBlank()) {
                billDoc.supplyType.trim()
            } else {
                unit.supplyType
            }
            val latestMeter = billDoc?.bill?.meters?.firstOrNull { it.replacedDate.isBlank() && it.meterNumber.isNotBlank() }?.meterNumber
                ?: billDoc?.bill?.meters?.lastOrNull { it.meterNumber.isNotBlank() }?.meterNumber
            val newMeter = if (!latestMeter.isNullOrBlank()) latestMeter.trim() else unit.currentMeter
            val readingDay = billDoc?.bill?.currentReadingDate?.substringBefore("/")?.toIntOrNull()?.takeIf { it in 1..31 }
            val newReadingDay = if ((isPlaceholderUc || ucNeedsHeal) && readingDay != null) readingDay else unit.avgReadingDay
            val newQuota = reportPct ?: unit.quotaPercent

            val candidate = unit.copy(
                displayName = newDisplayName,
                ucFormatted = newUcFormatted,
                ucMicrogen = newUcMicrogen,
                clientCode = newClientCode,
                address = newAddress,
                tariffClass = newTariff,
                supplyType = newSupply,
                currentMeter = newMeter,
                quotaPercent = newQuota,
                avgReadingDay = newReadingDay
            )
            if (candidate != unit) anyChanged = true
            candidate
        }
        return if (anyChanged) updated else null
    }

    private fun normalizeUcDigits(raw: String): String =
        raw.filter { it.isDigit() }.trimStart('0')

    private fun matchConfiguredUnitKey(normDigits: String, units: List<ConsumerUnit>): UnitKey? {
        if (normDigits.length < 4) return null
        return units.firstOrNull { u ->
            val u1 = if (Formatters.isPlaceholderUc(u.ucFormatted)) "" else normalizeUcDigits(u.ucFormatted)
            val u2 = if (Formatters.isPlaceholderUc(u.ucMicrogen)) "" else normalizeUcDigits(u.ucMicrogen)
            (u1.isNotEmpty() && (normDigits == u1 || normDigits.endsWith(u1))) ||
                (u2.isNotEmpty() && (normDigits == u2 || normDigits.endsWith(u2)))
        }?.keyEnum()
    }

    private fun isGenericUnitName(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.isBlank() ||
            lower == "unidade geradora" ||
            lower == "geradora" ||
            lower.startsWith("beneficiária") ||
            lower.startsWith("beneficiaria")
    }

    fun updateCycleHeader(
        referenceMonth: String? = null,
        status: CycleStatus? = null,
        totalInjectedKwh: Double? = null,
        transferPaid: Boolean? = null,
        auditNote: String? = null
    ) {
        _state.update { s ->
            val c = s.draftCycle
            val newRef = referenceMonth ?: c.referenceMonth
            val newSort = if (Formatters.isValidRefMonth(newRef)) Formatters.refMonthToSortKey(newRef) else c.sortKey
            s.copy(
                draftCycle = c.copy(
                    id = newSort,
                    referenceMonth = newRef,
                    sortKey = newSort,
                    status = status?.name ?: c.status,
                    totalInjectedKwh = totalInjectedKwh ?: c.totalInjectedKwh,
                    transferPaid = transferPaid ?: c.transferPaid,
                    auditNote = auditNote ?: c.auditNote
                )
            )
        }
    }

    fun updateBill(unitKey: UnitKey, transform: (UnitBill) -> UnitBill) {
        _state.update { s ->
            val current = s.draftCycle.billFor(unitKey) ?: UnitBill(unitKey = unitKey.name)
            val updated = transform(current).copy(unitKey = unitKey.name)
            val bills = s.draftCycle.bills.toMutableMap()
            bills[unitKey.name] = updated
            val updatedInjected = if (unitKey == UnitKey.CHA_GRANDE && updated.injectedKwh > 0.0) {
                updated.injectedKwh
            } else {
                s.draftCycle.totalInjectedKwh
            }
            s.copy(
                draftCycle = s.draftCycle.copy(
                    bills = bills,
                    totalInjectedKwh = updatedInjected
                )
            )
        }
    }

    fun resetToIdle() {
        _state.value = ImportUiState()
    }

    private fun unitsLabel(key: UnitKey): String = key.shortLabel

    private fun suggestNextReferenceMonth(latestRef: String?): String {
        if (latestRef.isNullOrBlank()) return "01/2027"
        val parts = latestRef.split("/")
        if (parts.size != 2) return "01/2027"
        val m = parts[0].toIntOrNull() ?: return "01/2027"
        val y = parts[1].toIntOrNull() ?: return "01/2027"
        return if (m >= 12) "01/${y + 1}" else "${(m + 1).toString().padStart(2, '0')}/$y"
    }
}
