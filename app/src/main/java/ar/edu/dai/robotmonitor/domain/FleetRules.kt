package ar.edu.dai.robotmonitor.domain

enum class RobotFilter { ALL, CRITICAL }

enum class Denial { NOT_IDLE, LOW_BATTERY, STALE_TELEMETRY, OPERATION_IN_FLIGHT }

object FleetRules {
    const val CRITICAL_BATTERY_BELOW = 20
    const val MIN_BATTERY_TO_OPERATE = 20
    const val MAX_TELEMETRY_AGE_MS = 30_000L

    fun telemetryAgeMs(robot: Robot, now: Long): Long = (now - robot.updatedAt).coerceAtLeast(0L)

    fun denials(robot: Robot, now: Long, operationInFlight: Boolean): List<Denial> = buildList {
        if (robot.status != RobotStatus.IDLE) add(Denial.NOT_IDLE)
        if (robot.battery < MIN_BATTERY_TO_OPERATE) add(Denial.LOW_BATTERY)
        if (telemetryAgeMs(robot, now) > MAX_TELEMETRY_AGE_MS) add(Denial.STALE_TELEMETRY)
        if (operationInFlight) add(Denial.OPERATION_IN_FLIGHT)
    }

    fun isCritical(robot: Robot): Boolean =
        robot.status == RobotStatus.ERROR || robot.battery < CRITICAL_BATTERY_BELOW

    fun apply(robots: List<Robot>, filter: RobotFilter): List<Robot> = when (filter) {
        RobotFilter.ALL -> robots
        RobotFilter.CRITICAL -> robots.filter(::isCritical)
    }
}
