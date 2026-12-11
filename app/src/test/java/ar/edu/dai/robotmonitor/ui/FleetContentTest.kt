package ar.edu.dai.robotmonitor.ui

import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.domain.RobotStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetContentTest {
    private val atlas = Robot("R01", "Atlas", "Recepcion", 65, RobotStatus.IDLE, 0L)
    private val nexo = Robot("R02", "Nexo", "Pasillo", 15, RobotStatus.IDLE, 0L)

    @Test
    fun neverSyncedAndDownloading_isLoading() {
        val screen = buildFleetScreen(emptyList(), null, RefreshInfo(refreshing = true))
        assertEquals(FleetContent.Loading, screen.content)
    }

    @Test
    fun validEmptyFleetStored_isEmptyConfirmed() {
        val screen = buildFleetScreen(emptyList(), 1000L, RefreshInfo())
        assertEquals(FleetContent.EmptyConfirmed, screen.content)
        assertFalse(screen.staleError)
    }

    @Test
    fun neverSyncedAndFailed_isErrorWithoutData() {
        val screen = buildFleetScreen(emptyList(), null, RefreshInfo(failed = true))
        assertEquals(FleetContent.ErrorNoData, screen.content)
        assertFalse(screen.staleError)
    }

    @Test
    fun storedDataAndFailed_keepsDataAndFlagsError() {
        val screen = buildFleetScreen(listOf(atlas), 1000L, RefreshInfo(failed = true))
        assertEquals(FleetContent.Data(listOf(atlas)), screen.content)
        assertTrue(screen.staleError)
    }

    @Test
    fun confirmedEmptyAndFailed_staysEmptyConfirmedWithError() {
        val screen = buildFleetScreen(emptyList(), 1000L, RefreshInfo(failed = true))
        assertEquals(FleetContent.EmptyConfirmed, screen.content)
        assertTrue(screen.staleError)
    }

    @Test
    fun retryingAfterFailure_hidesStaleError() {
        val screen = buildFleetScreen(listOf(atlas), 1000L, RefreshInfo(refreshing = true, failed = true))
        assertFalse(screen.staleError)
    }

    @Test
    fun search_matchesNameOrIdIgnoringCase() {
        val all = listOf(atlas, nexo)
        assertEquals(listOf(atlas), all.matching("atl"))
        assertEquals(listOf(nexo), all.matching("r02"))
        assertEquals(all, all.matching(""))
        assertEquals(emptyList<Robot>(), all.matching("zzz"))
    }
}
