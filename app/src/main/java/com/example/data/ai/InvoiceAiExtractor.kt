package com.example.data.ai

import android.util.Log
import com.example.data.model.ConsumerUnit
import com.example.data.model.MeterReading
import com.example.data.model.MicrogenReport
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import com.example.domain.DuplicateGuard
import com.example.domain.Formatters
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import kotlin.math.abs

private const val TAG = "InvoiceAiExtractor"
private const val SINGLE_PRIMARY_TIMEOUT_MS = 30_000L
private const val SINGLE_FALLBACK_TIMEOUT_MS = 40_000L
private const val BATCH_PRIMARY_TIMEOUT_MS = 45_000L
private const val BATCH_FALLBACK_TIMEOUT_MS = 55_000L
private const val MAX_SINGLE_PDF_BYTES = 20 * 1024 * 1024
private const val MAX_BATCH_TOTAL_BYTES = 15 * 1024 * 1024
private const val SEQUENTIAL_PACING_DELAY_MS = 700L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|500|502|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val NON_TRANSIENT_ERROR_PHRASES = listOf(
    "app check",
    "appcheck",
    "attestation",
    "permission_denied",
    "unauthenticated",
    "invalid_argument",
    "api key not valid",
)
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "connection reset",
    "timeout",
    "eof",
    "stream",
    "internal",
)

data class PdfInput(
    val fileName: String,
    val bytes: ByteArray,
    val fileHash: String = DuplicateGuard.sha256Hex(bytes)
)

data class MicroEntryRaw(
    val ucNumber: String,
    val consumedKwh: Double = 0.0,
    val compensatedKwh: Double,
    val balanceKwh: Double,
    val quotaPercent: Double
)

data class BatchExtractionResult(
    val documents: List<ExtractedDocument>,
    val failures: List<String>
)

sealed interface ExtractedDocument {
    val fileName: String
    val fileHash: String

    data class BillDoc(
        override val fileName: String,
        override val fileHash: String,
        val ucNumber: String,
        val clientCode: String = "",
        val address: String = "",
        val unitLabel: String = "",
        val tariffClass: String,
        val supplyType: String = "",
        val unitKey: UnitKey?,
        val suggestedRole: String,
        val referenceMonth: String,
        val bill: UnitBill
    ) : ExtractedDocument

    data class MicrogenDoc(
        override val fileName: String,
        override val fileHash: String,
        val referenceMonth: String,
        val generatorUc: String,
        val entries: List<MicroEntryRaw>,
        val report: MicrogenReport
    ) : ExtractedDocument
}

class InvoiceAiExtractor {

    private val meterSchema = Schema.obj(
        properties = mapOf(
            "meterNumber" to Schema.string(description = "Numero do medidor"),
            "previousReading" to Schema.double(description = "Leitura anterior"),
            "currentReading" to Schema.double(description = "Leitura atual"),
            "constant" to Schema.double(description = "Constante multiplicacao (padrao 1)"),
            "replacedDate" to Schema.string(description = "Data de substituicao DD/MM/AAAA se houve troca")
        ),
        optionalProperties = listOf("replacedDate", "constant")
    )

    private val microEntrySchema = Schema.obj(
        properties = mapOf(
            "ucNumber" to Schema.string(description = "UC (digitos)"),
            "consumedKwh" to Schema.double(description = "Energia consumida da tabela Consumo (kWh)"),
            "compensatedKwh" to Schema.double(description = "Energia compensada/utilizada kWh (Utiliz.)"),
            "balanceKwh" to Schema.double(description = "Saldo restante acumulado kWh (Rest.)"),
            "quotaPercent" to Schema.double(description = "Percentual de compensacao (%)")
        ),
        optionalProperties = listOf("consumedKwh", "compensatedKwh", "balanceKwh", "quotaPercent")
    )

