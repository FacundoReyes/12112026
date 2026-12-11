package ar.edu.dai.robotmonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.OperationOutcome
import ar.edu.dai.robotmonitor.data.RefreshResult
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.domain.Denial
import ar.edu.dai.robotmonitor.domain.FleetRules
import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.domain.RobotFilter
import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.remote.ApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface OperationUi {
    data object InProgress : OperationUi
    data class Accepted(val detail: String) : OperationUi
    data class Rejected(val detail: String) : OperationUi
    data object Unknown : OperationUi
    data class Denied(val reasons: List<Denial>) : OperationUi
}

data class RobotRow(
    val robot: Robot,
    val telemetryAgeSeconds: Long,
    val denials: List<Denial>,
    val operation: OperationUi?
)

data class Extras(
    val operations: Map<String, OperationUi> = emptyMap(),
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
)

data class RobotUiState(
    val fleet: FleetScreen = FleetScreen(FleetContent.Loading, staleError = false, syncedAt = null),
    val refreshing: Boolean = false,
    val search: String = "",
    val filter: RobotFilter = RobotFilter.ALL,
    val totalRobots: Int = 0,
    val rows: List<RobotRow> = emptyList(),
    val extras: Extras = Extras()
)

class RobotViewModel(
    application: Application,
    savedState: SavedStateHandle
) : AndroidViewModel(application) {

    private val clock: () -> Long = System::currentTimeMillis

    private val repository = RobotRepository(
        ApiClient(MockSettings(application)),
        RobotDatabase.get(application).robotDao()
    )

    private val refreshInfo = MutableStateFlow(RefreshInfo())
    private val extras = MutableStateFlow(Extras())
    private val searchFlow = savedState.getStateFlow(SEARCH_KEY, "")
    private val filterFlow = savedState.getStateFlow(FILTER_KEY, RobotFilter.ALL.name)
    private val ticker: Flow<Long> = flow {
        while (true) {
            emit(clock())
            delay(TICK_MS)
        }
    }
    private val query = combine(searchFlow, filterFlow, ticker) { search, filter, now ->
        Triple(search, RobotFilter.valueOf(filter), now)
    }
    private val latestRobots = repository.robots.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )
    private val savedStateHandle = savedState

    val state: StateFlow<RobotUiState> = combine(
        repository.robots, repository.lastSync, refreshInfo, extras, query
    ) { robots, syncedAt, refresh, extra, (search, filter, now) ->
        val screen = buildFleetScreen(robots, syncedAt, refresh)
        val content = (screen.content as? FleetContent.Data)
            ?.let { FleetContent.Data(FleetRules.apply(it.robots, filter).matching(search)) }
            ?: screen.content
        val rows = (content as? FleetContent.Data)?.robots.orEmpty().map { robot ->
            val operation = extra.operations[robot.id]
            RobotRow(
                robot = robot,
                telemetryAgeSeconds = FleetRules.telemetryAgeMs(robot, now) / 1000L,
                denials = FleetRules.denials(robot, now, operation is OperationUi.InProgress),
                operation = operation
            )
        }
        RobotUiState(screen.copy(content = content), refresh.refreshing, search, filter, robots.size, rows, extra)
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
        val robot = latestRobots.value.firstOrNull { it.id == id } ?: return
        val inFlight = extras.value.operations[id] is OperationUi.InProgress
        val denials = FleetRules.denials(robot, clock(), inFlight)
        if (denials.isNotEmpty()) {
            setOperation(id, OperationUi.Denied(denials))
            return
        }
        setOperation(id, OperationUi.InProgress)
        viewModelScope.launch {
            val outcome = repository.requestOperation(id)
            setOperation(
                id,
                when (outcome) {
                    is OperationOutcome.Accepted -> OperationUi.Accepted(outcome.detail)
                    is OperationOutcome.Rejected -> OperationUi.Rejected(outcome.detail)
                    OperationOutcome.Unknown -> OperationUi.Unknown
                }
            )
        }
    }

    private fun setOperation(id: String, value: OperationUi) {
        extras.update { it.copy(operations = it.operations + (id to value)) }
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
        const val TICK_MS = 1_000L
    }
}
