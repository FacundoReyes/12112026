package ar.edu.dai.robotmonitor.domain

enum class RobotFilter { ALL, CRITICAL }

object FleetRules {
    const val CRITICAL_BATTERY_BELOW = 20

    fun isCritical(robot: Robot): Boolean =
        robot.status == RobotStatus.ERROR || robot.battery < CRITICAL_BATTERY_BELOW

    fun apply(robots: List<Robot>, filter: RobotFilter): List<Robot> = when (filter) {
        RobotFilter.ALL -> robots
        RobotFilter.CRITICAL -> robots.filter(::isCritical)
    }
}