    private val extractionProperties: Map<String, Schema> = mapOf(
        "documentType" to Schema.enumeration(
            values = listOf("DANFE_BILL", "MICROGENERATION_REPORT", "UNKNOWN"),
            description = "Tipo do PDF"
        ),
        "referenceMonth" to Schema.string(description = "Referencia MM/AAAA"),
        "ucNumber" to Schema.string(description = "Numero da UC"),
        "clientCode" to Schema.string(description = "Codigo do cliente ou debito em conta"),
        "address" to Schema.string(description = "Endereco da unidade consumidora"),
        "unitLabel" to Schema.string(description = "Nome curto do bairro/local da UC (ex: Cha Grande, Boa Viagem Ap-42)"),
        "tariffClass" to Schema.string(description = "Classificacao ex: B2 Rural ou B1 Residencial"),
        "supplyType" to Schema.string(description = "Tipo de fornecimento ex: Conv. Monomia - Monofasico ou Trifasico"),
        "unitRole" to Schema.enumeration(
            values = listOf("GENERATOR", "BENEFICIARY", "UNKNOWN"),
            description = "GENERATOR somente se tiver MMGD energia injetada ou B2 Rural; BENEFICIARY se for B1 Residencial consumidora (mesmo com SCEE Excedente)"
        ),
        "invoiceNumber" to Schema.string(description = "Numero da nota fiscal"),
        "invoiceAccessKey" to Schema.string(description = "Chave de acesso NF3-e (44 digitos)"),
        "previousReadingDate" to Schema.string(description = "Leitura anterior DD/MM/AAAA"),
        "currentReadingDate" to Schema.string(description = "Leitura atual DD/MM/AAAA"),
        "nextReadingDate" to Schema.string(description = "Proxima leitura DD/MM/AAAA"),
        "dueDate" to Schema.string(description = "Vencimento DD/MM/AAAA"),
        "daysInCycle" to Schema.integer(description = "Numero de dias do ciclo"),
        "meters" to Schema.array(items = meterSchema, description = "Todos os medidores da fatura"),
        "networkConsumptionKwh" to Schema.double(description = "Consumo total da rede (soma de (atual-anterior)*constante)"),
        "compensatedKwh" to Schema.double(description = "Soma absoluta das funcoes CAT em kWh"),
        "residualBilledKwh" to Schema.double(description = "Quantidade residual faturada em Consumo-TUSD kWh"),
        "injectedKwh" to Schema.double(description = "Somente MMGD Energia injetada no mes kWh (0 para beneficiarias SCEE Excedente)"),
        "sceeSurplusKwh" to Schema.double(description = "Beneficiarias: valor de SCEE. Excedente X kWh em INFORMACOES IMPORTANTES"),
        "creditsUsedKwh" to Schema.double(description = "Beneficiarias: valor de creditos utilizados X kWh em INFORMACOES IMPORTANTES"),
        "generatorSurplusBeforeRateioKwh" to Schema.double(description = "Geradora: Saldo para o proximo ciclo da linha MMGD (excedente antes do rateio)"),
        "previousMonthBalanceKwh" to Schema.double(description = "Relatorio Microgeracao: coluna Saldo Mes Ant. na tabela Injetado"),
        "injectedAccumulatedKwh" to Schema.double(description = "Relatorio Microgeracao: coluna Injetado Acum. na tabela Injetado"),
        "balanceNextCycleKwh" to Schema.double(description = "Saldo para proximo ciclo kWh"),
        "creditExpirationMonth" to Schema.string(description = "Expiracao de creditos MM/AAAA"),
        "tusdUnitPriceWithTax" to Schema.double(description = "Preco unit. com trib. Consumo-TUSD"),
        "teUnitPriceWithTax" to Schema.double(description = "Preco unit. com trib. Consumo-TE"),
        "tusdBilledValueBrl" to Schema.double(description = "Valor R$ Consumo-TUSD"),
        "teBilledValueBrl" to Schema.double(description = "Valor R$ Consumo-TE"),
        "tusdGdiiValueBrl" to Schema.double(description = "Valor R$ TUSD GDII com trib. (Fio B)"),
        "publicLightingBrl" to Schema.double(description = "Valor R$ Ilum. Pub. Municipal"),
        "icmsCdeBrl" to Schema.double(description = "Valor R$ ICMS-CDE"),
        "penaltyBrl" to Schema.double(description = "Valor R$ Multa"),
        "interestBrl" to Schema.double(description = "Valor R$ Juros"),
        "otherAdjustmentsBrl" to Schema.double(description = "Outros ajustes fora do calculo solar R$"),
        "totalItemsBrl" to Schema.double(description = "Total da tabela ITENS DA FATURA R$"),
        "boletoTotalBrl" to Schema.double(description = "TOTAL A PAGAR do boleto R$"),
        "microPeriodLabel" to Schema.string(description = "Periodo do relatorio de microgeracao"),
        "microEntries" to Schema.array(items = microEntrySchema, description = "Todas as UCs do relatorio com consumo, utilizado, saldo e % de compensacao")
    )

    private val extractionOptionalProperties = listOf(
        "ucNumber", "clientCode", "address", "unitLabel", "tariffClass", "supplyType", "unitRole",
        "invoiceNumber", "invoiceAccessKey",
        "previousReadingDate", "currentReadingDate", "nextReadingDate", "dueDate", "daysInCycle",
        "meters", "networkConsumptionKwh", "compensatedKwh", "residualBilledKwh",
        "injectedKwh", "sceeSurplusKwh", "creditsUsedKwh", "generatorSurplusBeforeRateioKwh",
        "previousMonthBalanceKwh", "injectedAccumulatedKwh",
        "balanceNextCycleKwh", "creditExpirationMonth",
        "tusdUnitPriceWithTax", "teUnitPriceWithTax", "tusdBilledValueBrl", "teBilledValueBrl",
        "tusdGdiiValueBrl", "publicLightingBrl", "icmsCdeBrl", "penaltyBrl", "interestBrl",
        "otherAdjustmentsBrl", "totalItemsBrl", "boletoTotalBrl",
        "microPeriodLabel", "microEntries"
    )

    // Lean schema without redundant nullable flags on optionalProperties to avoid HTTP 400 / slow decoding.
    private val extractionSchema = Schema.obj(
        properties = extractionProperties,
        optionalProperties = extractionOptionalProperties
    )

    private val batchDocumentSchema = Schema.obj(
        properties = extractionProperties + (
            "fileIndex" to Schema.integer(description = "Indice 0..N-1 do PDF na lista enviada")
            ),
        optionalProperties = extractionOptionalProperties
    )

