package com.example

import com.example.data.ai.InvoiceAiExtractor
import com.example.data.ai.ExtractedDocument
import com.example.data.model.CycleStatus
import com.example.data.model.SeedData
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitKey
import com.example.domain.Formatters
import com.example.domain.GdiiCalculator
import com.example.ui.viewmodel.ImportViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InvoiceParsingTest {

    private val extractor = InvoiceAiExtractor()

    @Test
    fun normalizesPortugueseMonthLabelsToMmYyyy() {
        assertEquals("12/2026", Formatters.normalizeRefMonth("dezembro de 2026"))
        assertEquals("12/2026", Formatters.normalizeRefMonth("dez/2026"))
        assertEquals("03/2027", Formatters.normalizeRefMonth("Março de 2027"))
        assertEquals("01/2027", Formatters.normalizeRefMonth("1/2027"))
        assertEquals("12/2026", Formatters.normalizeRefMonth("12/2026"))
    }

    @Test
    fun parsesAllFourRealNeoenergiaPdfsIntoGenericWorkspaceAndMatchesExactTotals() {
        val genericUnits = SeedData.genericTemplateUnits
        val ws = SolarWorkspace(id = "ws_new", units = genericUnits)

        val cgJson = """
            {
              "documentType": "DANFE_BILL",
              "referenceMonth": "12/2026",
              "ucNumber": "695.351.014-30",
              "tariffClass": "B2 RURAL - AGROPECUÁRIA RURAL",
              "unitRole": "GENERATOR",
              "invoiceNumber": "441548353",
              "invoiceAccessKey": "2626 1210 8359 3200 0108 6600 0441 5483 5310 1218 6481",
              "previousReadingDate": "06/11/2026",
              "currentReadingDate": "09/12/2026",
              "nextReadingDate": "07/01/2027",
              "dueDate": "28/12/2026",
              "daysInCycle": 33,
              "meters": [
                {"meterNumber": "5260388411", "previousReading": 0.0, "currentReading": 261.0, "constant": 1.0, "replacedDate": null},
                {"meterNumber": "3193256740", "previousReading": 33721.0, "currentReading": 33947.0, "constant": 1.0, "replacedDate": "17/11/2026"}
              ],
              "networkConsumptionKwh": 11.95,
              "compensatedKwh": 475.05,
              "residualBilledKwh": 11.95,
              "injectedKwh": 1333.0,
              "balanceNextCycleKwh": 857.95,
              "tusdUnitPriceWithTax": 0.72234527,
              "teUnitPriceWithTax": 0.40740575,
              "tusdBilledValueBrl": 8.63,
              "teBilledValueBrl": 4.86,
              "tusdGdiiValueBrl": 100.11,
              "publicLightingBrl": 0.0,
              "icmsCdeBrl": 0.0,
              "penaltyBrl": 0.0,
              "interestBrl": 0.0,
              "totalItemsBrl": 113.60,
              "boletoTotalBrl": 0.0
            }
        """.trimIndent()

        val bvJson = """
            {
              "documentType": "DANFE_BILL",
              "referenceMonth": "12/2026",
              "ucNumber": "2.056.915.014-59",
              "tariffClass": "B1 RESIDENCIAL",
              "unitRole": "BENEFICIARY",
              "invoiceNumber": "441593763",
              "invoiceAccessKey": "26261210835932000108660004415937631011403717",
              "previousReadingDate": "07/11/2026",
              "currentReadingDate": "10/12/2026",
              "nextReadingDate": "08/01/2027",
              "dueDate": "18/01/2027",
              "daysInCycle": 33,
              "meters": [
                {"meterNumber": "C30791", "previousReading": 3816.0, "currentReading": 4542.0, "constant": 1.0}
              ],
              "networkConsumptionKwh": 726.0,
              "compensatedKwh": 386.08,
              "residualBilledKwh": 339.92,
              "injectedKwh": 0.0,
              "sceeSurplusKwh": 386.0775,
              "creditsUsedKwh": 0.0,
              "balanceNextCycleKwh": 0.0,
              "tusdUnitPriceWithTax": 0.72238284,
              "teUnitPriceWithTax": 0.40920257,
              "tusdBilledValueBrl": 245.55,
              "teBilledValueBrl": 139.09,
              "tusdGdiiValueBrl": 81.36,
              "publicLightingBrl": 36.82,
              "icmsCdeBrl": 13.12,
              "totalItemsBrl": 515.94,
              "boletoTotalBrl": 0.0
            }
        """.trimIndent()

        val caJson = """
            {
              "documentType": "DANFE_BILL",
              "referenceMonth": "12/2026",
              "ucNumber": "2.486.646.014-17",
              "tariffClass": "B1 RESIDENCIAL",
              "unitRole": "BENEFICIARY",
              "invoiceNumber": "443702406",
              "invoiceAccessKey": "26261210835932000108660004437024061033445209",
              "previousReadingDate": "19/11/2026",
              "currentReadingDate": "22/12/2026",
              "nextReadingDate": "21/01/2027",
              "dueDate": "18/01/2027",
              "daysInCycle": 33,
              "meters": [
                {"meterNumber": "3193397840", "previousReading": 32620.0, "currentReading": 33478.0, "constant": 1.0}
              ],
              "networkConsumptionKwh": 858.0,
              "compensatedKwh": 386.08,
              "residualBilledKwh": 471.92,
              "injectedKwh": 0.0,
              "sceeSurplusKwh": 386.0775,
              "creditsUsedKwh": 0.0,
              "balanceNextCycleKwh": 0.0,
              "tusdUnitPriceWithTax": 0.72249556,
              "teUnitPriceWithTax": 0.41459302,
              "tusdBilledValueBrl": 340.96,
              "teBilledValueBrl": 195.65,
              "tusdGdiiValueBrl": 81.36,
              "publicLightingBrl": 36.82,
              "icmsCdeBrl": 25.73,
              "penaltyBrl": 15.31,
              "interestBrl": 1.27,
              "totalItemsBrl": 697.10,
              "boletoTotalBrl": 697.10
            }
        """.trimIndent()

        val microJson = """
            {
              "documentType": "MICROGENERATION_REPORT",
              "referenceMonth": "dezembro de 2026",
              "microPeriodLabel": "dezembro de 2026",
              "ucNumber": "000069535101430",
              "injectedKwh": 1333.0,
              "previousMonthBalanceKwh": 0.0,
              "injectedAccumulatedKwh": 1333.0,
              "creditExpirationMonth": "12/2031",
              "microEntries": [
                {"ucNumber": "000069535101430", "consumedKwh": 487.0, "compensatedKwh": 475.05, "balanceKwh": 85.8, "quotaPercent": 10.0},
                {"ucNumber": "000205691501459", "consumedKwh": 726.0, "compensatedKwh": 386.08, "balanceKwh": 0.0, "quotaPercent": 45.0},
                {"ucNumber": "000248664601417", "balanceKwh": 386.08, "quotaPercent": 45.0}
              ]
            }
        """.trimIndent()

        val dCg = extractor.parseExtractedJson("downloadfile (5).pdf", "hash_cg", cgJson, genericUnits) as ExtractedDocument.BillDoc
        val dBv = extractor.parseExtractedJson("downloadfile (4).pdf", "hash_bv", bvJson, genericUnits) as ExtractedDocument.BillDoc
        val dCa = extractor.parseExtractedJson("downloadfile (6).pdf", "hash_ca", caJson, genericUnits) as ExtractedDocument.BillDoc
        val dMr = extractor.parseExtractedJson("DOC-20261216-WA0007.pdf", "hash_mr", microJson, genericUnits) as ExtractedDocument.MicrogenDoc

        // Check null replacedDate never becomes literal "null"
        assertEquals("", dCg.bill.meters[0].replacedDate)
        // Check multi-meter gross consumption auto-correction from 11.95 residual -> 487.00 gross
        assertEquals(487.0, dCg.bill.networkConsumptionKwh, 0.001)
        assertEquals("GENERATOR", dCg.suggestedRole)
        // Generator pre-rateio surplus auto-detected from DANFE balance (857.95 == 1333 - 475.05)
        assertEquals(857.95, dCg.bill.generatorSurplusBeforeRateioKwh, 0.01)
        // Beneficiaries SCEE surplus & prior credits parsed
        assertEquals(386.08, dBv.bill.sceeSurplusKwh, 0.01)
        assertEquals(0.0, dBv.bill.creditsUsedKwh, 0.01)
        assertEquals(386.08, dCa.bill.sceeSurplusKwh, 0.01)
        // Check normalized reference month & consumed kWh on microgeneration report
        assertEquals("12/2026", dMr.referenceMonth)
        assertEquals(85.8, dMr.report.chaGrandeBalanceKwh, 0.001)
        assertEquals(487.0, dMr.report.chaGrandeConsumedKwh, 0.001)
        assertEquals(726.0, dMr.report.boaViagemConsumedKwh, 0.001)

        // Merge in SHUFFLED order (CA, CG, BV, Microgen) into a brand-new generic workspace with placeholder UCs
        val vm = ImportViewModel(extractor)
        val merged = vm.mergeExtractedIntoDraft(
            docs = listOf(dCa, dCg, dBv, dMr),
            existingCycles = emptyList(),
            units = genericUnits
        )

        assertEquals(CycleStatus.FECHADO.name, merged.cycle.status)
        assertEquals("12/2026", merged.cycle.referenceMonth)
        // Cross-linked by Microgeneration Report UCs even though upload order was shuffled
        assertEquals("441548353", merged.cycle.billFor(UnitKey.CHA_GRANDE)?.invoiceNumber)
        assertEquals("441593763", merged.cycle.billFor(UnitKey.BOA_VIAGEM)?.invoiceNumber)
        assertEquals("443702406", merged.cycle.billFor(UnitKey.CASA_AMARELA)?.invoiceNumber)
        // Generator credit balance reconciled from Microgen report (85.80 instead of pool 857.95) while preserving printed 857.95
        assertEquals(85.8, merged.cycle.billFor(UnitKey.CHA_GRANDE)?.balanceNextCycleKwh ?: 0.0, 0.001)
        assertEquals(857.95, merged.cycle.billFor(UnitKey.CHA_GRANDE)?.generatorSurplusBeforeRateioKwh ?: 0.0, 0.01)

        // Auto-detected ConsumerUnits carry real UCs & 10% / 45% / 45% quotas
        val detected = merged.detectedUnits!!
        assertEquals("695.351.014-30", detected.first { it.keyEnum() == UnitKey.CHA_GRANDE }.ucFormatted)
        assertEquals(10.0, detected.first { it.keyEnum() == UnitKey.CHA_GRANDE }.quotaPercent, 0.001)
        assertEquals("2.056.915.014-59", detected.first { it.keyEnum() == UnitKey.BOA_VIAGEM }.ucFormatted)
        assertEquals(45.0, detected.first { it.keyEnum() == UnitKey.BOA_VIAGEM }.quotaPercent, 0.001)
        assertEquals("2.486.646.014-17", detected.first { it.keyEnum() == UnitKey.CASA_AMARELA }.ucFormatted)
        assertEquals(45.0, detected.first { it.keyEnum() == UnitKey.CASA_AMARELA }.quotaPercent, 0.001)

        val summary = GdiiCalculator.computeCycleSummary(merged.cycle, ws.copy(units = detected))
        assertEquals(1333.00, summary.totalInjectedKwh, 0.001)
        assertEquals(2071.00, summary.totalNetworkConsumptionKwh, 0.001)
        assertEquals(1247.21, summary.totalCompensatedKwh, 0.001)
        assertEquals(823.79, summary.totalResidualBilledKwh, 0.001)
        assertEquals(85.80, summary.totalBalanceKwh, 0.001)
        assertEquals(1149.75, summary.totalNetSavingsBrl, 0.001)
        assertEquals(218.29, summary.siteDiscountPerPartnerBrl, 0.001)
        assertTrue(summary.chaGrande.hasMeterSwap)

        // Verify exact Microgeneration rateio (1333 - 475.05 = 857.95 surplus -> 10% = 85.80, 45% = 386.08, 45% = 386.08)
        assertTrue(summary.microgenSplit.fromReport)
        assertEquals(857.95, summary.microgenSplit.surplusForRateioKwh, 0.01)
        val cgSplit = summary.microgenSplit.itemFor(UnitKey.CHA_GRANDE)!!
        val bvSplit = summary.microgenSplit.itemFor(UnitKey.BOA_VIAGEM)!!
        val caSplit = summary.microgenSplit.itemFor(UnitKey.CASA_AMARELA)!!
        assertEquals(10.0, cgSplit.quotaPercent, 0.001)
        assertEquals(85.80, cgSplit.expectedSurplusKwh, 0.01)
        assertTrue(cgSplit.matchesQuota)
        assertEquals(45.0, bvSplit.quotaPercent, 0.001)
        assertEquals(386.08, bvSplit.expectedSurplusKwh, 0.01)
        assertEquals(386.08, bvSplit.actualReceivedKwh, 0.01)
        assertTrue(bvSplit.matchesQuota)
        assertEquals(45.0, caSplit.quotaPercent, 0.001)
        assertEquals(386.08, caSplit.expectedSurplusKwh, 0.01)
        assertEquals(386.08, caSplit.actualReceivedKwh, 0.01)
        assertTrue(caSplit.matchesQuota)
    }

    @Test
    fun detectsCustomNonDefaultQuotasFromMicrogenReport() {
        val genericUnits = SeedData.genericTemplateUnits
        val microJson = """
            {
              "documentType": "MICROGENERATION_REPORT",
              "referenceMonth": "01/2027",
              "ucNumber": "000011111111111",
              "injectedKwh": 1000.0,
              "microEntries": [
                {"ucNumber": "000011111111111", "compensatedKwh": 200.0, "balanceKwh": 160.0, "quotaPercent": 20.0},
                {"ucNumber": "000022222222222", "compensatedKwh": 240.0, "balanceKwh": 0.0, "quotaPercent": 30.0},
                {"ucNumber": "000033333333333", "compensatedKwh": 400.0, "balanceKwh": 0.0, "quotaPercent": 50.0}
              ]
            }
        """.trimIndent()
        val dMr = extractor.parseExtractedJson("micro.pdf", "h_m", microJson, genericUnits) as ExtractedDocument.MicrogenDoc
        val vm = ImportViewModel(extractor)
        val merged = vm.mergeExtractedIntoDraft(listOf(dMr), emptyList(), genericUnits)
        val detected = merged.detectedUnits!!
        assertEquals(20.0, detected.first { it.keyEnum() == UnitKey.CHA_GRANDE }.quotaPercent, 0.001)
        assertEquals(30.0, detected.first { it.keyEnum() == UnitKey.BOA_VIAGEM }.quotaPercent, 0.001)
        assertEquals(50.0, detected.first { it.keyEnum() == UnitKey.CASA_AMARELA }.quotaPercent, 0.001)
    }

    @Test
    fun safeJsonHandlesNullStringsAndPtBrNumericStrings() {
        val raw = """
            {
              "documentType": "DANFE_BILL",
              "referenceMonth": "12/2026",
              "ucNumber": "123.456.789-00",
              "invoiceNumber": null,
              "invoiceAccessKey": "null",
              "compensatedKwh": "386,08",
              "tusdGdiiValueBrl": "81,36"
            }
        """.trimIndent()
        val doc = extractor.parseExtractedJson("test.pdf", "h1", raw, SeedData.genericTemplateUnits) as ExtractedDocument.BillDoc
        assertEquals("", doc.bill.invoiceNumber)
        assertEquals("", doc.bill.invoiceAccessKey)
        assertEquals(386.08, doc.bill.compensatedKwh, 0.001)
        assertEquals(81.36, doc.bill.tusdGdiiValueBrl, 0.001)
    }

    @Test
    fun b1ResidentialBillWithMisreadSceeExcedenteNeverMapsToGeneratorSlot() {
        val genericUnits = SeedData.genericTemplateUnits
        // Reproduces exact bug from screenshot: Boa Viagem Ap-42 (B1 Residencial) where AI mistakenly
        // put "SCEE. Excedente 386,0775 kWh" into injectedKwh and set unitRole = "GENERATOR".
        val misreadBvJson = """
            {
              "documentType": "DANFE_BILL",
              "referenceMonth": "12/2026",
              "ucNumber": "2.056.915.014-59",
              "unitLabel": "Boa Viagem - Ap-42",
              "tariffClass": "B1 RESIDENCIAL -RESIDENCIAL",
              "supplyType": "Conv. Monômia - Monofásico",
              "unitRole": "GENERATOR",
              "invoiceNumber": "441593763",
              "meters": [
                {"meterNumber": "C30791", "previousReading": 3816.0, "currentReading": 4542.0, "constant": 1.0}
              ],
              "networkConsumptionKwh": 726.0,
              "compensatedKwh": 386.08,
              "residualBilledKwh": 339.92,
              "injectedKwh": 386.0775,
              "tusdUnitPriceWithTax": 0.72238284,
              "teUnitPriceWithTax": 0.40920257,
              "tusdGdiiValueBrl": 81.36,
              "totalItemsBrl": 515.94,
              "boletoTotalBrl": 0.0
            }
        """.trimIndent()

        val doc = extractor.parseExtractedJson(
            fileName = "downloadfile__4__d5bfdd27.pdf",
            fileHash = "hash_bv_only",
            rawJson = misreadBvJson,
            units = genericUnits
        ) as ExtractedDocument.BillDoc

        assertEquals(0.0, doc.bill.injectedKwh, 0.001)
        assertEquals("BENEFICIARY", doc.suggestedRole)

        val vm = ImportViewModel(extractor)
        val merged = vm.mergeExtractedIntoDraft(listOf(doc), emptyList(), genericUnits)
        assertEquals(UnitKey.BOA_VIAGEM, merged.firstReceivedUnit)
        assertEquals("441593763", merged.cycle.billFor(UnitKey.BOA_VIAGEM)?.invoiceNumber)
        assertEquals("", merged.cycle.billFor(UnitKey.CHA_GRANDE)?.invoiceNumber)
        val detected = merged.detectedUnits!!
        assertEquals("2.056.915.014-59", detected.first { it.keyEnum() == UnitKey.BOA_VIAGEM }.ucFormatted)
        assertEquals("Boa Viagem - Ap-42", detected.first { it.keyEnum() == UnitKey.BOA_VIAGEM }.displayName)
        assertEquals(45.0, detected.first { it.keyEnum() == UnitKey.BOA_VIAGEM }.quotaPercent, 0.001)
        assertEquals("Unidade Geradora", detected.first { it.keyEnum() == UnitKey.CHA_GRANDE }.displayName)
    }

    @Test
    fun parsesBatchJsonForFourPdfsInOnePass() {
        val genericUnits = SeedData.genericTemplateUnits
        val pdfs = listOf(
            com.example.data.ai.PdfInput("downloadfile__6__8ea37da5.pdf", byteArrayOf(1), "h_ca"),
            com.example.data.ai.PdfInput("downloadfile__4__d5bfdd27.pdf", byteArrayOf(2), "h_bv"),
            com.example.data.ai.PdfInput("downloadfile__5__b0281b4a.pdf", byteArrayOf(3), "h_cg"),
            com.example.data.ai.PdfInput("DOC-20261216-WA0007_91abb19f.pdf", byteArrayOf(4), "h_mr")
        )
        val batchJson = """
            {
              "documents": [
                {"fileIndex": 0, "documentType": "DANFE_BILL", "referenceMonth": "12/2026", "ucNumber": "2.486.646.014-17", "tariffClass": "B1 RESIDENCIAL", "unitRole": "BENEFICIARY", "invoiceNumber": "443702406", "compensatedKwh": 386.08, "networkConsumptionKwh": 858.0},
                {"fileIndex": 1, "documentType": "DANFE_BILL", "referenceMonth": "12/2026", "ucNumber": "2.056.915.014-59", "tariffClass": "B1 RESIDENCIAL", "unitRole": "BENEFICIARY", "invoiceNumber": "441593763", "compensatedKwh": 386.08, "networkConsumptionKwh": 726.0},
                {"fileIndex": 2, "documentType": "DANFE_BILL", "referenceMonth": "12/2026", "ucNumber": "695.351.014-30", "tariffClass": "B2 RURAL", "unitRole": "GENERATOR", "invoiceNumber": "441548353", "compensatedKwh": 475.05, "injectedKwh": 1333.0, "networkConsumptionKwh": 487.0},
                {"fileIndex": 3, "documentType": "MICROGENERATION_REPORT", "referenceMonth": "dezembro de 2026", "ucNumber": "000069535101430", "injectedKwh": 1333.0, "microEntries": [
                  {"ucNumber": "000069535101430", "compensatedKwh": 475.05, "balanceKwh": 85.8, "quotaPercent": 10.0},
                  {"ucNumber": "000205691501459", "compensatedKwh": 386.08, "balanceKwh": 0.0, "quotaPercent": 45.0},
                  {"ucNumber": "000248664601417", "compensatedKwh": 0.0, "balanceKwh": 386.08, "quotaPercent": 45.0}
                ]}
              ]
            }
        """.trimIndent()

        val parsed = extractor.parseBatchJson(batchJson, pdfs, genericUnits)
        assertEquals(4, parsed.size)
        assertEquals("h_ca", parsed[0]?.fileHash)
        assertEquals("h_bv", parsed[1]?.fileHash)
        assertEquals("h_cg", parsed[2]?.fileHash)
        assertEquals("h_mr", parsed[3]?.fileHash)
        assertTrue(parsed[3] is ExtractedDocument.MicrogenDoc)
    }

    @Test
    fun transientClassificationRetriesIoAndBlocksAppCheck() {
        assertTrue(extractor.isTransientAiFailure(java.io.IOException("Connection reset by peer")))
        assertTrue(!extractor.isTransientAiFailure(RuntimeException("Firebase App Check token rejected (403)")))
    }

    @Test
    fun selfHealsCorruptedWorkspaceWhereBeneficiaryStoleGeneratorSlot() {
        // Simulate earlier corrupted workspace where Boa Viagem's UC was wrongly stored in CHA_GRANDE
        val corruptedUnits = SeedData.genericTemplateUnits.map { u ->
            if (u.keyEnum() == UnitKey.CHA_GRANDE) {
                u.copy(displayName = "Boa Viagem - Ap-42", ucFormatted = "2.056.915.014-59")
            } else u
        }

        val cgJson = """
            {
              "documentType": "DANFE_BILL",
              "referenceMonth": "12/2026",
              "ucNumber": "695.351.014-30",
              "unitLabel": "Chã Grande — Sítio",
              "tariffClass": "B2 RURAL - AGROPECUÁRIA RURAL",
              "unitRole": "GENERATOR",
              "invoiceNumber": "441548353",
              "networkConsumptionKwh": 487.0,
              "compensatedKwh": 475.05,
              "injectedKwh": 1333.0
            }
        """.trimIndent()
        val bvJson = """
            {
              "documentType": "DANFE_BILL",
              "referenceMonth": "12/2026",
              "ucNumber": "2.056.915.014-59",
              "unitLabel": "Boa Viagem — Ap-42",
              "tariffClass": "B1 RESIDENCIAL",
              "unitRole": "BENEFICIARY",
              "invoiceNumber": "441593763",
              "networkConsumptionKwh": 726.0,
              "compensatedKwh": 386.08,
              "injectedKwh": 0.0
            }
        """.trimIndent()

        val dCg = extractor.parseExtractedJson("a.pdf", "h1", cgJson, corruptedUnits)
        val dBv = extractor.parseExtractedJson("b.pdf", "h2", bvJson, corruptedUnits)

        val vm = ImportViewModel(extractor)
        val merged = vm.mergeExtractedIntoDraft(listOf(dBv, dCg), emptyList(), corruptedUnits)

        assertEquals("441548353", merged.cycle.billFor(UnitKey.CHA_GRANDE)?.invoiceNumber)
        assertEquals("441593763", merged.cycle.billFor(UnitKey.BOA_VIAGEM)?.invoiceNumber)
        assertEquals(1333.0, merged.cycle.totalInjectedKwh, 0.001)
        val healed = merged.detectedUnits!!
        assertEquals("695.351.014-30", healed.first { it.keyEnum() == UnitKey.CHA_GRANDE }.ucFormatted)
        assertEquals("Chã Grande — Sítio", healed.first { it.keyEnum() == UnitKey.CHA_GRANDE }.displayName)
        assertEquals("2.056.915.014-59", healed.first { it.keyEnum() == UnitKey.BOA_VIAGEM }.ucFormatted)
    }
}


