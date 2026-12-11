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
