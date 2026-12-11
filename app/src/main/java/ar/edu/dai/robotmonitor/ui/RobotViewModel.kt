package ar.edu.dai.robotmonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.RefreshResult
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.domain.FleetRules
import ar.edu.dai.robotmonitor.domain.RobotFilter
import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.remote.ApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Extras(
    val result: String = "Sin solicitudes",
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
)

data class RobotUiState(
    val fleet: FleetScreen = FleetScreen(FleetContent.Loading, staleError = false, syncedAt = null),
    val refreshing: Boolean = false,
    val search: String = "",
    val filter: RobotFilter = RobotFilter.ALL,
    val totalRobots: Int = 0,
    val extras: Extras = Extras()
)

class RobotViewModel(
    application: Application,
    savedState: SavedStateHandle
) : AndroidViewModel(application) {

    private val repository = RobotRepository(
        ApiClient(MockSettings(application)),
        RobotDatabase.get(application).robotDao()
    )

    private val refreshInfo = MutableStateFlow(RefreshInfo())
    private val extras = MutableStateFlow(Extras())
    private val searchFlow = savedState.getStateFlow(SEARCH_KEY, "")
    private val filterFlow = savedState.getStateFlow(FILTER_KEY, RobotFilter.ALL.name)
    private val query = combine(searchFlow, filterFlow) { search, filter ->
        search to RobotFilter.valueOf(filter)
    }
    private val savedStateHandle = savedState

    val state: StateFlow<RobotUiState> = combine(
        repository.robots, repository.lastSync, refreshInfo, extras, query
    ) { robots, syncedAt, refresh, extra, (search, filter) ->
        val screen = buildFleetScreen(robots, syncedAt, refresh)
        val content = (screen.content as? FleetContent.Data)?.let { FleetContent.Data(FleetRules.apply(it.robots, filter).matching(search)) }
            ?: screen.content
        RobotUiState(screen.copy(content = content), refresh.refreshing, search, filter, robots.size, extra)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RobotUiState())

    private var refreshJob: Job? = null

    init {
        refresh()
    }

    fun onSearchChange(value: String) {
        savedStateHandle[SEARCH_KEY] = value
    }

    fun onFilterChange(filter: RobotFilter) {
        savedStateHandle[FILTER_KEY] = filter.name
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            refreshInfo.update { it.copy(refreshing = true) }
            val result = repository.refresh()
            refreshInfo.value = RefreshInfo(refreshing = false, failed = result is RefreshResult.Failure)
        }
    }

    fun requestOperation(id: String) {
        viewModelScope.launch {
            extras.update { it.copy(result = "Enviando solicitud...") }
            val text = try {
                if (repository.requestOperation(id)) "Operación completada" else "Solicitud rechazada"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Solicitud rechazada"
            }
            extras.update { it.copy(result = text) }
        }
    }

    fun queryOperator() {
        if (extras.value.operatorLoading) return
        extras.update { it.copy(operatorLoading = true, operatorMessage = "Consultando operador...") }
        viewModelScope.launch {
            val text = try {
                repository.operatorLabel()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "No se pudo consultar el operador."
            }
            extras.update { it.copy(operatorLoading = false, operatorMessage = text) }
        }
    }

    private companion object {
        const val SEARCH_KEY = "search"
        const val FILTER_KEY = "filter"
    }
}
