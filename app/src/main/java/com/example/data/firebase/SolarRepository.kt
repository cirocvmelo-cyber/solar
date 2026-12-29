package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AmortizationScope
import com.example.data.model.ConsumerUnit
import com.example.data.model.CycleStatus
import com.example.data.model.MeterReading
import com.example.data.model.MicrogenReport
import com.example.data.model.MonthlyCycle
import com.example.data.model.SeedData
import com.example.data.model.SolarWorkspace
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import com.example.domain.Formatters
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SolarRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Você precisa entrar com sua conta Google para acessar os dados.")

    private fun currentEmailLower(): String? =
        auth.currentUser?.takeIf { it.isEmailVerified }?.email?.lowercase()?.trim()?.takeIf { it.isNotBlank() }

    /** Finds an existing workspace where user is a member or invited, or creates a seeded one. */
    suspend fun ensureWorkspace(): Result<String> {
        var opPath = "workspaces"
        return try {
            val uid = requireUserId()
            // 1. Check workspaces where user is already a member
            val memberSnap = db.collection("workspaces")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            if (!memberSnap.isEmpty) {
                val doc = memberSnap.documents.first()
                return Result.success(doc.id)
            }

            // 2. Check invited workspaces via verified email
            val emailLower = currentEmailLower()
            if (emailLower != null) {
                val invitedSnap = db.collection("workspaces")
                    .whereArrayContains("allowedEmails", emailLower)
                    .get()
                    .await()
                if (!invitedSnap.isEmpty) {
                    val doc = invitedSnap.documents.first()
                    opPath = "workspaces/${doc.id}"
                    val existingMembers = (doc.get("memberUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    if (uid !in existingMembers) {
                        val updatedMembers = (existingMembers + uid).distinct().take(10)
                        db.collection("workspaces").document(doc.id).update(
                            mapOf(
                                "memberUids" to updatedMembers,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        syncCyclesMembership(doc.id, updatedMembers, null)
                    }
                    return Result.success(doc.id)
                }
            }

            // 3. Create brand-new generic workspace (no hardcoded names or demo data)
            val workspaceId = "solar_${uid.take(28)}"
            opPath = "workspaces/$workspaceId"
            val firstName = auth.currentUser?.displayName
                ?.trim()
                ?.substringBefore(" ")
                ?.takeIf { it.isNotBlank() }
                ?: "Sócio 1"
            val wsPayload = mapOf(
                "ownerUid" to uid,
                "memberUids" to listOf(uid),
                "allowedEmails" to emptyList<String>(),
                "partnerCiroName" to firstName,
                "partnerJoaoName" to "Sócio 2",
                "investedAmountBrl" to 0.0,
                "amortizationScope" to AmortizationScope.TOTAL_NET.name,
                "siteMaintenanceQuotaBrl" to 0.0,
                "units" to SeedData.genericTemplateUnits.map { it.toMap() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("workspaces").document(workspaceId).set(wsPayload).await()
            Result.success(workspaceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, opPath)
            Result.failure(e)
        }
    }

    fun observeWorkspace(workspaceId: String): Flow<SolarWorkspace?> = flow {
        val uid = requireUserId()
        val path = "workspaces/$workspaceId"
        emitAll(
            db.collection("workspaces").document(workspaceId)
                .snapshots()
                .map { snap -> if (snap.exists()) parseWorkspace(snap) else null }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCycles(workspaceId: String): Flow<List<MonthlyCycle>> = flow {
        val uid = requireUserId()
        val path = "workspaces/$workspaceId/cycles"
        emitAll(
            db.collection("workspaces").document(workspaceId)
                .collection("cycles")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { parseCycle(it) }
                        .sortedByDescending { it.sortKey }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveCycle(workspace: SolarWorkspace, cycle: MonthlyCycle): Result<Unit> {
        val normalizedRef = Formatters.normalizeRefMonth(cycle.referenceMonth).trim()
        val cycleId = if (Formatters.isValidRefMonth(normalizedRef)) {
            Formatters.refMonthToSortKey(normalizedRef)
        } else {
            cycle.sortKey.ifBlank { cycle.id }.trim()
        }
        val docPath = "workspaces/${workspace.id}/cycles/$cycleId"
        return try {
            val uid = requireUserId()
            require(Formatters.isValidRefMonth(normalizedRef) && cycleId.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) {
                "Mês de referência inválido. Use o formato MM/AAAA."
            }
            val safeInjected = cycle.totalInjectedKwh
                .let { if (it.isFinite()) it.coerceIn(0.0, 1_000_000.0) else 0.0 }
            val safeMembers = workspace.memberUids.ifEmpty { listOf(uid) }.distinct().take(10)
            val safeEmails = workspace.allowedEmails.distinct().take(10)
            val safeBills = cycle.bills.entries.take(5).associate { it.key to it.value }
            val prepared = cycle.copy(
                id = cycleId,
                ownerUid = workspace.ownerUid.ifBlank { uid },
                memberUids = safeMembers,
                allowedEmails = safeEmails,
                referenceMonth = normalizedRef,
                sortKey = cycleId,
                status = CycleStatus.fromRaw(cycle.status).name,
                totalInjectedKwh = safeInjected,
                bills = safeBills,
                auditNote = cycle.auditNote.take(2000)
            )
            val existingDoc = db.collection("workspaces").document(workspace.id)
                .collection("cycles").document(cycleId).get().await()
            saveCycleInternal(workspace.id, prepared, isCreate = !existingDoc.exists())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun saveCycleInternal(
        workspaceId: String,
        cycle: MonthlyCycle,
        isCreate: Boolean
    ) {
        val cycleId = cycle.sortKey
        val docRef = db.collection("workspaces").document(workspaceId)
            .collection("cycles").document(cycleId)
        val billsMap = cycle.bills.mapValues { (_, bill) -> bill.toMap() }
        val microMap = cycle.microReport?.toMap()

        if (isCreate) {
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to cycle.ownerUid,
                "memberUids" to cycle.memberUids,
                "allowedEmails" to cycle.allowedEmails,
                "referenceMonth" to cycle.referenceMonth,
                "sortKey" to cycle.sortKey,
                "status" to cycle.status,
                "transferPaid" to cycle.transferPaid,
                "totalInjectedKwh" to cycle.totalInjectedKwh.coerceIn(0.0, 1_000_000.0),
                "bills" to billsMap,
                "auditNote" to cycle.auditNote.take(2000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (microMap != null) payload["microReport"] = microMap
            docRef.set(payload).await()
        } else {
            val updateMap = mutableMapOf<String, Any>(
                "memberUids" to cycle.memberUids,
                "allowedEmails" to cycle.allowedEmails,
                "referenceMonth" to cycle.referenceMonth,
                "sortKey" to cycle.sortKey,
                "status" to cycle.status,
                "transferPaid" to cycle.transferPaid,
                "totalInjectedKwh" to cycle.totalInjectedKwh.coerceIn(0.0, 1_000_000.0),
                "bills" to billsMap,
                "auditNote" to cycle.auditNote.take(2000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (microMap != null) updateMap["microReport"] = microMap
            docRef.update(updateMap).await()
        }
    }

    suspend fun updateTransferPaid(
        workspaceId: String,
        cycleId: String,
        paid: Boolean
    ): Result<Unit> {
        val docPath = "workspaces/$workspaceId/cycles/$cycleId"
        return try {
            requireUserId()
            db.collection("workspaces").document(workspaceId)
                .collection("cycles").document(cycleId)
                .update(
                    mapOf(
                        "transferPaid" to paid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCycle(workspaceId: String, cycleId: String): Result<Unit> {
        val docPath = "workspaces/$workspaceId/cycles/$cycleId"
        return try {
            requireUserId()
            db.collection("workspaces").document(workspaceId)
                .collection("cycles").document(cycleId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWorkspaceSettings(
        workspaceId: String,
        partnerCiroName: String,
        partnerJoaoName: String,
        investedAmountBrl: Double,
        amortizationScope: AmortizationScope,
        siteMaintenanceQuotaBrl: Double,
        units: List<ConsumerUnit>
    ): Result<Unit> {
        val docPath = "workspaces/$workspaceId"
        return try {
            requireUserId()
            require(partnerCiroName.isNotBlank() && partnerJoaoName.isNotBlank()) {
                "Informe os nomes dos dois sócios."
            }
            val sanitizedUnits = units.take(10).map { u ->
                u.copy(
                    unitKey = u.unitKey.ifBlank { UnitKey.CHA_GRANDE.name }.take(40),
                    displayName = u.displayName.trim().ifBlank { u.keyEnum().shortLabel }.take(80),
                    ucFormatted = u.ucFormatted.trim().take(40),
                    ucMicrogen = u.ucMicrogen.trim().take(40),
                    clientCode = u.clientCode.trim().take(40),
                    address = u.address.trim().take(240),
                    tariffClass = u.tariffClass.trim().take(100),
                    supplyType = u.supplyType.trim().take(100),
                    currentMeter = u.currentMeter.trim().take(40),
                    quotaPercent = if (u.quotaPercent.isFinite()) u.quotaPercent.coerceIn(0.0, 100.0) else 0.0,
                    avgReadingDay = u.avgReadingDay.coerceIn(1, 31),
                    financialRole = u.financialRole.trim().take(200)
                ).toMap()
            }
            db.collection("workspaces").document(workspaceId).update(
                mapOf(
                    "partnerCiroName" to partnerCiroName.trim().take(60),
                    "partnerJoaoName" to partnerJoaoName.trim().take(60),
                    "investedAmountBrl" to investedAmountBrl.coerceIn(0.0, 100_000_000.0),
                    "amortizationScope" to amortizationScope.name,
                    "siteMaintenanceQuotaBrl" to siteMaintenanceQuotaBrl.coerceIn(0.0, 1_000_000.0),
                    "units" to sanitizedUnits,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAllowedEmails(
        workspace: SolarWorkspace,
        emails: List<String>
    ): Result<Unit> {
        val docPath = "workspaces/${workspace.id}"
        return try {
            requireUserId()
            val cleaned = emails.map { it.trim().lowercase() }
                .filter { it.contains("@") && it.contains(".") }
                .distinct()
                .take(10)
            db.collection("workspaces").document(workspace.id).update(
                mapOf(
                    "allowedEmails" to cleaned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncCyclesMembership(workspace.id, null, cleaned)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncCyclesMembership(
        workspaceId: String,
        newMembers: List<String>?,
        newAllowedEmails: List<String>?
    ) {
        val uid = requireUserId()
        val snap = db.collection("workspaces").document(workspaceId)
            .collection("cycles")
            .whereArrayContains("memberUids", uid)
            .get()
            .await()
        if (snap.isEmpty) {
            val emailLower = currentEmailLower() ?: return
            val byEmail = db.collection("workspaces").document(workspaceId)
                .collection("cycles")
                .whereArrayContains("allowedEmails", emailLower)
                .get()
                .await()
            for (doc in byEmail.documents) {
                val update = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                if (newMembers != null) update["memberUids"] = newMembers
                if (newAllowedEmails != null) update["allowedEmails"] = newAllowedEmails
                doc.reference.update(update).await()
            }
            return
        }
        for (doc in snap.documents) {
            val update = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (newMembers != null) update["memberUids"] = newMembers
            if (newAllowedEmails != null) update["allowedEmails"] = newAllowedEmails
            doc.reference.update(update).await()
        }
    }

    suspend fun loadDemoScenario(workspace: SolarWorkspace): Result<Unit> {
        val hasPlaceholderUcs = workspace.units.all { u ->
            Formatters.isPlaceholderUc(u.ucFormatted)
        }
        if (hasPlaceholderUcs) {
            updateWorkspaceSettings(
                workspaceId = workspace.id,
                partnerCiroName = workspace.partnerCiroName,
                partnerJoaoName = workspace.partnerJoaoName,
                investedAmountBrl = workspace.investedAmountBrl,
                amortizationScope = workspace.scopeEnum(),
                siteMaintenanceQuotaBrl = workspace.siteMaintenanceQuotaBrl,
                units = SeedData.defaultUnits
            )
        }
        val seed = SeedData.createDec2026Cycle(
            ownerUid = workspace.ownerUid,
            memberUids = workspace.memberUids,
            allowedEmails = workspace.allowedEmails
        )
        return saveCycle(workspace, seed)
    }

    suspend fun restoreSeedDec2026(workspace: SolarWorkspace): Result<Unit> =
        loadDemoScenario(workspace)

    // --- SAFE MANUAL DESERIALIZATION (avoids Number/Map casting crashes) ---

    private fun parseWorkspace(doc: DocumentSnapshot): SolarWorkspace {
        val hasUnitsField = doc.get("units") is List<*>
        val rawUnits = if (hasUnitsField) {
            (doc.get("units") as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { m ->
                    ConsumerUnit(
                        unitKey = (m["unitKey"] as? String).orEmpty(),
                        displayName = (m["displayName"] as? String).orEmpty(),
                        ucFormatted = (m["ucFormatted"] as? String).orEmpty(),
                        ucMicrogen = (m["ucMicrogen"] as? String).orEmpty(),
                        clientCode = (m["clientCode"] as? String).orEmpty(),
                        address = (m["address"] as? String).orEmpty(),
                        tariffClass = (m["tariffClass"] as? String).orEmpty(),
                        supplyType = (m["supplyType"] as? String).orEmpty(),
                        currentMeter = (m["currentMeter"] as? String).orEmpty(),
                        quotaPercent = (m["quotaPercent"] as? Number)?.toDouble() ?: 0.0,
                        avgReadingDay = (m["avgReadingDay"] as? Number)?.toInt() ?: 10,
                        financialRole = (m["financialRole"] as? String).orEmpty()
                    )
                }.orEmpty()
        } else {
            SeedData.genericTemplateUnits
        }

        return SolarWorkspace(
            id = doc.id,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            memberUids = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            allowedEmails = (doc.get("allowedEmails") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            partnerCiroName = doc.getString("partnerCiroName") ?: "Sócio 1",
            partnerJoaoName = doc.getString("partnerJoaoName") ?: "Sócio 2",
            investedAmountBrl = (doc.get("investedAmountBrl") as? Number)?.toDouble() ?: 0.0,
            amortizationScope = AmortizationScope.fromRaw(doc.getString("amortizationScope")).name,
            siteMaintenanceQuotaBrl = (doc.get("siteMaintenanceQuotaBrl") as? Number)?.toDouble() ?: 0.0,
            units = rawUnits,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun parseCycle(doc: DocumentSnapshot): MonthlyCycle? {
        val refMonth = doc.getString("referenceMonth") ?: return null
        val sortKey = doc.getString("sortKey") ?: doc.id

        val rawBills = doc.get("bills") as? Map<*, *>
        val bills = mutableMapOf<String, UnitBill>()
        rawBills?.forEach { (k, v) ->
            val keyStr = k as? String ?: return@forEach
            val m = v as? Map<*, *> ?: return@forEach
            val rawMeters = (m["meters"] as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { mm ->
                    MeterReading(
                        meterNumber = (mm["meterNumber"] as? String).orEmpty(),
                        previousReading = (mm["previousReading"] as? Number)?.toDouble() ?: 0.0,
                        currentReading = (mm["currentReading"] as? Number)?.toDouble() ?: 0.0,
                        constant = (mm["constant"] as? Number)?.toDouble() ?: 1.0,
                        replacedDate = (mm["replacedDate"] as? String).orEmpty()
                    )
                }.orEmpty()
            bills[keyStr] = UnitBill(
                unitKey = (m["unitKey"] as? String) ?: keyStr,
                previousReadingDate = (m["previousReadingDate"] as? String).orEmpty(),
                currentReadingDate = (m["currentReadingDate"] as? String).orEmpty(),
                nextReadingDate = (m["nextReadingDate"] as? String).orEmpty(),
                dueDate = (m["dueDate"] as? String).orEmpty(),
                daysInCycle = (m["daysInCycle"] as? Number)?.toInt() ?: 30,
                meters = rawMeters,
                networkConsumptionKwh = (m["networkConsumptionKwh"] as? Number)?.toDouble() ?: 0.0,
                compensatedKwh = (m["compensatedKwh"] as? Number)?.toDouble() ?: 0.0,
                residualBilledKwh = (m["residualBilledKwh"] as? Number)?.toDouble() ?: 0.0,
                injectedKwh = (m["injectedKwh"] as? Number)?.toDouble() ?: 0.0,
                sceeSurplusKwh = (m["sceeSurplusKwh"] as? Number)?.toDouble() ?: 0.0,
                creditsUsedKwh = (m["creditsUsedKwh"] as? Number)?.toDouble() ?: 0.0,
                generatorSurplusBeforeRateioKwh = (m["generatorSurplusBeforeRateioKwh"] as? Number)?.toDouble() ?: 0.0,
                balanceNextCycleKwh = (m["balanceNextCycleKwh"] as? Number)?.toDouble() ?: 0.0,
                creditExpirationMonth = (m["creditExpirationMonth"] as? String).orEmpty(),
                tusdUnitPriceWithTax = (m["tusdUnitPriceWithTax"] as? Number)?.toDouble() ?: 0.0,
                teUnitPriceWithTax = (m["teUnitPriceWithTax"] as? Number)?.toDouble() ?: 0.0,
                tusdBilledValueBrl = (m["tusdBilledValueBrl"] as? Number)?.toDouble() ?: 0.0,
                teBilledValueBrl = (m["teBilledValueBrl"] as? Number)?.toDouble() ?: 0.0,
                tusdGdiiValueBrl = (m["tusdGdiiValueBrl"] as? Number)?.toDouble() ?: 0.0,
                publicLightingBrl = (m["publicLightingBrl"] as? Number)?.toDouble() ?: 0.0,
                icmsCdeBrl = (m["icmsCdeBrl"] as? Number)?.toDouble() ?: 0.0,
                penaltyBrl = (m["penaltyBrl"] as? Number)?.toDouble() ?: 0.0,
                interestBrl = (m["interestBrl"] as? Number)?.toDouble() ?: 0.0,
                otherAdjustmentsBrl = (m["otherAdjustmentsBrl"] as? Number)?.toDouble() ?: 0.0,
                totalItemsBrl = (m["totalItemsBrl"] as? Number)?.toDouble() ?: 0.0,
                boletoTotalBrl = (m["boletoTotalBrl"] as? Number)?.toDouble() ?: 0.0,
                provisioned = (m["provisioned"] as? Boolean) ?: false,
                invoiceNumber = (m["invoiceNumber"] as? String).orEmpty(),
                invoiceAccessKey = (m["invoiceAccessKey"] as? String).orEmpty(),
                sourceFileHash = (m["sourceFileHash"] as? String).orEmpty(),
                sourceFileName = (m["sourceFileName"] as? String).orEmpty()
            )
        }

        val mr = doc.get("microReport") as? Map<*, *>
        val microReport = mr?.let {
            MicrogenReport(
                periodLabel = (it["periodLabel"] as? String).orEmpty(),
                injectedKwh = (it["injectedKwh"] as? Number)?.toDouble() ?: 0.0,
                previousMonthBalanceKwh = (it["previousMonthBalanceKwh"] as? Number)?.toDouble() ?: 0.0,
                injectedAccumulatedKwh = (it["injectedAccumulatedKwh"] as? Number)?.toDouble() ?: 0.0,
                creditExpirationMonth = (it["creditExpirationMonth"] as? String).orEmpty(),
                chaGrandeConsumedKwh = (it["chaGrandeConsumedKwh"] as? Number)?.toDouble() ?: 0.0,
                chaGrandeCompensatedKwh = (it["chaGrandeCompensatedKwh"] as? Number)?.toDouble() ?: 0.0,
                chaGrandeBalanceKwh = (it["chaGrandeBalanceKwh"] as? Number)?.toDouble() ?: 0.0,
                chaGrandePct = (it["chaGrandePct"] as? Number)?.toDouble() ?: 10.0,
                boaViagemConsumedKwh = (it["boaViagemConsumedKwh"] as? Number)?.toDouble() ?: 0.0,
                boaViagemCompensatedKwh = (it["boaViagemCompensatedKwh"] as? Number)?.toDouble() ?: 0.0,
                boaViagemBalanceKwh = (it["boaViagemBalanceKwh"] as? Number)?.toDouble() ?: 0.0,
                boaViagemPct = (it["boaViagemPct"] as? Number)?.toDouble() ?: 45.0,
                casaAmarelaConsumedKwh = (it["casaAmarelaConsumedKwh"] as? Number)?.toDouble() ?: 0.0,
                casaAmarelaCompensatedKwh = (it["casaAmarelaCompensatedKwh"] as? Number)?.toDouble() ?: 0.0,
                casaAmarelaBalanceKwh = (it["casaAmarelaBalanceKwh"] as? Number)?.toDouble() ?: 0.0,
                casaAmarelaPct = (it["casaAmarelaPct"] as? Number)?.toDouble() ?: 45.0,
                sourceFileHash = (it["sourceFileHash"] as? String).orEmpty(),
                sourceFileName = (it["sourceFileName"] as? String).orEmpty()
            )
        }

        return MonthlyCycle(
            id = doc.id,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            memberUids = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            allowedEmails = (doc.get("allowedEmails") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            referenceMonth = refMonth,
            sortKey = sortKey,
            status = CycleStatus.fromRaw(doc.getString("status")).name,
            transferPaid = doc.getBoolean("transferPaid") ?: false,
            totalInjectedKwh = (doc.get("totalInjectedKwh") as? Number)?.toDouble() ?: 0.0,
            microReport = microReport,
            bills = bills,
            auditNote = doc.getString("auditNote").orEmpty(),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }
}
