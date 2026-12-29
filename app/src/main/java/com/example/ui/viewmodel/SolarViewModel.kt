package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.export.ReportExporter
import com.example.data.firebase.SolarRepository
import com.example.data.model.AmortizationScope
import com.example.data.model.ConsumerUnit
import com.example.data.model.MonthlyCycle
import com.example.data.model.SolarWorkspace
import com.example.data.model.ThemePreference
import com.example.domain.AmortizationSummary
import com.example.domain.CycleSummary
import com.example.domain.DuplicateGuard
import com.example.domain.GdiiCalculator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SolarUiState {
    data object Loading : SolarUiState
    data class Ready(
        val workspace: SolarWorkspace,
        val cycles: List<MonthlyCycle>,
        val summariesDesc: List<CycleSummary>,
        val selectedSummary: CycleSummary?,
        val amortization: AmortizationSummary
    ) : SolarUiState
    data class Error(val message: String) : SolarUiState
}

enum class AppTab {
    DASHBOARD, IMPORT, HISTORY, WHATSAPP, SETTINGS
}

@OptIn(ExperimentalCoroutinesApi::class)
class SolarViewModel(
    private val repository: SolarRepository
) : ViewModel() {

    private val _workspaceId = MutableStateFlow<String?>(null)
    private val _bootstrapError = MutableStateFlow<String?>(null)
    private val _selectedCycleId = MutableStateFlow<String?>(null)
    private val _activeTab = MutableStateFlow(AppTab.DASHBOARD)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _themePreference = MutableStateFlow(ThemePreference.SYSTEM)
    val themePreference: StateFlow<ThemePreference> = _themePreference.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val uiState: StateFlow<SolarUiState> = combine(
        _workspaceId,
        _bootstrapError,
        _selectedCycleId
    ) { wsId, err, selId -> Triple(wsId, err, selId) }
        .flatMapLatest { (wsId, err, selId) ->
            when {
                err != null -> flowOf(SolarUiState.Error(err))
                wsId == null -> flowOf(SolarUiState.Loading)
                else -> combine(
                    repository.observeWorkspace(wsId),
                    repository.observeCycles(wsId)
                ) { workspace, cycles ->
                    if (workspace == null) {
                        SolarUiState.Loading
                    } else {
                        val summaries = GdiiCalculator.computeAllSummaries(cycles, workspace)
                        val selected = summaries.firstOrNull { it.cycle.id == selId || it.cycle.sortKey == selId }
                            ?: summaries.firstOrNull()
                        val amortization = GdiiCalculator.computeAmortization(summaries, workspace)
                        SolarUiState.Ready(
                            workspace = workspace,
                            cycles = cycles,
                            summariesDesc = summaries,
                            selectedSummary = selected,
                            amortization = amortization
                        )
                    }
                }.catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    emit(SolarUiState.Error(root.message ?: "Erro ao sincronizar dados solares."))
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = SolarUiState.Loading
        )

    init {
        bootstrap()
    }

    fun bootstrap() {
        _bootstrapError.value = null
        _workspaceId.value = null
        viewModelScope.launch {
            repository.ensureWorkspace()
                .onSuccess { id -> _workspaceId.value = id }
                .onFailure { e ->
                    _bootstrapError.value = e.localizedMessage ?: "Não foi possível abrir o espaço compartilhado."
                }
        }
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun selectCycle(cycleId: String) {
        _selectedCycleId.value = cycleId
    }

    fun cycleTheme() {
        _themePreference.value = when (_themePreference.value) {
            ThemePreference.SYSTEM -> ThemePreference.LIGHT
            ThemePreference.LIGHT -> ThemePreference.DARK
            ThemePreference.DARK -> ThemePreference.SYSTEM
        }
    }

    fun setTheme(pref: ThemePreference) {
        _themePreference.value = pref
    }

    fun toggleTransferPaid(cycle: MonthlyCycle) {
        val wsId = _workspaceId.value ?: return
        viewModelScope.launch {
            val target = !cycle.transferPaid
            repository.updateTransferPaid(wsId, cycle.sortKey, target)
                .onSuccess {
                    _events.tryEmit(
                        if (target) "Acerto de manutenção de ${cycle.referenceMonth} marcado como concluído."
                        else "Acerto de manutenção de ${cycle.referenceMonth} marcado como pendente."
                    )
                }
                .onFailure { e ->
                    _events.tryEmit("Erro ao atualizar status do acerto: ${e.localizedMessage ?: "falha"}")
                }
        }
    }

    fun saveCycle(
        cycle: MonthlyCycle,
        updatedUnits: List<ConsumerUnit>? = null,
        onDone: (() -> Unit)? = null
    ) {
        val ready = uiState.value as? SolarUiState.Ready ?: return
        viewModelScope.launch {
            var syncedUnits = false
            if (!updatedUnits.isNullOrEmpty()) {
                val ws = ready.workspace
                val wsRes = repository.updateWorkspaceSettings(
                    workspaceId = ws.id,
                    partnerCiroName = ws.partnerCiroName,
                    partnerJoaoName = ws.partnerJoaoName,
                    investedAmountBrl = ws.investedAmountBrl,
                    amortizationScope = ws.scopeEnum(),
                    siteMaintenanceQuotaBrl = ws.siteMaintenanceQuotaBrl,
                    units = updatedUnits
                )
                syncedUnits = wsRes.isSuccess
            }
            repository.saveCycle(ready.workspace, cycle)
                .onSuccess {
                    _selectedCycleId.value = cycle.sortKey
                    val extra = if (syncedUnits) " · UCs e cotas (%) atualizadas" else ""
                    _events.tryEmit("Ciclo ${cycle.referenceMonth} salvo (${cycle.statusEnum().label})$extra.")
                    onDone?.invoke()
                }
                .onFailure { e ->
                    _events.tryEmit("Erro ao salvar ciclo: ${e.localizedMessage ?: "falha"}")
                }
        }
    }

    fun deleteCycle(cycle: MonthlyCycle) {
        val wsId = _workspaceId.value ?: return
        viewModelScope.launch {
            repository.deleteCycle(wsId, cycle.sortKey)
                .onSuccess {
                    _events.tryEmit("Ciclo ${cycle.referenceMonth} excluído.")
                }
                .onFailure { e ->
                    _events.tryEmit("Erro ao excluir: ${e.localizedMessage ?: "falha"}")
                }
        }
    }

    fun updateSettings(
        partnerCiroName: String,
        partnerJoaoName: String,
        investedAmountBrl: Double,
        amortizationScope: AmortizationScope,
        siteMaintenanceQuotaBrl: Double,
        units: List<ConsumerUnit>
    ) {
        val wsId = _workspaceId.value ?: return
        viewModelScope.launch {
            repository.updateWorkspaceSettings(
                workspaceId = wsId,
                partnerCiroName = partnerCiroName,
                partnerJoaoName = partnerJoaoName,
                investedAmountBrl = investedAmountBrl,
                amortizationScope = amortizationScope,
                siteMaintenanceQuotaBrl = siteMaintenanceQuotaBrl,
                units = units
            ).onSuccess {
                _events.tryEmit("Configurações salvas na nuvem.")
            }.onFailure { e ->
                _events.tryEmit("Erro ao salvar configurações: ${e.localizedMessage ?: "falha"}")
            }
        }
    }

    fun addAllowedPartnerEmail(email: String) {
        val ready = uiState.value as? SolarUiState.Ready ?: return
        val normalized = email.trim().lowercase()
        if (!normalized.contains("@") || !normalized.contains(".")) {
            _events.tryEmit("Informe um e-mail Google válido.")
            return
        }
        viewModelScope.launch {
            val updated = (ready.workspace.allowedEmails + normalized).distinct()
            repository.updateAllowedEmails(ready.workspace, updated)
                .onSuccess { _events.tryEmit("Acesso liberado para $normalized.") }
                .onFailure { e -> _events.tryEmit("Erro ao compartilhar: ${e.localizedMessage ?: "falha"}") }
        }
    }

    fun removeAllowedPartnerEmail(email: String) {
        val ready = uiState.value as? SolarUiState.Ready ?: return
        viewModelScope.launch {
            val updated = ready.workspace.allowedEmails.filterNot { it.equals(email, ignoreCase = true) }
            repository.updateAllowedEmails(ready.workspace, updated)
                .onSuccess { _events.tryEmit("E-mail removido da sociedade.") }
                .onFailure { e -> _events.tryEmit("Erro ao remover e-mail: ${e.localizedMessage ?: "falha"}") }
        }
    }

    fun loadDemoScenario() {
        val ready = uiState.value as? SolarUiState.Ready ?: return
        viewModelScope.launch {
            repository.loadDemoScenario(ready.workspace)
                .onSuccess {
                    _selectedCycleId.value = "2026-12"
                    _events.tryEmit("Exemplo demonstrativo (12/2026) carregado.")
                }
                .onFailure { e ->
                    _events.tryEmit("Erro ao carregar exemplo: ${e.localizedMessage ?: "falha"}")
                }
        }
    }

    fun restoreSeedDec2026() = loadDemoScenario()

    fun importBackupJson(rawJson: String) {
        val ready = uiState.value as? SolarUiState.Ready ?: return
        viewModelScope.launch {
            try {
                val parsed = ReportExporter.parseBackupJson(rawJson)
                val effectiveUnits = if (parsed.units.isNotEmpty()) parsed.units else ready.workspace.units
                val wsRes = repository.updateWorkspaceSettings(
                    workspaceId = ready.workspace.id,
                    partnerCiroName = parsed.partnerCiroName,
                    partnerJoaoName = parsed.partnerJoaoName,
                    investedAmountBrl = parsed.investedAmountBrl,
                    amortizationScope = parsed.amortizationScope,
                    siteMaintenanceQuotaBrl = parsed.siteMaintenanceQuotaBrl,
                    units = effectiveUnits
                )
                if (wsRes.isFailure) {
                    _events.tryEmit("Erro ao restaurar configurações do backup.")
                    return@launch
                }
                val uniqueCycles = parsed.cycles.distinctBy { it.sortKey }
                val skippedInFile = parsed.cycles.size - uniqueCycles.size
                val dupWarnings = DuplicateGuard.findHistoryDuplicates(
                    uniqueCycles,
                    ready.workspace.copy(units = effectiveUnits)
                )
                var saved = 0
                for (c in uniqueCycles) {
                    if (repository.saveCycle(ready.workspace, c).isSuccess) saved++
                }
                val extras = buildList {
                    if (skippedInFile > 0) add("$skippedInFile mês(es) repetido(s) ignorado(s)")
                    if (dupWarnings.isNotEmpty()) add("${dupWarnings.size} alerta(s) de duplicidade no Histórico")
                }
                val suffix = if (extras.isNotEmpty()) " (${extras.joinToString("; ")})" else ""
                _events.tryEmit("Backup importado: $saved ciclo(s) sincronizado(s)$suffix.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit("Arquivo de backup inválido: ${e.localizedMessage ?: "erro"}")
            }
        }
    }

    fun notifyMessage(msg: String) {
        _events.tryEmit(msg)
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SolarViewModel(SolarRepository(context.applicationContext))
            }
        }
    }
}
