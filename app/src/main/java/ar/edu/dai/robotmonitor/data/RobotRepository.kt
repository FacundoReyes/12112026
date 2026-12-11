package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.domain.RobotStatus
import ar.edu.dai.robotmonitor.local.RobotDao
import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.RobotDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface RefreshResult {
    data object Success : RefreshResult
    data class Failure(val cause: Exception) : RefreshResult
}

class RobotRepository(
    private val client: ApiClient,
    private val dao: RobotDao,
    private val clock: () -> Long = System::currentTimeMillis
) {
    val robots: Flow<List<Robot>> = dao.observarTodos().map { list -> list.map { it.toDomain() } }

    val lastSync: Flow<Long?> = dao.observarUltimaSincronizacion()

    suspend fun refresh(): RefreshResult = try {
        val fleet = client.api.obtenerRobots()
        dao.reemplazarFlota(fleet.map { it.toEntity() }, clock())
        RefreshResult.Success
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        RefreshResult.Failure(e)
    }

    suspend fun requestOperation(id: String): Boolean = client.api.solicitarOperacion(id).accepted

    suspend fun operatorLabel(): String {
        val public = client.operatorSource() == OperatorSource.PUBLIC
        val origin = if (public) "HTTPS público" else "Mock local"
        val api = if (public) client.publicOperator else client.mockOperator
        val operator = api.consultarOperador()
        return "$origin: ${operator.name} (${operator.username})"
    }
}

private fun RobotDto.toEntity() = RobotEntity(id, name, sector, battery, status, updatedAt)

private fun RobotEntity.toDomain() = Robot(id, name, sector, battery, RobotStatus.parse(status), updatedAt)
