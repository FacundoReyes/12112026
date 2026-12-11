package ar.edu.dai.robotmonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.RobotDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RobotUiState(
    val robots: List<RobotDto> = emptyList(),
    val loading: Boolean = false,
    val message: String = "Sin información",
    val result: String = "Sin solicitudes",
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
)

class RobotViewModel(
    application: Application,
    private val savedState: SavedStateHandle
) : AndroidViewModel(application) {

    private val repository = RobotRepository(ApiClient(MockSettings(application)))

    private val _state = MutableStateFlow(RobotUiState())
    val state: StateFlow<RobotUiState> = _state.asStateFlow()

    val search: StateFlow<String> = savedState.getStateFlow(SEARCH_KEY, "")

    private var refreshJob: Job? = null

    init {
        refresh()
    }

    fun onSearchChange(value: String) {
        savedState[SEARCH_KEY] = value
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val robots = repository.fetchRobots()
                _state.update { it.copy(robots = robots, message = "Consulta finalizada") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(robots = emptyList(), message = "Sin robots") }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun requestOperation(id: String) {
        viewModelScope.launch {
            _state.update { it.copy(result = "Enviando solicitud...") }
            val text = try {
                if (repository.requestOperation(id)) "Operación completada" else "Solicitud rechazada"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Solicitud rechazada"
            }
            _state.update { it.copy(result = text) }
        }
    }

    fun queryOperator() {
        if (_state.value.operatorLoading) return
        _state.update { it.copy(operatorLoading = true, operatorMessage = "Consultando operador...") }
        viewModelScope.launch {
            val text = try {
                repository.operatorLabel()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "No se pudo consultar el operador."
            }
            _state.update { it.copy(operatorLoading = false, operatorMessage = text) }
        }
    }

    private companion object {
        const val SEARCH_KEY = "search"
    }
}
