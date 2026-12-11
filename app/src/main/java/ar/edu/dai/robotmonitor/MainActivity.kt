package ar.edu.dai.robotmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ar.edu.dai.robotmonitor.domain.Denial
import ar.edu.dai.robotmonitor.domain.FleetRules
import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.domain.RobotFilter
import ar.edu.dai.robotmonitor.ui.FleetContent
import ar.edu.dai.robotmonitor.ui.FleetScreen
import ar.edu.dai.robotmonitor.ui.OperationUi
import ar.edu.dai.robotmonitor.ui.RobotUiState
import ar.edu.dai.robotmonitor.ui.RobotViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: RobotViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF174C72))) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                RobotScreen(
                    state = state,
                    onSearchChange = viewModel::onSearchChange,
                    onFilterChange = viewModel::onFilterChange,
                    onRefresh = viewModel::refresh,
                    onQueryOperator = viewModel::queryOperator,
                    onRequestOperation = viewModel::requestOperation
                )
            }
        }
    }
}

@Composable
fun RobotScreen(
    state: RobotUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (RobotFilter) -> Unit,
    onRefresh: () -> Unit,
    onQueryOperator: () -> Unit,
    onRequestOperation: (String) -> Unit
) {
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Robot Operations Monitor", style = MaterialTheme.typography.headlineSmall)
                Text("DAI · Proyecto base", style = MaterialTheme.typography.labelMedium)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Operador", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(onClick = onQueryOperator,
                            enabled = !state.extras.operatorLoading) { Text("Consultar operador") }
                        if (state.extras.operatorLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(state.extras.operatorMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                OutlinedTextField(value = state.search, onValueChange = onSearchChange,
                    label = { Text("Buscar por nombre o ID") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter == RobotFilter.ALL,
                        onClick = { onFilterChange(RobotFilter.ALL) },
                        label = { Text("Todos") }
                    )
                    FilterChip(
                        selected = state.filter == RobotFilter.CRITICAL,
                        onClick = { onFilterChange(RobotFilter.CRITICAL) },
                        label = { Text("Críticos") }
                    )
                }
            }
            item {
                Button(onClick = onRefresh, enabled = !state.refreshing,
                    modifier = Modifier.fillMaxWidth()) { Text("Actualizar") }
                if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(fleetMessage(state.fleet), style = MaterialTheme.typography.bodyMedium)
                if (state.fleet.staleError) {
                    Text("No se pudo actualizar. Se muestran los últimos datos guardados.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            val content = state.fleet.content
            if (content is FleetContent.Data) {
                item {
                    Text("Robots: ${content.robots.size} de ${state.totalRobots}",
                        style = MaterialTheme.typography.titleMedium)
                }
                if (content.robots.isEmpty()) {
                    item { Text("Ningún robot coincide con el filtro o la búsqueda.") }
                }
                items(content.robots, key = { it.id }) { robot ->
                    val operation = state.extras.operations[robot.id]
                    RobotCard(
                        robot = robot,
                        now = state.now,
                        operation = operation,
                        onOperation = { onRequestOperation(robot.id) }
                    )
                }
            }
        }
    }
}

private fun fleetMessage(fleet: FleetScreen): String {
    val synced = fleet.syncedAt?.let {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
    }
    return when (fleet.content) {
        FleetContent.Loading -> "Cargando flota..."
        FleetContent.ErrorNoData -> "No se pudo obtener la flota y no hay datos guardados."
        FleetContent.EmptyConfirmed -> "Flota vacía confirmada (última consulta $synced)."
        is FleetContent.Data -> "Última consulta exitosa: $synced"
    }
}

private fun denialText(denial: Denial): String = when (denial) {
    Denial.NOT_IDLE -> "El robot no está en estado IDLE."
    Denial.LOW_BATTERY -> "Batería menor a ${FleetRules.MIN_BATTERY_TO_OPERATE}%."
    Denial.STALE_TELEMETRY -> "Telemetría con más de ${FleetRules.MAX_TELEMETRY_AGE_MS / 1000} s de antigüedad."
    Denial.OPERATION_IN_FLIGHT -> "Ya hay una solicitud en curso para este robot."
}

private fun operationText(operation: OperationUi): String = when (operation) {
    OperationUi.InProgress -> "Solicitud en curso..."
    is OperationUi.Accepted -> "Solicitud aceptada (${operation.detail}). La aceptación no confirma que el robot ya ejecutó la operación."
    is OperationUi.Rejected -> "Solicitud rechazada: ${operation.detail}"
    OperationUi.Unknown -> "Resultado desconocido: falló la comunicación. No se sabe si el robot recibió la solicitud y no se reenvió."
    is OperationUi.Denied -> "No se envió la solicitud: " + operation.reasons.joinToString(" ") { denialText(it) }
}

@Composable
private fun RobotCard(
    robot: Robot,
    now: Long,
    operation: OperationUi?,
    onOperation: () -> Unit
) {
    val denials = FleetRules.denials(robot, now, operation is OperationUi.InProgress)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium)
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status.name}")
            LinearProgressIndicator(progress = { (robot.battery / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth())
            val seconds = FleetRules.telemetryAgeMs(robot, now) / 1000L
            Text("Antigüedad de la telemetría: ${seconds}s", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onOperation, enabled = denials.isEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text("Solicitar operación")
            }
            if (denials.isNotEmpty() && operation !is OperationUi.InProgress) {
                Text(denials.joinToString(" ") { denialText(it) },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (operation != null) {
                Text(operationText(operation), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
