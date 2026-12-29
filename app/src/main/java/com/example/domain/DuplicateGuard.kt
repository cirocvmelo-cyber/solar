package com.example.domain

import com.example.data.model.CycleStatus
import com.example.data.model.MicrogenReport
import com.example.data.model.MonthlyCycle
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import java.security.MessageDigest
import kotlin.math.abs

enum class DuplicateMatchType {
    SAME_PDF_HASH,
    SAME_ACCESS_KEY,
    SAME_INVOICE_NUMBER,
    SAME_BILL_FINGERPRINT,
    SAME_MICROGEN_HASH,
    SAME_MICROGEN_PERIOD,
    EXISTING_MONTH_CLOSED,
    EXISTING_MONTH_PARTIAL
}

data class DuplicateIssue(
    val type: DuplicateMatchType,
    val blocking: Boolean,
    val unitKey: UnitKey? = null,
    val existingRefMonth: String,
    val title: String,
    val message: String
)

object DuplicateGuard {

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalizeAccessKey(raw: String): String = raw.filter { it.isDigit() }

    fun normalizeInvoiceNumber(raw: String): String =
        raw.trim().uppercase().replace(Regex("\\s+"), "")

    /** Instant check when user attaches a PDF to verify if the exact file was already recorded. */
    fun findPdfHashMatch(
        fileHash: String,
        existingCycles: List<MonthlyCycle>,
        workspace: SolarWorkspace
    ): Pair<String, String>? {
        if (fileHash.isBlank()) return null
        for (cycle in existingCycles) {
            if (cycle.microReport?.sourceFileHash == fileHash) {
                return cycle.referenceMonth to "Relatório de Microgeração"
            }
            cycle.bills.forEach { (key, bill) ->
                if (bill.sourceFileHash == fileHash) {
                    val unitName = workspace.unitFor(UnitKey.fromRaw(key)).displayName
                    return cycle.referenceMonth to unitName
                }
            }
        }
        return null
    }

