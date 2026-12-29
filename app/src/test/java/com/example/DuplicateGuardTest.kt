package com.example

import com.example.data.model.CycleStatus
import com.example.data.model.MicrogenReport
import com.example.data.model.MonthlyCycle
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import com.example.domain.DuplicateGuard
import com.example.domain.DuplicateMatchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateGuardTest {

    private val workspace = SolarWorkspace(
        id = "ws_test",
        partnerCiroName = "Ana",
        partnerJoaoName = "Bruno"
    )

    private fun cycleWith(
        refMonth: String,
        sortKey: String,
        status: CycleStatus = CycleStatus.FECHADO,
        unitKey: UnitKey = UnitKey.BOA_VIAGEM,
        bill: UnitBill,
        microReport: MicrogenReport? = null
    ) = MonthlyCycle(
        id = sortKey,
        referenceMonth = refMonth,
        sortKey = sortKey,
        status = status.name,
        bills = mapOf(unitKey.name to bill),
        microReport = microReport
    )

    @Test
    fun detectsDuplicatePdfHashAcrossMonthsAndFindPdfHashMatch() {
        val hash = DuplicateGuard.sha256Hex("pdf-bytes-123".toByteArray())
        val existing = cycleWith(
            refMonth = "12/2026",
            sortKey = "2026-12",
            bill = UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                networkConsumptionKwh = 320.0,
                compensatedKwh = 290.0,
                sourceFileHash = hash,
                sourceFileName = "fatura_dez.pdf"
            )
        )
        val draft = cycleWith(
            refMonth = "01/2027",
            sortKey = "2027-01",
            bill = UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                networkConsumptionKwh = 320.0,
                compensatedKwh = 290.0,
                sourceFileHash = hash,
                sourceFileName = "fatura_renomeada.pdf"
            )
        )

        val match = DuplicateGuard.findPdfHashMatch(hash, listOf(existing), workspace)
        assertNotNull(match)
        assertEquals("12/2026", match?.first)

        val issues = DuplicateGuard.checkDraftDuplicates(draft, listOf(existing), workspace)
        assertTrue(issues.any { it.type == DuplicateMatchType.SAME_PDF_HASH && it.blocking })
        assertNull(DuplicateGuard.findPdfHashMatch("otherhash", listOf(existing), workspace))
    }

    @Test
    fun detectsDuplicateAccessKeyIgnoringFormatting() {
        val rawKey = "2626 1212 3456 7890 1234 6600 1000 0123 4512 3456 7890"
        val compactKey = "26261212345678901234660010000123451234567890"
        val existing = cycleWith(
            refMonth = "12/2026",
            sortKey = "2026-12",
            bill = UnitBill(
                unitKey = UnitKey.CHA_GRANDE.name,
                invoiceAccessKey = rawKey,
                networkConsumptionKwh = 500.0
            )
        )
        val draft = cycleWith(
            refMonth = "01/2027",
            sortKey = "2027-01",
            bill = UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                invoiceAccessKey = compactKey,
                networkConsumptionKwh = 500.0
            )
        )

        val issues = DuplicateGuard.checkDraftDuplicates(draft, listOf(existing), workspace)
        assertTrue(issues.any { it.type == DuplicateMatchType.SAME_ACCESS_KEY && it.blocking })
    }

    @Test
    fun detectsDuplicateInvoiceNumberForSameUnit() {
        val existing = cycleWith(
            refMonth = "12/2026",
            sortKey = "2026-12",
            bill = UnitBill(
                unitKey = UnitKey.CASA_AMARELA.name,
                invoiceNumber = "00098765",
                networkConsumptionKwh = 280.0
            )
        )
        val draft = cycleWith(
            refMonth = "01/2027",
            sortKey = "2027-01",
            bill = UnitBill(
                unitKey = UnitKey.CASA_AMARELA.name,
                invoiceNumber = " 00098765 ",
                networkConsumptionKwh = 280.0
            )
        )

        val issues = DuplicateGuard.checkDraftDuplicates(draft, listOf(existing), workspace)
        assertTrue(issues.any { it.type == DuplicateMatchType.SAME_INVOICE_NUMBER && it.blocking })
    }

    @Test
    fun detectsNumericAndReadingDateFingerprintMatch() {
        val existing = cycleWith(
            refMonth = "12/2026",
            sortKey = "2026-12",
            bill = UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                previousReadingDate = "10/11/2026",
                currentReadingDate = "10/12/2026",
                networkConsumptionKwh = 412.50,
                compensatedKwh = 382.50,
                tusdGdiiValueBrl = 80.55
            )
        )
        val draft = cycleWith(
            refMonth = "01/2027",
            sortKey = "2027-01",
            bill = UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                previousReadingDate = "10/11/2026",
                currentReadingDate = "10/12/2026",
                networkConsumptionKwh = 412.50,
                compensatedKwh = 382.50,
                tusdGdiiValueBrl = 80.55
            )
        )

        val issues = DuplicateGuard.checkDraftDuplicates(draft, listOf(existing), workspace)
        assertTrue(issues.any { it.type == DuplicateMatchType.SAME_BILL_FINGERPRINT && it.blocking })
    }

    @Test
    fun detectsCrossUnitDuplicateInsideSameDraft() {
        val hash = DuplicateGuard.sha256Hex("same-file".toByteArray())
        val draft = MonthlyCycle(
            id = "2027-01",
            referenceMonth = "01/2027",
            sortKey = "2027-01",
            bills = mapOf(
                UnitKey.BOA_VIAGEM.name to UnitBill(
                    unitKey = UnitKey.BOA_VIAGEM.name,
                    networkConsumptionKwh = 200.0,
                    sourceFileHash = hash
                ),
                UnitKey.CASA_AMARELA.name to UnitBill(
                    unitKey = UnitKey.CASA_AMARELA.name,
                    networkConsumptionKwh = 200.0,
                    sourceFileHash = hash
                )
            )
        )

        val issues = DuplicateGuard.checkDraftDuplicates(draft, emptyList(), workspace)
        assertTrue(issues.any { it.type == DuplicateMatchType.SAME_PDF_HASH && it.blocking })
    }

    @Test
    fun detectsClosedOverwriteAndPartialUpdate() {
        val closed = cycleWith(
            refMonth = "12/2026",
            sortKey = "2026-12",
            status = CycleStatus.FECHADO,
            bill = UnitBill(unitKey = UnitKey.BOA_VIAGEM.name)
        )
        val partial = cycleWith(
            refMonth = "01/2027",
            sortKey = "2027-01",
            status = CycleStatus.PARCIAL,
            bill = UnitBill(unitKey = UnitKey.BOA_VIAGEM.name)
        )

        val closedIssues = DuplicateGuard.checkDraftDuplicates(closed, listOf(closed), workspace)
        assertTrue(closedIssues.any { it.type == DuplicateMatchType.EXISTING_MONTH_CLOSED && !it.blocking })

        val partialIssues = DuplicateGuard.checkDraftDuplicates(partial, listOf(partial), workspace)
        assertTrue(partialIssues.any { it.type == DuplicateMatchType.EXISTING_MONTH_PARTIAL && !it.blocking })
    }

    @Test
    fun detectsDuplicateMicrogenReportAcrossCycles() {
        val mr = MicrogenReport(
            periodLabel = "12/2026",
            injectedKwh = 1333.0,
            sourceFileHash = "microhash123"
        )
        val existing = cycleWith(
            refMonth = "12/2026",
            sortKey = "2026-12",
            bill = UnitBill(unitKey = UnitKey.CHA_GRANDE.name),
            microReport = mr
        )
        val draft = cycleWith(
            refMonth = "01/2027",
            sortKey = "2027-01",
            bill = UnitBill(unitKey = UnitKey.CHA_GRANDE.name),
            microReport = mr.copy(sourceFileHash = "differenthash")
        )

        val issues = DuplicateGuard.checkDraftDuplicates(draft, listOf(existing), workspace)
        assertTrue(issues.any { it.type == DuplicateMatchType.SAME_MICROGEN_PERIOD && it.blocking })
    }

    @Test
    fun findHistoryDuplicatesFlagsExistingDuplicates() {
        val c1 = cycleWith(
            refMonth = "11/2026",
            sortKey = "2026-11",
            bill = UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                invoiceNumber = "INV-7788",
                networkConsumptionKwh = 310.0
            )
        )
        val c2 = cycleWith(
            refMonth = "12/2026",
            sortKey = "2026-12",
            bill = UnitBill(
                unitKey = UnitKey.BOA_VIAGEM.name,
                invoiceNumber = "INV-7788",
                networkConsumptionKwh = 310.0
            )
        )

        val audit = DuplicateGuard.findHistoryDuplicates(listOf(c1, c2), workspace)
        assertEquals(1, audit.size)
        assertTrue(audit.first().title.contains("11/2026"))
        assertTrue(audit.first().title.contains("12/2026"))
    }
}
