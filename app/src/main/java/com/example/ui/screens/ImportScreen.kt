package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.PdfInput
import com.example.data.model.ConsumerUnit
import com.example.data.model.CycleStatus
import com.example.data.model.MonthlyCycle
import com.example.data.model.UnitBill
import com.example.data.model.UnitKey
import com.example.domain.AuditAlert
import com.example.domain.AuditSeverity
import com.example.domain.DuplicateGuard
import com.example.domain.DuplicateMatchType
import com.example.domain.Formatters
import com.example.domain.GdiiCalculator
import com.example.ui.components.AuditAlertBanner
import com.example.ui.components.EnergyFlowCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmallPill
import com.example.ui.components.SolarCard
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.ImportPhase
import com.example.ui.viewmodel.ImportUiState
import com.example.ui.viewmodel.SolarUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportScreen(
    solarState: SolarUiState.Ready,
    importState: ImportUiState,
    onAddPdfs: (List<PdfInput>) -> Unit,
    onRemovePdf: (String) -> Unit,
    onProcessWithAi: () -> Unit,
    onStartManual: () -> Unit,
    onSelectEditorUnit: (UnitKey) -> Unit,
    onToggleSyncUnits: (Boolean) -> Unit,
    onUpdateHeader: (String?, CycleStatus?, Double?, Boolean?, String?) -> Unit,
    onUpdateBill: (UnitKey, (UnitBill) -> UnitBill) -> Unit,
    onSaveCycle: (MonthlyCycle, List<ConsumerUnit>?) -> Unit,
    onReset: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val inputs = uris.take(4).mapNotNull { uri ->
            try {
                val name = queryFileName(context, uri) ?: "documento.pdf"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@mapNotNull null
                if (bytes.size > 20 * 1024 * 1024) {
                    onNotify("Arquivo $name excede 20 MB e foi ignorado.")
                    return@mapNotNull null
                }
                PdfInput(fileName = name, bytes = bytes)
            } catch (_: Exception) {
                null
            }
        }
        if (inputs.isNotEmpty()) onAddPdfs(inputs)
    }

    val previewWorkspace = remember(solarState.workspace, importState.detectedUnits, importState.syncUnitsOnSave) {
        val detected = importState.detectedUnits
        if (importState.syncUnitsOnSave && !detected.isNullOrEmpty()) {
            solarState.workspace.copy(units = detected)
        } else {
            solarState.workspace
        }
    }

    val liveSummary = remember(importState.draftCycle, previewWorkspace, solarState.summariesDesc) {
        val prev = solarState.summariesDesc.firstOrNull { it.cycle.sortKey < importState.draftCycle.sortKey }
        GdiiCalculator.computeCycleSummary(importState.draftCycle, previewWorkspace, prev)
    }

    val duplicateIssues = remember(importState.draftCycle, solarState.cycles, previewWorkspace, importState.phase) {
        if (importState.phase is ImportPhase.Review) {
            DuplicateGuard.checkDraftDuplicates(importState.draftCycle, solarState.cycles, previewWorkspace)
        } else emptyList()
    }
    val hasBlockingDuplicates = duplicateIssues.any { it.blocking }
    val hasClosedOverwrite = duplicateIssues.any { it.type == DuplicateMatchType.EXISTING_MONTH_CLOSED }
    var showConfirmSaveDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Importar / Lançar Mês",
                subtitle = "Envie até 4 PDFs da Neoenergia PE para leitura com IA ou preencha manualmente."
            )
        }

        // PDF Selection & AI Trigger Card
        item {
            SolarCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Faturas & Relatório de Microgeração", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Suporta envio parcial ao longo do mês e bloqueio automático de PDFs/notas repetidos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                            enabled = importState.phase !is ImportPhase.Processing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_pdfs_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Selecionar PDFs")
                        }
                        OutlinedButton(
                            onClick = onStartManual,
                            enabled = importState.phase !is ImportPhase.Processing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("manual_entry_button")
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Manual")
                        }
                    }

                    if (importState.selectedPdfs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            importState.selectedPdfs.forEach { pdf ->
                                val hashMatch = remember(pdf.fileHash, solarState.cycles, solarState.workspace) {
                                    DuplicateGuard.findPdfHashMatch(pdf.fileHash, solarState.cycles, solarState.workspace)
                                }
                                Surface(
                                    color = if (hashMatch != null) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (hashMatch != null) MaterialTheme.colorScheme.error else SolarTheme.colors.cardBorder
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 6.dp, end = 4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (hashMatch != null) Icons.Rounded.WarningAmber else Icons.Rounded.PictureAsPdf,
                                                contentDescription = null,
                                                tint = if (hashMatch != null) MaterialTheme.colorScheme.error else SolarTheme.colors.fioBCoral,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(pdf.fileName, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                                Text(
                                                    "${(pdf.bytes.size / 1024)} KB · #${pdf.fileHash.take(8)}",
                                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { onRemovePdf(pdf.fileHash) }) {
                                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_pdf))
                                            }
                                        }
                                        if (hashMatch != null) {
                                            Text(
                                                text = "Duplicidade detectada: já registrado em ${hashMatch.first} (${hashMatch.second}).",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(end = 8.dp, bottom = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = onProcessWithAi,
                            enabled = importState.phase !is ImportPhase.Processing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SolarTheme.colors.solarAmber,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("process_pdfs_ai_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Processar ${importState.selectedPdfs.size} PDF(s) com IA", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }

        // Processing state
        if (importState.phase is ImportPhase.Processing) {
            item {
                SolarCard {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        Column {
                            Text(
                                "Lendo documento ${importState.phase.index} de ${importState.phase.total}…",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                importState.phase.currentFile,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Error state
        if (importState.phase is ImportPhase.Error) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Erro na extração por IA", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(importState.phase.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        // Editable Review Section
        if (importState.phase is ImportPhase.Review) {
            item {
                SectionHeader(
                    title = "Revisão e Confirmação",
                    subtitle = "Confira todos os números antes de salvar no histórico compartilhado."
                )
            }

            if (importState.extractedTags.isNotEmpty()) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        importState.extractedTags.forEach { tag ->
                            SmallPill(tag, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            if (importState.failedFiles.isNotEmpty()) {
                item {
                    AuditAlertBanner(
                        alert = AuditAlert(
                            title = "Alguns arquivos não foram lidos (${importState.failedFiles.size})",
                            message = importState.failedFiles.joinToString("\n"),
                            severity = AuditSeverity.WARNING
                        )
                    )
                }
            }

            // Visual energy flow preview (Injetado -> Sítio -> Excedente 45%/45%/10% + Reserva)
            item {
                EnergyFlowCard(
                    flow = liveSummary.energyFlow,
                    investor1 = liveSummary.investor1,
                    investor2 = liveSummary.investor2
                )
            }

            if (!importState.detectedUnits.isNullOrEmpty()) {
                item {
                    SolarCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Atualizar UCs e percentuais automaticamente",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "Salva as UCs, medidores e cotas (%) lidos nos PDFs nas configurações da conta.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = importState.syncUnitsOnSave,
                                onCheckedChange = onToggleSyncUnits,
                                modifier = Modifier.testTag("sync_detected_units_switch")
                            )
                        }
                    }
                }
            }

            // Header Fields
            item {
                SolarCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = importState.draftCycle.referenceMonth,
                                onValueChange = { onUpdateHeader(it, null, null, null, null) },
                                label = { Text("Referência (MM/AAAA)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("ref_month_input")
                            )
                            NumberField(
                                label = "Injetado Total (kWh)",
                                value = importState.draftCycle.totalInjectedKwh,
                                decimals = 2,
                                onValueParsed = { onUpdateHeader(null, null, it, null, null) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CycleStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = importState.draftCycle.statusEnum() == st,
                                    onClick = { onUpdateHeader(null, st, null, null, null) },
                                    label = { Text(st.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Acerto de manutenção do sítio concluído?", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = importState.draftCycle.transferPaid,
                                onCheckedChange = { onUpdateHeader(null, null, null, it, null) }
                            )
                        }

                        OutlinedTextField(
                            value = importState.draftCycle.auditNote,
                            onValueChange = { onUpdateHeader(null, null, null, null, it) },
                            label = { Text("Nota de auditoria (opcional)") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Live Calculation Summary
            item {
                SolarCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val cgName = previewWorkspace.unitFor(UnitKey.CHA_GRANDE).displayName
                        val p1 = solarState.workspace.partnerCiroName.ifBlank { "Sócio 1" }
                        val p2 = solarState.workspace.partnerJoaoName.ifBlank { "Sócio 2" }
                        Text("Prévia do Fechamento (cálculo em tempo real)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Economia Líquida Total", style = MaterialTheme.typography.bodySmall)
                            Text(Formatters.brl(liveSummary.totalNetSavingsBrl), style = MaterialTheme.typography.titleSmall.tabular(), fontWeight = FontWeight.Bold, color = SolarTheme.colors.economyEmerald)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Sítio usou ${Formatters.kwhPlain(liveSummary.energyFlow.siteUsedKwh)} kWh → Abate $cgName (cada)", style = MaterialTheme.typography.bodySmall)
                            Text(Formatters.brl(liveSummary.siteDiscountPerPartnerBrl), style = MaterialTheme.typography.labelLarge.tabular())
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$p1: Casa + ½ Sítio", style = MaterialTheme.typography.bodySmall)
                            Text("${Formatters.brl(liveSummary.investor1.homeNetSavingsBrl)} + ${Formatters.brl(liveSummary.siteDiscountPerPartnerBrl)} = ${Formatters.brl(liveSummary.investor1.totalRealBenefitBrl)}", style = MaterialTheme.typography.labelLarge.tabular())
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$p2: Casa + ½ Sítio", style = MaterialTheme.typography.bodySmall)
                            Text("${Formatters.brl(liveSummary.investor2.homeNetSavingsBrl)} + ${Formatters.brl(liveSummary.siteDiscountPerPartnerBrl)} = ${Formatters.brl(liveSummary.investor2.totalRealBenefitBrl)}", style = MaterialTheme.typography.labelLarge.tabular())
                        }
                    }
                }
            }

            // Duplicate Invoice Alerts
            if (duplicateIssues.isNotEmpty()) {
                items(duplicateIssues.size) { idx ->
                    val issue = duplicateIssues[idx]
                    val severity = when {
                        issue.blocking -> AuditSeverity.ERROR
                        issue.type == DuplicateMatchType.EXISTING_MONTH_CLOSED -> AuditSeverity.WARNING
                        else -> AuditSeverity.INFO
                    }
                    AuditAlertBanner(
                        alert = AuditAlert(
                            title = issue.title,
                            message = issue.message,
                            severity = severity
                        )
                    )
                }
            }

            // Live audit alerts
            items(liveSummary.alerts.size) { idx ->
                AuditAlertBanner(alert = liveSummary.alerts[idx])
            }

            // Unit selector tabs
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UnitKey.entries.forEach { key ->
                        val unitLabel = previewWorkspace.unitFor(key).displayName.take(12)
                        FilterChip(
                            selected = importState.activeEditorUnit == key,
                            onClick = { onSelectEditorUnit(key) },
                            label = { Text(unitLabel, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Unit Bill Editor
            item {
                val activeKey = importState.activeEditorUnit
                val unit = previewWorkspace.unitFor(activeKey)
                val bill = importState.draftCycle.billFor(activeKey) ?: UnitBill(unitKey = activeKey.name)
                ImportBillEditor(
                    unitTitle = "${unit.displayName} (${Formatters.percent(liveSummary.effectiveQuotaPercent(activeKey, previewWorkspace))})",
                    bill = bill,
                    onUpdate = { transform -> onUpdateBill(activeKey, transform) }
                )
            }

            // Save & Reset actions
            item {
                val unitsToSync = if (importState.syncUnitsOnSave) importState.detectedUnits else null
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onReset,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.42f).height(52.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            if (!Formatters.isValidRefMonth(importState.draftCycle.referenceMonth)) {
                                onNotify("Informe o mês de referência no formato MM/AAAA.")
                                return@Button
                            }
                            if (hasBlockingDuplicates || hasClosedOverwrite) {
                                showConfirmSaveDialog = true
                            } else {
                                onSaveCycle(importState.draftCycle, unitsToSync)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasBlockingDuplicates) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.58f)
                            .height(52.dp)
                            .testTag("save_cycle_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (hasBlockingDuplicates) "Verificar duplicidade" else "Salvar Fechamento")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showConfirmSaveDialog) {
        val dialogTitle = if (hasBlockingDuplicates) "Atenção: Possível duplicidade detectada"
        else "Substituir fechamento já concluído?"
        val dialogBody = buildString {
            duplicateIssues.filter { it.blocking || it.type == DuplicateMatchType.EXISTING_MONTH_CLOSED }
                .forEach { appendLine("• ${it.message}") }
            append("\nDeseja voltar para corrigir ou salvar mesmo assim?")
        }
        AlertDialog(
            onDismissRequest = { showConfirmSaveDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (hasBlockingDuplicates) MaterialTheme.colorScheme.error else SolarTheme.colors.solarAmber
                )
            },
            title = { Text(dialogTitle) },
            text = { Text(dialogBody, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                Button(
                    onClick = { showConfirmSaveDialog = false },
                    modifier = Modifier.testTag("duplicate_dialog_back_button")
                ) {
                    Text("Voltar e corrigir")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showConfirmSaveDialog = false
                        val unitsToSync = if (importState.syncUnitsOnSave) importState.detectedUnits else null
                        onSaveCycle(importState.draftCycle, unitsToSync)
                    },
                    modifier = Modifier.testTag("duplicate_dialog_force_button")
                ) {
                    Text(
                        text = if (hasBlockingDuplicates) "Salvar mesmo assim" else "Substituir",
                        color = if (hasBlockingDuplicates) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        )
    }
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
