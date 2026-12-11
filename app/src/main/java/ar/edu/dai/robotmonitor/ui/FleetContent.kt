package ar.edu.dai.robotmonitor.ui

import ar.edu.dai.robotmonitor.domain.Robot

data class RefreshInfo(val refreshing: Boolean = false, val failed: Boolean = false)

sealed interface FleetContent {
    data object Loading : FleetContent
    data object EmptyConfirmed : FleetContent
    data object ErrorNoData : FleetContent
    data class Data(val robots: List<Robot>) : FleetContent
}

data class FleetScreen(
    val content: FleetContent,
    val staleError: Boolean,
    val syncedAt: Long?
)

fun buildFleetScreen(robots: List<Robot>, syncedAt: Long?, refresh: RefreshInfo): FleetScreen {
    val content = when {
        robots.isNotEmpty() -> FleetContent.Data(robots)
        syncedAt != null -> FleetContent.EmptyConfirmed
        refresh.failed && !refresh.refreshing -> FleetContent.ErrorNoData
        else -> FleetContent.Loading
    }
    val staleError = refresh.failed && !refresh.refreshing && content !is FleetContent.ErrorNoData
    return FleetScreen(content, staleError, syncedAt)
}

fun List<Robot>.matching(query: String): List<Robot> =
    if (query.isBlank()) this
    else filter { it.name.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true) }