    /** Checks a draft cycle before saving against all saved cycles in the workspace. */
    fun checkDraftDuplicates(
        draft: MonthlyCycle,
        existingCycles: List<MonthlyCycle>,
        workspace: SolarWorkspace
    ): List<DuplicateIssue> {
        val issues = mutableListOf<DuplicateIssue>()
        val draftSortKey = draft.sortKey.ifBlank { Formatters.refMonthToSortKey(draft.referenceMonth) }

        // 1. Check if same reference month already exists
        val sameMonth = existingCycles.firstOrNull { it.sortKey == draftSortKey }
        if (sameMonth != null) {
            if (sameMonth.statusEnum() == CycleStatus.FECHADO) {
                issues += DuplicateIssue(
                    type = DuplicateMatchType.EXISTING_MONTH_CLOSED,
                    blocking = false,
                    existingRefMonth = sameMonth.referenceMonth,
                    title = "Mês ${sameMonth.referenceMonth} já fechado",
                    message = "Já existe um fechamento salvo como Fechado para ${sameMonth.referenceMonth}. Confirmar irá substituir os dados desse mês."
                )
            } else {
                issues += DuplicateIssue(
                    type = DuplicateMatchType.EXISTING_MONTH_PARTIAL,
                    blocking = false,
                    existingRefMonth = sameMonth.referenceMonth,
                    title = "Atualizando mês parcial ${sameMonth.referenceMonth}",
                    message = "Os novos dados serão mesclados ao fechamento parcial já salvo para ${sameMonth.referenceMonth}."
                )
            }
        }

        // 2. Compare each bill in draft against bills saved in OTHER cycles
        val otherCycles = existingCycles.filterNot { it.sortKey == draftSortKey }
        draft.bills.forEach { (keyStr, draftBill) ->
            val unitKey = UnitKey.fromRaw(keyStr)
            val unitName = workspace.unitFor(unitKey).displayName
            if (!draftBill.provisioned && isSubstantiveBill(draftBill)) {
                for (existing in otherCycles) {
                    val match = compareBillsAcrossCycles(draftBill, existing, unitName, unitKey)
                    if (match != null) {
                        issues += match
                        break
                    }
                }
            }
        }

        // 3. Also detect if two DIFFERENT units inside the same draft share the exact same PDF/access key
        val activeDraftBills = draft.bills.entries
            .filter { !it.value.provisioned && isSubstantiveBill(it.value) }
        for (i in 0 until activeDraftBills.size) {
            for (j in i + 1 until activeDraftBills.size) {
                val (k1, b1) = activeDraftBills[i]
                val (k2, b2) = activeDraftBills[j]
                val n1 = workspace.unitFor(UnitKey.fromRaw(k1)).displayName
                val n2 = workspace.unitFor(UnitKey.fromRaw(k2)).displayName
                val sameHash = b1.sourceFileHash.isNotBlank() && b1.sourceFileHash == b2.sourceFileHash
                val key1 = normalizeAccessKey(b1.invoiceAccessKey)
                val key2 = normalizeAccessKey(b2.invoiceAccessKey)
                val sameKey = key1.length >= 20 && key1 == key2
                if (sameHash || sameKey) {
                    issues += DuplicateIssue(
                        type = if (sameHash) DuplicateMatchType.SAME_PDF_HASH else DuplicateMatchType.SAME_ACCESS_KEY,
                        blocking = true,
                        unitKey = UnitKey.fromRaw(k2),
                        existingRefMonth = draft.referenceMonth,
                        title = "Nota duplicada entre unidades",
                        message = "$n1 e $n2 estão usando a mesma nota/arquivo nesta revisão. Remova a duplicidade antes de salvar."
                    )
                }
            }
        }

        // 4. Compare microgeneration report against OTHER cycles
        draft.microReport?.let { mr ->
            for (existing in otherCycles) {
                val emr = existing.microReport ?: continue
                if (mr.sourceFileHash.isNotBlank() && mr.sourceFileHash == emr.sourceFileHash) {
                    issues += DuplicateIssue(
                        type = DuplicateMatchType.SAME_MICROGEN_HASH,
                        blocking = true,
                        existingRefMonth = existing.referenceMonth,
                        title = "Relatório de microgeração já lançado",
                        message = "Este mesmo arquivo de microgeração já foi registrado no ciclo ${existing.referenceMonth}."
                    )
                    break
                }
                if (isSameMicrogenPeriod(mr, emr)) {
                    issues += DuplicateIssue(
                        type = DuplicateMatchType.SAME_MICROGEN_PERIOD,
                        blocking = true,
                        existingRefMonth = existing.referenceMonth,
                        title = "Microgeração repetida detectada",
                        message = "O relatório de período ${mr.periodLabel} (${Formatters.kwh(mr.injectedKwh)}) já existe em ${existing.referenceMonth}."
                    )
                    break
                }
            }
        }

        return issues
    }

    /** Audits the entire saved history to flag any duplicate invoices (e.g., after JSON import). */
    fun findHistoryDuplicates(
        cycles: List<MonthlyCycle>,
        workspace: SolarWorkspace
    ): List<DuplicateIssue> {
        val issues = mutableListOf<DuplicateIssue>()
        val asc = cycles.sortedBy { it.sortKey }
        for (i in asc.indices) {
            val current = asc[i]
            val previous = asc.subList(0, i)
            current.bills.forEach { (keyStr, bill) ->
                if (!bill.provisioned && isSubstantiveBill(bill)) {
                    val unitKey = UnitKey.fromRaw(keyStr)
                    val unitName = workspace.unitFor(unitKey).displayName
                    for (prev in previous) {
                        val match = compareBillsAcrossCycles(bill, prev, unitName, unitKey)
                        if (match != null) {
                            issues += match.copy(
                                title = "Possível duplicidade entre ${prev.referenceMonth} e ${current.referenceMonth}",
                                message = "$unitName: ${match.message}"
                            )
                            break
                        }
                    }
                }
            }
        }
        return issues
    }