    private val batchSchema = Schema.obj(
        properties = mapOf(
            "documents" to Schema.array(
                items = batchDocumentSchema,
                description = "Um objeto extraido para cada PDF enviado, identificado por fileIndex"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel, schema: Schema) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, extractionSchema)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, extractionSchema)
        )
    }

    private val primaryBatchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, batchSchema)
        )
    }

    private val fallbackBatchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, batchSchema)
        )
    }

    private class EmptyModelResponseException(message: String) : RuntimeException(message)

    private fun causeChain(t: Throwable): List<Throwable> {
        val list = mutableListOf<Throwable>()
        var current: Throwable? = t
        var depth = 0
        while (current != null && depth < 8 && current !in list) {
            list += current
            current = current.cause
            depth++
        }
        return list
    }

    private fun combinedCauseText(t: Throwable): String =
        causeChain(t).joinToString(" | ") { "${it::class.simpleName}: ${it.message.orEmpty()}" }.lowercase()

    private fun isNonTransientClientError(e: Throwable): Boolean {
        val full = combinedCauseText(e)
        return NON_TRANSIENT_ERROR_PHRASES.any { it in full } ||
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(full)
    }

    internal fun isTransientAiFailure(e: Exception): Boolean {
        if (isNonTransientClientError(e)) return false
        if (e is RequestTimeoutException ||
            e is QuotaExceededException ||
            e is ResponseStoppedException ||
            e is EmptyModelResponseException ||
            e is IOException ||
            e is JSONException ||
            e is UnknownException
        ) {
            return true
        }
        val full = combinedCauseText(e)
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(full) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in full }
        }
        if (e is FirebaseAIException) {
            return causeChain(e).any { it is IOException } ||
                TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(full) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in full }
        }
        return false
    }

    private suspend fun collectStreamText(model: GenerativeModel, prompt: Content, label: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) buffer.append(delta)
        }
        val text = buffer.toString().trim()
        if (text.isEmpty()) {
            throw EmptyModelResponseException("Resposta vazia do modelo para $label.")
        }
        return text
    }

    private suspend fun collectUnaryText(model: GenerativeModel, prompt: Content, label: String): String {
        val response = model.generateContent(prompt)
        val text = response.text?.trim().orEmpty()
        if (text.isEmpty()) {
            throw EmptyModelResponseException("Resposta vazia (unária) do modelo para $label.")
        }
        return text
    }

    private suspend fun executeWithFailover(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        label: String
    ): String {
        // Attempt 1: primary model (gemini-4-hydrogen, streaming)
        try {
            return withTimeout(primaryTimeoutMs) { collectStreamText(primary, prompt, label) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary stream timed out (${primaryTimeoutMs}ms) for $label; failing back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary stream failed for $label (${combinedCauseText(e)}); failing back", e)
        }

        delay(450L)

        // Attempt 2: fallback model (gemini-3.5-flash-lite, streaming)
        try {
            return withTimeout(fallbackTimeoutMs) { collectStreamText(fallback, prompt, label) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Fallback stream timed out (${fallbackTimeoutMs}ms) for $label; retrying unary", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Fallback stream failed for $label (${combinedCauseText(e)}); retrying unary", e)
        }

        delay(900L)

        // Attempt 3: fallback model via unary generateContent (bypasses SSE streaming parser issues)
        return withTimeout(fallbackTimeoutMs) { collectUnaryText(fallback, prompt, label) }
    }

    private fun buildUnitsSection(units: List<ConsumerUnit>): String {
        val configuredHints = units
            .filter { u -> !Formatters.isPlaceholderUc(u.ucFormatted) }
            .joinToString("\n") {
                "- ${it.unitKey}: UC ${it.ucFormatted} (micro: ${it.ucMicrogen}) — ${it.displayName}"
            }
        return if (configuredHints.isNotBlank()) {
            "Unidades cadastradas:\n$configuredHints"
        } else {
            "As unidades ainda não possuem UC configurada. Identifique unitRole corretamente."
        }
    }

    private fun extractionRulesPrompt(unitsSection: String): String =
        """
        Extraia os dados dos PDFs da Neoenergia Pernambuco (use ponto decimal no JSON, sem R$).
        $unitsSection

        Regras exatas para Neoenergia PE:
        1. documentType: "MICROGENERATION_REPORT" se contiver "Faturamento Microgeração", senao "DANFE_BILL".
        2. DANFE_BILL:
           - referenceMonth: MM/AAAA. ucNumber: numero da UC exatamente como impresso.
           - clientCode: codigo de debito em conta / cliente. address: endereco resumido da unidade. unitLabel: nome curto do bairro/apartamento (ex: "Chã Grande — Sítio", "Boa Viagem — Ap-42", "Casa Amarela — Ap-702").
           - tariffClass: campo CLASSIFICACAO (ex: "B1 RESIDENCIAL" ou "B2 RURAL"). supplyType: campo TIPO DE FORNECIMENTO.
           - invoiceNumber: numero da nota fiscal (ex: 441593763). invoiceAccessKey: 44 digitos da chave NF3-e sem espacos.
           - ATENCAO CRITICA INFORMACOES IMPORTANTES (unitRole, injectedKwh, SCEE e MMGD):
             * Beneficiarias (B1 Residencial): a frase "SCEE. Excedente X kWh e creditos utilizados Y kWh. Saldo para o proximo ciclo Z kWh" significa: injectedKwh = 0, unitRole = "BENEFICIARY", sceeSurplusKwh = X, creditsUsedKwh = Y, balanceNextCycleKwh = Z.
             * Geradora (MMGD / B2 Rural): a frase "MMGD. Energia injetada no mes X kWh. Saldo para o proximo ciclo Y kWh" significa: unitRole = "GENERATOR", injectedKwh = X, generatorSurplusBeforeRateioKwh = Y, balanceNextCycleKwh = Y.
           - meters: liste TODOS os medidores da tabela (suporta troca de medidor com 2+ linhas).
           - ATENCAO: na coluna CONSUMO da tabela de medidores vem apenas o residual; portanto calcule networkConsumptionKwh = SOMA de (currentReading - previousReading) * constant de todos os medidores.
           - compensatedKwh: em INFORMACOES IMPORTANTES, some TODOS os ajustes "CAT de -X kWh" em valor absoluto positivo (ex: 214.05 + 261 = 475.05).
           - residualBilledKwh: quantidade faturada na linha Consumo-TUSD (kWh).
           - tusdUnitPriceWithTax e teUnitPriceWithTax: coluna "PRECO UNIT. COM TRIB.(R$)" com todas as casas decimais.
           - tusdGdiiValueBrl: valor R$ da linha "TUSD GDII com trib.".
           - Extras separados: publicLightingBrl (Ilum. Pub. Municipal), icmsCdeBrl (ICMS-CDE), penaltyBrl (Multa), interestBrl (Juros).
           - totalItemsBrl: soma da coluna TOTAL em ITENS DA FATURA. boletoTotalBrl: TOTAL A PAGAR (pode ser 0.00).
        3. MICROGENERATION_REPORT:
           - referenceMonth: MM/AAAA (ex: dezembro de 2026 -> 12/2026). microPeriodLabel: periodo impresso.
           - injectedKwh: coluna Injetado da tabela Injetado. previousMonthBalanceKwh: coluna Saldo Mes Ant. injectedAccumulatedKwh: coluna Injetado Acum.
           - creditExpirationMonth: data de expiracao MM/AAAA (CICLO DE FATURAMENTO A EXPIRAR ou coluna Expira, ex: 01/2032).
           - ucNumber: UC da tabela Injetado (geradora).
           - microEntries: OBRIGATORIO ler TODAS AS PAGINAS — junte a pagina 1 (tabela Consumo: consumedKwh=Consumo, compensatedKwh=Utiliz., balanceKwh=Rest.) com a pagina 2 (RESUMO DO SALDO DE CREDITO POR UNIDADE: quotaPercent="% DE COMPENSACAO" ex 10, 45, 45 e balanceKwh="SALDO DE CREDITO ACUMULADO"). Inclua todas as UCs da pagina 2 mesmo se nao aparecerem na tabela Consumo da pagina 1.
        """.trimIndent()

    /**
     * Extracts 1..4 PDFs efficiently: when 2+ PDFs fit within 15 MB combined, sends them in a
     * single multi-PDF batch call (1 API request instead of N burst requests) and automatically
     * falls back to staggered per-file extraction for any missing or failed documents.
     */
    suspend fun extractDocumentsBatch(
        pdfs: List<PdfInput>,
        units: List<ConsumerUnit>,
        onProgress: (label: String, index: Int, total: Int) -> Unit = { _, _, _ -> }
    ): BatchExtractionResult {
        if (pdfs.isEmpty()) return BatchExtractionResult(emptyList(), emptyList())

        val validPdfs = mutableListOf<PdfInput>()
        val failures = mutableListOf<String>()
        for (pdf in pdfs) {
            when {
                pdf.bytes.isEmpty() -> failures += "${pdf.fileName}: arquivo vazio."
                pdf.bytes.size > MAX_SINGLE_PDF_BYTES -> failures += "${pdf.fileName}: ultrapassa o limite de 20 MB."
                else -> validPdfs += pdf
            }
        }
        if (validPdfs.isEmpty()) return BatchExtractionResult(emptyList(), failures)

        val extractedByIndex = linkedMapOf<Int, ExtractedDocument>()
        val totalBytes = validPdfs.sumOf { it.bytes.size }

        if (validPdfs.size >= 2 && totalBytes <= MAX_BATCH_TOTAL_BYTES) {
            onProgress("Analisando ${validPdfs.size} PDFs em lote…", 1, validPdfs.size)
            val unitsSection = buildUnitsSection(units)
            val batchPrompt = content {
                text(
                    """
                    ${extractionRulesPrompt(unitsSection)}

                    IMPORTANTE (LOTE DE ${validPdfs.size} PDFs):
                    Retorne exatamente ${validPdfs.size} itens no array "documents", um para cada PDF abaixo, preenchendo "fileIndex" com o indice inteiro correspondente (0 a ${validPdfs.size - 1}).
                    """.trimIndent()
                )
                validPdfs.forEachIndexed { idx, pdf ->
                    text("PDF fileIndex=$idx | arquivo=${pdf.fileName}")
                    inlineData(pdf.bytes, "application/pdf")
                }
            }

            try {
                val rawBatchJson = executeWithFailover(
                    primary = primaryBatchModel,
                    fallback = fallbackBatchModel,
                    prompt = batchPrompt,
                    primaryTimeoutMs = BATCH_PRIMARY_TIMEOUT_MS,
                    fallbackTimeoutMs = BATCH_FALLBACK_TIMEOUT_MS,
                    label = "lote (${validPdfs.size} PDFs)"
                )
                val parsed = parseBatchJson(rawBatchJson, validPdfs, units)
                extractedByIndex.putAll(parsed)
                Log.i(TAG, "Batch extraction parsed ${parsed.size}/${validPdfs.size} documents in 1 request.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNonTransientClientError(e)) {
                    // Fail fast on App Check / 400 / 401 / 403 rather than hammering per-file
                    failures += formatFriendlyError("Lote de PDFs", e)
                    return BatchExtractionResult(emptyList(), failures)
                }
                Log.w(TAG, "Batch extraction fell back to per-file mode: ${combinedCauseText(e)}")
            }
        }

        // Extract any remaining PDFs individually with polite pacing
        val remainingIndices = validPdfs.indices.filter { it !in extractedByIndex }
        remainingIndices.forEachIndexed { step, originalIdx ->
            val pdf = validPdfs[originalIdx]
            if (step > 0) delay(SEQUENTIAL_PACING_DELAY_MS)
            onProgress(pdf.fileName, originalIdx + 1, validPdfs.size)
            try {
                extractedByIndex[originalIdx] = extractDocument(pdf, units)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Per-file extraction failed for ${pdf.fileName}: ${combinedCauseText(e)}", e)
                failures += e.localizedMessage ?: formatFriendlyError(pdf.fileName, e)
            }
        }

        val orderedDocs = validPdfs.indices.mapNotNull { extractedByIndex[it] }
        return BatchExtractionResult(orderedDocs, failures)
    }

    suspend fun extractDocument(
        pdf: PdfInput,
        units: List<ConsumerUnit>
    ): ExtractedDocument {
        require(pdf.bytes.isNotEmpty()) {
            "O arquivo ${pdf.fileName} está vazio."
        }
        require(pdf.bytes.size <= MAX_SINGLE_PDF_BYTES) {
            "O arquivo ${pdf.fileName} ultrapassa o limite de 20 MB."
        }

        val unitsSection = buildUnitsSection(units)
        val prompt = content {
            inlineData(pdf.bytes, "application/pdf")
            text(extractionRulesPrompt(unitsSection))
        }

        val rawJson = try {
            executeWithFailover(
                primary = primaryModel,
                fallback = fallbackModel,
                prompt = prompt,
                primaryTimeoutMs = SINGLE_PRIMARY_TIMEOUT_MS,
                fallbackTimeoutMs = SINGLE_FALLBACK_TIMEOUT_MS,
                label = pdf.fileName
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI extraction failed for ${pdf.fileName}: ${combinedCauseText(e)}", e)
            throw IllegalStateException(formatFriendlyError(pdf.fileName, e), e)
        }

        return try {
            parseExtractedJson(pdf.fileName, pdf.fileHash, rawJson, units)
        } catch (e: JSONException) {
            Log.e(TAG, "Invalid JSON for ${pdf.fileName} (len=${rawJson.length}): ${e.message}", e)
            throw IllegalStateException(
                "A IA retornou dados incompletos para ${pdf.fileName}. Tente enviar novamente.",
                e
            )
        }
    }

    internal fun parseBatchJson(
        rawJson: String,
        pdfs: List<PdfInput>,
        units: List<ConsumerUnit>
    ): Map<Int, ExtractedDocument> {
        val root = JSONObject(rawJson.trim())
        val arr = root.optJSONArray("documents") ?: return emptyMap()
        val result = linkedMapOf<Int, ExtractedDocument>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val declaredIdx = item.safeInt("fileIndex", -1)
            val idx = when {
                declaredIdx in pdfs.indices && declaredIdx !in result -> declaredIdx
                i in pdfs.indices && i !in result -> i
                else -> pdfs.indices.firstOrNull { it !in result } ?: continue
            }
            val pdf = pdfs[idx]
            try {
                result[idx] = parseExtractedJsonObject(pdf.fileName, pdf.fileHash, item, units)
            } catch (e: Exception) {
                Log.w(TAG, "Skipping malformed batch item idx=$idx (${pdf.fileName}): ${e.message}")
            }
        }
        return result
    }

    internal fun parseExtractedJson(
        fileName: String,
        fileHash: String,
        rawJson: String,
        units: List<ConsumerUnit>
    ): ExtractedDocument {
        val json = JSONObject(rawJson.trim())
        return parseExtractedJsonObject(fileName, fileHash, json, units)
    }

    private fun parseExtractedJsonObject(
        fileName: String,
        fileHash: String,
        json: JSONObject,
        units: List<ConsumerUnit>
    ): ExtractedDocument {
        val docType = json.safeString("documentType", "UNKNOWN").uppercase()
        val rawRef = json.safeString("referenceMonth")
            .ifBlank { json.safeString("microPeriodLabel") }
        val refMonth = Formatters.normalizeRefMonth(rawRef)

        if (docType == "MICROGENERATION_REPORT") {
            val entriesArr = json.optJSONArray("microEntries")
            val entries = mutableListOf<MicroEntryRaw>()
            var cgCons = 0.0; var cgComp = 0.0; var cgBal = 0.0; var cgPct = 10.0
            var bvCons = 0.0; var bvComp = 0.0; var bvBal = 0.0; var bvPct = 45.0
            var caCons = 0.0; var caComp = 0.0; var caBal = 0.0; var caPct = 45.0

            val generatorUc = json.safeString("ucNumber")

            if (entriesArr != null) {
                for (i in 0 until entriesArr.length()) {
                    val obj = entriesArr.optJSONObject(i) ?: continue
                    val uc = obj.safeString("ucNumber")
                    val cons = obj.safeDouble("consumedKwh")
                    val comp = obj.safeDouble("compensatedKwh")
                    val bal = obj.safeDouble("balanceKwh")
                    val pct = obj.safeDouble("quotaPercent")
                    entries += MicroEntryRaw(
                        ucNumber = uc,
                        consumedKwh = cons,
                        compensatedKwh = comp,
                        balanceKwh = bal,
                        quotaPercent = pct
                    )
                    val matchedKey = matchUnitKey(uc, units)
                    when (matchedKey) {
                        UnitKey.CHA_GRANDE -> {
                            if (cons > 0.0) cgCons = cons
                            if (comp > 0.0) cgComp = comp
                            cgBal = bal
                            if (pct > 0.0) cgPct = pct
                        }
                        UnitKey.BOA_VIAGEM -> {
                            if (cons > 0.0) bvCons = cons
                            if (comp > 0.0) bvComp = comp
                            bvBal = bal
                            if (pct > 0.0) bvPct = pct
                        }
                        UnitKey.CASA_AMARELA -> {
                            if (cons > 0.0) caCons = cons
                            if (comp > 0.0) caComp = comp
                            caBal = bal
                            if (pct > 0.0) caPct = pct
                        }
                        null -> Unit
                    }
                }
            }

            // If user workspace has placeholder UCs, populate report slots by generator UC / lowest quota
            val hasConfiguredMatch = entries.any { matchUnitKey(it.ucNumber, units) != null }
            if (!hasConfiguredMatch && entries.isNotEmpty()) {
                val genDigits = generatorUc.filter { it.isDigit() }.trimStart('0')
                val genEntry = entries.firstOrNull { e ->
                    val ed = e.ucNumber.filter { it.isDigit() }.trimStart('0')
                    genDigits.isNotEmpty() && ed == genDigits
                } ?: entries.minByOrNull { if (it.quotaPercent > 0.0) it.quotaPercent else 999.0 }
                val others = entries.filter { it !== genEntry }
                genEntry?.let {
                    cgCons = it.consumedKwh
                    cgComp = it.compensatedKwh
                    cgBal = it.balanceKwh
                    if (it.quotaPercent > 0.0) cgPct = it.quotaPercent
                }
                others.getOrNull(0)?.let {
                    bvCons = it.consumedKwh
                    bvComp = it.compensatedKwh
                    bvBal = it.balanceKwh
                    if (it.quotaPercent > 0.0) bvPct = it.quotaPercent
                }
                others.getOrNull(1)?.let {
                    caCons = it.consumedKwh
                    caComp = it.compensatedKwh
                    caBal = it.balanceKwh
                    if (it.quotaPercent > 0.0) caPct = it.quotaPercent
                }
            }

            val repInjected = json.safeDouble("injectedKwh")
            val prevBal = json.safeDouble("previousMonthBalanceKwh")
            val injAccum = json.safeDouble("injectedAccumulatedKwh").let {
                if (it > 0.0) it else Formatters.round2(repInjected + prevBal)
            }

            return ExtractedDocument.MicrogenDoc(
                fileName = fileName,
                fileHash = fileHash,
                referenceMonth = refMonth,
                generatorUc = generatorUc,
                entries = entries,
                report = MicrogenReport(
                    periodLabel = json.safeString("microPeriodLabel", refMonth),
                    injectedKwh = repInjected,
                    previousMonthBalanceKwh = prevBal,
                    injectedAccumulatedKwh = injAccum,
                    creditExpirationMonth = Formatters.normalizeRefMonth(json.safeString("creditExpirationMonth")),
                    chaGrandeConsumedKwh = cgCons,
                    chaGrandeCompensatedKwh = cgComp,
                    chaGrandeBalanceKwh = cgBal,
                    chaGrandePct = cgPct,
                    boaViagemConsumedKwh = bvCons,
                    boaViagemCompensatedKwh = bvComp,
                    boaViagemBalanceKwh = bvBal,
                    boaViagemPct = bvPct,
                    casaAmarelaConsumedKwh = caCons,
                    casaAmarelaCompensatedKwh = caComp,
                    casaAmarelaBalanceKwh = caBal,
                    casaAmarelaPct = caPct,
                    sourceFileHash = fileHash,
                    sourceFileName = fileName
                )
            )
        }

        val ucRaw = json.safeString("ucNumber")
        val tariffClass = json.safeString("tariffClass")
        val rawRole = json.safeString("unitRole", "UNKNOWN").uppercase()
        val compensatedKwh = abs(json.safeDouble("compensatedKwh"))
        val rawInjectedKwh = json.safeDouble("injectedKwh")

        // Guard against Neoenergia PE beneficiary DANFEs where "SCEE. Excedente 386,0775 kWh"
        // (received surplus matching compensatedKwh) is mistakenly copied into injectedKwh / GENERATOR.
        val tariffLower = tariffClass.lowercase()
        val isB2OrRural = "b2" in tariffLower || "rural" in tariffLower
        val isB1Residential = "b1" in tariffLower || "residencial" in tariffLower
        val misreadSurplusAsInjected = isB1Residential && !isB2OrRural &&
            compensatedKwh > 0.0 && rawInjectedKwh > 0.0 &&
            abs(rawInjectedKwh - compensatedKwh) <= 1.5
        val injectedKwh = if (misreadSurplusAsInjected) 0.0 else rawInjectedKwh

        val suggestedRole = when {
            isB2OrRural -> "GENERATOR"
            injectedKwh > 0.0 -> "GENERATOR"
            isB1Residential -> "BENEFICIARY"
            rawRole == "GENERATOR" -> "GENERATOR"
            else -> rawRole
        }

        val matchedUnit = matchUnitKey(ucRaw, units)
            ?: inferUnitFromFilename(fileName)

        val metersArr = json.optJSONArray("meters")
        val meters = mutableListOf<MeterReading>()
        if (metersArr != null) {
            for (i in 0 until metersArr.length()) {
                val m = metersArr.optJSONObject(i) ?: continue
                val constant = m.safeDouble("constant", 1.0).let { if (it <= 0.0) 1.0 else it }
                meters += MeterReading(
                    meterNumber = m.safeString("meterNumber"),
                    previousReading = m.safeDouble("previousReading"),
                    currentReading = m.safeDouble("currentReading"),
                    constant = constant,
                    replacedDate = m.safeString("replacedDate")
                )
            }
        }

        var networkKwh = json.safeDouble("networkConsumptionKwh")
        val residualKwh = json.safeDouble("residualBilledKwh")
        val metersSum = Formatters.round2(meters.sumOf { it.consumedKwh() })

        // Neoenergia DANFE meter table shows residual instead of gross consumption (and splits across
        // 2+ rows during a meter swap). Whenever metersSum - compensatedKwh matches residualBilledKwh,
        // metersSum is mathematically proven to be the exact gross network consumption.
        if (metersSum > 0.0) {
            val expectedFromMeters = Formatters.round2(metersSum - compensatedKwh)
            val exactMeterProof = compensatedKwh > 0.0 && abs(expectedFromMeters - residualKwh) <= 1.5
            val aiCopiedResidual = networkKwh <= 0.0 ||
                (compensatedKwh > 0.0 && abs(networkKwh - residualKwh) < 1.0 && abs(expectedFromMeters - residualKwh) < 1.5)
            if (exactMeterProof || (aiCopiedResidual && metersSum > networkKwh)) {
                networkKwh = metersSum
            }
        }
        val effectiveResidual = if (residualKwh > 0.0) residualKwh
        else Formatters.round2((networkKwh - compensatedKwh).coerceAtLeast(0.0))

        val rawBalance = json.safeDouble("balanceNextCycleKwh")
        val rawSceeSurplus = json.safeDouble("sceeSurplusKwh").let {
            when {
                it > 0.0 -> it
                misreadSurplusAsInjected -> rawInjectedKwh
                suggestedRole == "BENEFICIARY" && compensatedKwh > 0.0 -> {
                    val credUsed = json.safeDouble("creditsUsedKwh")
                    Formatters.round2((compensatedKwh - credUsed).coerceAtLeast(0.0))
                }
                else -> 0.0
            }
        }
        val creditsUsed = json.safeDouble("creditsUsedKwh")
        val rawGenPreRateio = json.safeDouble("generatorSurplusBeforeRateioKwh").let {
            when {
                it > 0.0 -> it
                suggestedRole == "GENERATOR" && injectedKwh > 0.0 && rawBalance > 0.0 &&
                    abs(rawBalance - (injectedKwh - compensatedKwh)) <= 2.5 -> rawBalance
                else -> 0.0
            }
        }

        val bill = UnitBill(
            unitKey = (matchedUnit ?: UnitKey.CHA_GRANDE).name,
            previousReadingDate = json.safeString("previousReadingDate"),
            currentReadingDate = json.safeString("currentReadingDate"),
            nextReadingDate = json.safeString("nextReadingDate"),
            dueDate = json.safeString("dueDate"),
            daysInCycle = json.safeInt("daysInCycle", 30).coerceIn(1, 90),
            meters = meters,
            networkConsumptionKwh = networkKwh,
            compensatedKwh = compensatedKwh,
            residualBilledKwh = effectiveResidual,
            injectedKwh = injectedKwh,
            sceeSurplusKwh = rawSceeSurplus,
            creditsUsedKwh = creditsUsed,
            generatorSurplusBeforeRateioKwh = rawGenPreRateio,
            balanceNextCycleKwh = rawBalance,
            creditExpirationMonth = Formatters.normalizeRefMonth(json.safeString("creditExpirationMonth")),
            tusdUnitPriceWithTax = json.safeDouble("tusdUnitPriceWithTax"),
            teUnitPriceWithTax = json.safeDouble("teUnitPriceWithTax"),
            tusdBilledValueBrl = json.safeDouble("tusdBilledValueBrl"),
            teBilledValueBrl = json.safeDouble("teBilledValueBrl"),
            tusdGdiiValueBrl = json.safeDouble("tusdGdiiValueBrl"),
            publicLightingBrl = json.safeDouble("publicLightingBrl"),
            icmsCdeBrl = json.safeDouble("icmsCdeBrl"),
            penaltyBrl = json.safeDouble("penaltyBrl"),
            interestBrl = json.safeDouble("interestBrl"),
            otherAdjustmentsBrl = json.safeDouble("otherAdjustmentsBrl"),
            totalItemsBrl = json.safeDouble("totalItemsBrl"),
            boletoTotalBrl = json.safeDouble("boletoTotalBrl"),
            provisioned = false,
            invoiceNumber = DuplicateGuard.normalizeInvoiceNumber(json.safeString("invoiceNumber")),
            invoiceAccessKey = DuplicateGuard.normalizeAccessKey(json.safeString("invoiceAccessKey")),
            sourceFileHash = fileHash,
            sourceFileName = fileName
        )

        return ExtractedDocument.BillDoc(
            fileName = fileName,
            fileHash = fileHash,
            ucNumber = ucRaw,
            clientCode = json.safeString("clientCode"),
            address = json.safeString("address"),
            unitLabel = json.safeString("unitLabel"),
            tariffClass = tariffClass,
            supplyType = json.safeString("supplyType"),
            unitKey = matchedUnit,
            suggestedRole = suggestedRole,
            referenceMonth = refMonth,
            bill = bill
        )
    }

    private fun matchUnitKey(rawUc: String, units: List<ConsumerUnit>): UnitKey? {
        if (Formatters.isPlaceholderUc(rawUc)) return null
        val trimmed = rawUc.filter { it.isDigit() }.trimStart('0')
        return units.firstOrNull { u ->
            val u1 = if (Formatters.isPlaceholderUc(u.ucFormatted)) "" else u.ucFormatted.filter { it.isDigit() }.trimStart('0')
            val u2 = if (Formatters.isPlaceholderUc(u.ucMicrogen)) "" else u.ucMicrogen.filter { it.isDigit() }.trimStart('0')
            (u1.isNotEmpty() && (trimmed == u1 || trimmed.endsWith(u1))) ||
                (u2.isNotEmpty() && (trimmed == u2 || trimmed.endsWith(u2)))
        }?.keyEnum()
    }

    private fun inferUnitFromFilename(name: String): UnitKey? {
        val lower = name.lowercase()
        return when {
            "cha" in lower || "sitio" in lower || "sítio" in lower -> UnitKey.CHA_GRANDE
            "boa" in lower || "bv" in lower || "42" in lower -> UnitKey.BOA_VIAGEM
            "casa" in lower || "amarela" in lower || "702" in lower -> UnitKey.CASA_AMARELA
            else -> null
        }
    }

    internal fun formatFriendlyError(fileName: String, e: Exception): String {
        val full = combinedCauseText(e)
        val rootCause = causeChain(e).lastOrNull { it !== e && !it.message.isNullOrBlank() } ?: e.cause
        val rootDetail = rootCause?.let {
            val cls = it::class.simpleName.orEmpty()
            val m = it.message.orEmpty().take(120)
            if (m.isNotBlank()) "$cls: $m" else cls
        }.orEmpty()

        return when {
            "app check" in full || "appcheck" in full || "403" in full || "permission_denied" in full ->
                "$fileName: acesso negado pelo Firebase App Check / permissão (403)."
            e is QuotaExceededException || "429" in full || "quota" in full || "rate limit" in full ->
                "$fileName: limite temporário de requisições da IA atingido (429). Aguarde alguns segundos e tente novamente."
            e is TimeoutCancellationException || e is RequestTimeoutException || "timeout" in full ->
                "$fileName: tempo limite esgotado na leitura com IA. Tente novamente."
            "400" in full || "invalid_argument" in full ->
                "$fileName: requisição recusada pelo modelo (400). (${rootDetail.ifBlank { e.message?.take(120).orEmpty() }})"
            e is UnknownException || e.message.equals("Something unexpected happened.", ignoreCase = true) ->
                if (rootDetail.isNotBlank()) {
                    "$fileName: falha temporária de comunicação com a IA ($rootDetail). Tente novamente."
                } else {
                    "$fileName: falha temporária na resposta da IA. Tente enviar novamente."
                }
            else ->
                "$fileName: ${e.localizedMessage ?: "falha ao extrair dados com IA."}"
        }
    }

    private fun JSONObject.safeString(key: String, fallback: String = ""): String {
        if (!has(key) || isNull(key)) return fallback
        val v = optString(key, fallback).trim()
        return if (v.equals("null", ignoreCase = true)) fallback else v
    }

    private fun JSONObject.safeDouble(key: String, fallback: Double = 0.0): Double {
        if (!has(key) || isNull(key)) return fallback
        val raw = opt(key) ?: return fallback
        return when (raw) {
            is Number -> raw.toDouble().let { if (it.isFinite()) it else fallback }
            is String -> Formatters.parsePtBrDouble(raw).let { if (it.isFinite()) it else fallback }
            else -> fallback
        }
    }

    private fun JSONObject.safeInt(key: String, fallback: Int = 0): Int {
        if (!has(key) || isNull(key)) return fallback
        val raw = opt(key) ?: return fallback
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: Formatters.parsePtBrDouble(raw).toInt()
            else -> fallback
        }
    }
}
