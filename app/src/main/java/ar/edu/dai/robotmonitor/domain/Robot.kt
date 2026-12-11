package ar.edu.dai.robotmonitor.domain

enum class RobotStatus {
    IDLE, WORKING, ERROR, UNKNOWN;

    companion object {
        fun parse(raw: String): RobotStatus = entries.firstOrNull { it.name == raw && it != UNKNOWN } ?: UNKNOWN
    }
}

data class Robot(
    val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: RobotStatus,
    val updatedAt: Long
)