    private fun compareBillsAcrossCycles(
        draftBill: UnitBill,
        existingCycle: MonthlyCycle,
        unitName: String,
        unitKey: UnitKey
    ): DuplicateIssue? {
        // Check same unit first, and also check any unit for PDF hash / NF3-e key
        val existingHashMatch = existingCycle.bills.entries.firstOrNull {
            draftBill.sourceFileHash.isNotBlank() && it.value.sourceFileHash == draftBill.sourceFileHash
        }
        if (existingHashMatch != null) {
            return DuplicateIssue(
                type = DuplicateMatchType.SAME_PDF_HASH,
                blocking = true,
                unitKey = unitKey,
                existingRefMonth = existingCycle.referenceMonth,
                title = "Arquivo PDF duplicado ($unitName)",
                message = "Este mesmo arquivo PDF já foi contabilizado no fechamento de ${existingCycle.referenceMonth}."
            )
        }

        val draftKey = normalizeAccessKey(draftBill.invoiceAccessKey)
        if (draftKey.length >= 20) {
            val keyMatch = existingCycle.bills.values.firstOrNull {
                val ek = normalizeAccessKey(it.invoiceAccessKey)
                ek.length >= 20 && ek == draftKey
            }
            if (keyMatch != null) {
                return DuplicateIssue(
                    type = DuplicateMatchType.SAME_ACCESS_KEY,
                    blocking = true,
                    unitKey = unitKey,
                    existingRefMonth = existingCycle.referenceMonth,
                    title = "Nota NF3-e já lançada ($unitName)",
                    message = "A chave de acesso terminada em …${draftKey.takeLast(8)} já está lançada em ${existingCycle.referenceMonth}."
                )
            }
        }

        val existingSameUnit = existingCycle.billFor(unitKey) ?: return null
        if (existingSameUnit.provisioned) return null

        val draftNum = normalizeInvoiceNumber(draftBill.invoiceNumber)
        val existingNum = normalizeInvoiceNumber(existingSameUnit.invoiceNumber)
        if (draftNum.length >= 4 && draftNum == existingNum) {
            return DuplicateIssue(
                type = DuplicateMatchType.SAME_INVOICE_NUMBER,
                blocking = true,
                unitKey = unitKey,
                existingRefMonth = existingCycle.referenceMonth,
                title = "Nº de fatura duplicado ($unitName)",
                message = "A fatura nº $draftNum já foi contabilizada no ciclo ${existingCycle.referenceMonth}."
            )
        }

        // Reading dates + numeric fingerprint match
        val sameDates = draftBill.previousReadingDate.isNotBlank() &&
            draftBill.currentReadingDate.isNotBlank() &&
            draftBill.previousReadingDate.trim() == existingSameUnit.previousReadingDate.trim() &&
            draftBill.currentReadingDate.trim() == existingSameUnit.currentReadingDate.trim()
        val sameNumbers = abs(draftBill.networkConsumptionKwh - existingSameUnit.networkConsumptionKwh) < 0.01 &&
            abs(draftBill.compensatedKwh - existingSameUnit.compensatedKwh) < 0.01 &&
            abs(draftBill.tusdGdiiValueBrl - existingSameUnit.tusdGdiiValueBrl) < 0.01

        if (sameDates && sameNumbers) {
            return DuplicateIssue(
                type = DuplicateMatchType.SAME_BILL_FINGERPRINT,
                blocking = true,
                unitKey = unitKey,
                existingRefMonth = existingCycle.referenceMonth,
                title = "Lançamento idêntico detectado ($unitName)",
                message = "Período ${draftBill.previousReadingDate} a ${draftBill.currentReadingDate} com consumo ${Formatters.kwh(draftBill.networkConsumptionKwh)} e compensado ${Formatters.kwh(draftBill.compensatedKwh)} já existe em ${existingCycle.referenceMonth}."
            )
        }

        return null
    }

    private fun isSubstantiveBill(bill: UnitBill): Boolean =
        bill.networkConsumptionKwh > 0.0 ||
            bill.compensatedKwh > 0.0 ||
            bill.tusdGdiiValueBrl > 0.0 ||
            bill.sourceFileHash.isNotBlank() ||
            bill.invoiceAccessKey.isNotBlank() ||
            bill.invoiceNumber.isNotBlank()

    private fun isSameMicrogenPeriod(a: MicrogenReport, b: MicrogenReport): Boolean =
        a.periodLabel.isNotBlank() &&
            a.periodLabel.trim() == b.periodLabel.trim() &&
            a.injectedKwh > 0.0 &&
            abs(a.injectedKwh - b.injectedKwh) < 0.01
}
