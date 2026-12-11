package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.RobotDto

class RobotRepository(private val client: ApiClient) {

    suspend fun fetchRobots(): List<RobotDto> = client.api.obtenerRobots()

    suspend fun requestOperation(id: String): Boolean = client.api.solicitarOperacion(id).accepted

    suspend fun operatorLabel(): String {
        val public = client.operatorSource() == OperatorSource.PUBLIC
        val origin = if (public) "HTTPS público" else "Mock local"
        val api = if (public) client.publicOperator else client.mockOperator
        val operator = api.consultarOperador()
        return "$origin: ${operator.name} (${operator.username})"
    }
}
