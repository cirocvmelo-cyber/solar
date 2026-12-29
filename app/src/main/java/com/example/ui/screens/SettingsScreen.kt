package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.export.ReportExporter
import com.example.data.model.AmortizationScope
import com.example.data.model.ConsumerUnit
import com.example.data.model.ThemePreference
import com.example.data.model.UnitKey
import com.example.domain.Formatters
import com.example.ui.components.SectionHeader
import com.example.ui.components.SolarCard
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.SolarUiState

@Composable
fun SettingsScreen(
    state: SolarUiState.Ready,
    userEmail: String,
    themePreference: ThemePreference,
    onSetTheme: (ThemePreference) -> Unit,
    onSaveSettings: (String, String, Double, AmortizationScope, Double, List<ConsumerUnit>) -> Unit,
    onAddPartnerEmail: (String) -> Unit,
    onRemovePartnerEmail: (String) -> Unit,
    onImportBackupJson: (String) -> Unit,
    onRestoreSeed: () -> Unit,
    onSignOut: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ws = state.workspace

    var ciroName by remember(ws.partnerCiroName) { mutableStateOf(ws.partnerCiroName) }
    var joaoName by remember(ws.partnerJoaoName) { mutableStateOf(ws.partnerJoaoName) }
    var invested by remember(ws.investedAmountBrl) { mutableDoubleStateOf(ws.investedAmountBrl) }
    var scope by remember(ws.amortizationScope) { mutableStateOf(ws.scopeEnum()) }
    var siteQuota by remember(ws.siteMaintenanceQuotaBrl) { mutableDoubleStateOf(ws.siteMaintenanceQuotaBrl) }
    var units by remember(ws.units) { mutableStateOf(ws.units) }
    var editingUnitIndex by remember { mutableStateOf<Int?>(null) }
    var isAddingUnit by remember { mutableStateOf(false) }
    var deletingUnitIndex by remember { mutableStateOf<Int?>(null) }
    var newEmail by remember { mutableStateOf("") }

    val jsonPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (!content.isNullOrBlank()) {
                onImportBackupJson(content)
            } else {
                onNotify("Arquivo JSON vazio.")
            }
        } catch (_: Exception) {
            onNotify("Não foi possível ler o arquivo de backup.")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Configurações & Backup",
                subtitle = "Investidores, retorno do sistema, manutenção geral do sítio, unidades e nuvem"
            )
        }

        // Theme selector
        item {
            SolarCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Aparência", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = themePreference == pref,
                                onClick = { onSetTheme(pref) },
                                label = { Text(pref.label) }
                            )
                        }
                    }
                }
            }
        }

        // Partners & Financials
        item {
            SolarCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Investidores & Parâmetros Financeiros", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ciroName,
                            onValueChange = { ciroName = it },
                            label = { Text("Investidor 1") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = joaoName,
                            onValueChange = { joaoName = it },
                            label = { Text("Investidor 2") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    NumberField(
                        label = "Investimento Total na Usina (R$, 0 = opcional)",
                        value = invested,
                        decimals = 2,
                        onValueParsed = { invested = it },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Base do retorno do investimento (payback)", style = MaterialTheme.typography.labelLarge)
                    AmortizationScope.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(selected = scope == option, onClick = { scope = option })
                            Text(option.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    NumberField(
                        label = "Cota Mensal de Manutenção Geral — Sítio (R$/investidor)",
                        value = siteQuota,
                        decimals = 2,
                        onValueParsed = { siteQuota = it },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveSettings(ciroName, joaoName, invested, scope, siteQuota, units)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_settings_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Salvar Parâmetros")
                    }
                }
            }
        }

        // Shared Workspace Partner Access
        item {
            SolarCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Compartilhar com Sócio (Google)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Conectado como: $userEmail",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Adicione o e-mail Google do sócio (ex.: seu sócio) para sincronizar os fechamentos em tempo real.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newEmail,
                            onValueChange = { newEmail = it },
                            label = { Text("E-mail Google do sócio") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("partner_email_input")
                        )
                        Button(
                            onClick = {
                                if (newEmail.isNotBlank()) {
                                    onAddPartnerEmail(newEmail)
                                    newEmail = ""
                                }
                            },
                            modifier = Modifier.height(52.dp).testTag("add_partner_email_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                    ws.allowedEmails.forEach { email ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(email, style = MaterialTheme.typography.bodySmall)
                            IconButton(onClick = { onRemovePartnerEmail(email) }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_remove_email),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // Consumer Units
        item {
            SolarCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Unidades Consumidoras (${units.size})", style = MaterialTheme.typography.titleSmall)
                        if (units.size < 10) {
                            TextButton(
                                onClick = { isAddingUnit = true },
                                modifier = Modifier.testTag("add_consumer_unit_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Adicionar")
                            }
                        }
                    }
                    if (units.isEmpty()) {
                        Text(
                            text = "Nenhuma unidade cadastrada. Toque em \"Adicionar\" ou importe seus PDFs na aba Lançar para identificar automaticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        units.forEachIndexed { idx, u ->
                            if (idx > 0) HorizontalDivider(color = SolarTheme.colors.cardBorder)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    val quotaLabel = if (u.keyEnum() == UnitKey.CHA_GRANDE) {
                                        "Reserva ${Formatters.percent(u.quotaPercent)} do excedente"
                                    } else {
                                        "Cota ${Formatters.percent(u.quotaPercent)}"
                                    }
                                    val ucLabel = u.ucFormatted.ifBlank { "Sem UC" }
                                    Text("UC $ucLabel · $quotaLabel · Dia ~${u.avgReadingDay}", style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (u.currentMeter.isNotBlank()) {
                                        Text("Medidor: ${u.currentMeter}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { editingUnitIndex = idx },
                                        modifier = Modifier.testTag("edit_unit_${u.unitKey}_$idx")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_edit))
                                    }
                                    IconButton(
                                        onClick = { deletingUnitIndex = idx },
                                        modifier = Modifier.testTag("delete_unit_${u.unitKey}_$idx")
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_unit),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Backup & Seed Restore
        item {
            SolarCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Backup & Restauração", style = MaterialTheme.typography.titleSmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { ReportExporter.exportAndShareBackupJson(context, ws, state.cycles) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_json_button")
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exportar JSON")
                        }
                        OutlinedButton(
                            onClick = { jsonPicker.launch(arrayOf("application/json", "*/*")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("import_json_button")
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importar JSON")
                        }
                    }
                    OutlinedButton(
                        onClick = onRestoreSeed,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("restore_seed_button")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Carregar Exemplo Demonstrativo (12/2026)")
                    }
                }
            }
        }

        // Sign Out
        item {
            TextButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = stringResource(R.string.cd_sign_out), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text("Sair da conta Google", color = MaterialTheme.colorScheme.error)
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    editingUnitIndex?.let { idx ->
        val target = units.getOrNull(idx)
        if (target != null) {
            EditConsumerUnitDialog(
                unit = target,
                isNew = false,
                onDismiss = { editingUnitIndex = null },
                onSave = { updated ->
                    val next = units.mapIndexed { i, item -> if (i == idx) updated else item }
                    units = next
                    editingUnitIndex = null
                    onSaveSettings(ciroName, joaoName, invested, scope, siteQuota, next)
                }
            )
        }
    }

    if (isAddingUnit) {
        val usedKeys = units.map { it.keyEnum() }.toSet()
        val nextKey = UnitKey.entries.firstOrNull { it !in usedKeys } ?: UnitKey.BOA_VIAGEM
        val defaultQuota = if (nextKey == UnitKey.CHA_GRANDE) 10.0 else 45.0
        EditConsumerUnitDialog(
            unit = ConsumerUnit(
                unitKey = nextKey.name,
                displayName = nextKey.shortLabel,
                quotaPercent = defaultQuota,
                avgReadingDay = 10
            ),
            isNew = true,
            onDismiss = { isAddingUnit = false },
            onSave = { created ->
                val next = (units + created).take(10)
                units = next
                isAddingUnit = false
                onSaveSettings(ciroName, joaoName, invested, scope, siteQuota, next)
            }
        )
    }

    deletingUnitIndex?.let { idx ->
        val target = units.getOrNull(idx)
        if (target != null) {
            AlertDialog(
                onDismissRequest = { deletingUnitIndex = null },
                title = { Text("Apagar unidade consumidora?") },
                text = {
                    val ucInfo = target.ucFormatted.takeIf { it.isNotBlank() }?.let { " (UC $it)" }.orEmpty()
                    Text("Deseja remover \"${target.displayName}\"$ucInfo do cadastro? Os ciclos já salvos no histórico não serão apagados.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val next = units.filterIndexed { i, _ -> i != idx }
                            units = next
                            deletingUnitIndex = null
                            onSaveSettings(ciroName, joaoName, invested, scope, siteQuota, next)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("confirm_delete_unit_button")
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deletingUnitIndex = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }
    }
}

@Composable
private fun EditConsumerUnitDialog(
    unit: ConsumerUnit,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ConsumerUnit) -> Unit
) {
    var selectedKey by remember { mutableStateOf(unit.keyEnum()) }
    var name by remember { mutableStateOf(unit.displayName) }
    var ucFormatted by remember { mutableStateOf(unit.ucFormatted) }
    var ucMicro by remember { mutableStateOf(unit.ucMicrogen) }
    var clientCode by remember { mutableStateOf(unit.clientCode) }
    var address by remember { mutableStateOf(unit.address) }
    var meter by remember { mutableStateOf(unit.currentMeter) }
    var quota by remember { mutableDoubleStateOf(unit.quotaPercent) }
    var avgDay by remember { mutableDoubleStateOf(unit.avgReadingDay.toDouble()) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isNew) "Nova Unidade Consumidora" else "Editar Unidade Consumidora",
                    style = MaterialTheme.typography.titleLarge
                )
                if (isNew) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UnitKey.entries.forEach { key ->
                            FilterChip(
                                selected = selectedKey == key,
                                onClick = {
                                    selectedKey = key
                                    if (name in UnitKey.entries.map { it.shortLabel }) {
                                        name = key.shortLabel
                                    }
                                    quota = if (key == UnitKey.CHA_GRANDE) 10.0 else 45.0
                                },
                                label = { Text(key.shortLabel) }
                            )
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ucFormatted, onValueChange = { ucFormatted = it }, label = { Text("UC") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ucMicro, onValueChange = { ucMicro = it }, label = { Text("UC Microgeração") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = clientCode, onValueChange = { clientCode = it }, label = { Text("Código do Cliente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Endereço") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = meter, onValueChange = { meter = it }, label = { Text("Medidor Atual") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(
                        label = if (selectedKey == UnitKey.CHA_GRANDE) "Reserva (%)" else "Cota (%)",
                        value = quota,
                        decimals = 1,
                        onValueParsed = { quota = it },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(label = "Dia leitura", value = avgDay, decimals = 0, onValueParsed = { avgDay = it }, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            onSave(
                                unit.copy(
                                    unitKey = selectedKey.name,
                                    displayName = name.trim().ifBlank { selectedKey.shortLabel },
                                    ucFormatted = ucFormatted.trim(),
                                    ucMicrogen = ucMicro.trim(),
                                    clientCode = clientCode.trim(),
                                    address = address.trim(),
                                    currentMeter = meter.trim(),
                                    quotaPercent = quota.coerceIn(0.0, 100.0),
                                    avgReadingDay = avgDay.toInt().coerceIn(1, 31)
                                )
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
    }
}
