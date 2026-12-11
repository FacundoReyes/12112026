package ar.edu.dai.robotmonitor.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetRulesTest {
    private fun robot(id: String, battery: Int, status: RobotStatus) =
        Robot(id, id, "S", battery, status, 0L)

    @Test
    fun batteryExactlyTwenty_isNotCritical() {
        assertFalse(FleetRules.isCritical(robot("A", 20, RobotStatus.IDLE)))
    }

    @Test
    fun batteryNineteen_isCritical() {
        assertTrue(FleetRules.isCritical(robot("A", 19, RobotStatus.IDLE)))
    }

    @Test
    fun errorStatusWithFullBattery_isCritical() {
        assertTrue(FleetRules.isCritical(robot("A", 100, RobotStatus.ERROR)))
    }

    @Test
    fun workingWithGoodBattery_isNotCritical() {
        assertFalse(FleetRules.isCritical(robot("A", 80, RobotStatus.WORKING)))
    }

    @Test
    fun filterCritical_keepsOnlyCriticalAndAllKeepsEverything() {
        val atlas = robot("R01", 65, RobotStatus.IDLE)
        val nexo = robot("R02", 15, RobotStatus.IDLE)
        val orion = robot("R03", 80, RobotStatus.ERROR)
        val all = listOf(atlas, nexo, orion)
        assertEquals(listOf(nexo, orion), FleetRules.apply(all, RobotFilter.CRITICAL))
        assertEquals(all, FleetRules.apply(all, RobotFilter.ALL))
    }
}

class OperationDenialTest {
    private val now = 1_000_000L
    private fun robot(battery: Int = 65, status: RobotStatus = RobotStatus.IDLE, ageMs: Long = 2_000L) =
        Robot("R01", "Atlas", "S", battery, status, now - ageMs)

    @Test
    fun allConditionsMet_hasNoDenials() {
        assertEquals(emptyList<Denial>(), FleetRules.denials(robot(), now, false))
    }

    @Test
    fun telemetryExactlyThirtySeconds_isAllowed() {
        assertEquals(emptyList<Denial>(), FleetRules.denials(robot(ageMs = 30_000L), now, false))
    }

    @Test
    fun telemetryThirtySecondsAndOneMs_isDenied() {
        assertEquals(listOf(Denial.STALE_TELEMETRY), FleetRules.denials(robot(ageMs = 30_001L), now, false))
    }

    @Test
    fun batteryExactlyTwenty_isAllowedAndNineteenIsDenied() {
        assertEquals(emptyList<Denial>(), FleetRules.denials(robot(battery = 20), now, false))
        assertEquals(listOf(Denial.LOW_BATTERY), FleetRules.denials(robot(battery = 19), now, false))
    }

    @Test
    fun workingOrErrorStatus_isDenied() {
        assertEquals(listOf(Denial.NOT_IDLE), FleetRules.denials(robot(status = RobotStatus.WORKING), now, false))
        assertEquals(listOf(Denial.NOT_IDLE), FleetRules.denials(robot(status = RobotStatus.ERROR), now, false))
    }

    @Test
    fun operationInFlight_isDenied() {
        assertEquals(listOf(Denial.OPERATION_IN_FLIGHT), FleetRules.denials(robot(), now, true))
    }

    @Test
    fun severalFailures_reportEveryReason() {
        val reasons = FleetRules.denials(robot(10, RobotStatus.ERROR, 60_000L), now, true)
        assertEquals(
            listOf(Denial.NOT_IDLE, Denial.LOW_BATTERY, Denial.STALE_TELEMETRY, Denial.OPERATION_IN_FLIGHT),
            reasons
        )
    }

    @Test
    fun futureTimestamp_countsAsZeroAge() {
        assertEquals(0L, FleetRules.telemetryAgeMs(robot(ageMs = -5_000L), now))
    }
}
