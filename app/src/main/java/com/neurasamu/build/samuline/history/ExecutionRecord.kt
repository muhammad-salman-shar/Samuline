package com.neurasamu.build.samuline.history

data class ExecutionRecord(
    val id: String,
    val command: String,
    val workDir: String,
    val startTime: Long,
    val endTime: Long?,
    val exitCode: Int?,
    val status: Status,
    val stdoutFile: String,
    val stderrFile: String
) {
    enum class Status(val value: String) {
        RUNNING("running"),
        SUCCESS("success"),
        FAILED("failed"),
        CANCELLED("cancelled");

        companion object {
            fun from(s: String): Status = values().firstOrNull { it.value == s } ?: FAILED
        }
    }
}
