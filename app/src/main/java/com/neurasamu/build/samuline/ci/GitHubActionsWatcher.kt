package com.neurasamu.build.samuline.ci

enum class GhaKind { RUNNING, SUCCESS, FAILURE, CANCELLED }

data class GhaStatus(
    val kind: GhaKind,
    val runId: String?,
    val title: String,
    val summary: String
)

object GitHubActionsWatcher {
    private val runIdRegex = Regex("""(?:run|Run)(?:\s+ID)?[\s:#]*(\d{6,})""")
    private val actionsCmdRegex = Regex("""\bgh\s+(run|workflow)\b""")

    fun isActionsCommand(cmd: String): Boolean = actionsCmdRegex.containsMatchIn(cmd)

    fun parse(cmd: String, output: String): GhaStatus? {
        if (output.isBlank()) return null
        val lower = output.lowercase()
        val hasSignal = lower.contains("refreshing run status") ||
            lower.contains("github actions") ||
            lower.contains("workflow") ||
            lower.contains("completed with") ||
            Regex("""\brun\s+\d{6,}""").containsMatchIn(lower)
        if (!hasSignal && !isActionsCommand(cmd)) return null

        val runId = runIdRegex.find(output)?.groupValues?.getOrNull(1)
        val kind = when {
            lower.contains("completed with 'failure'") ||
                lower.contains("completed with \"failure\"") ||
                lower.contains("conclusion: failure") ||
                Regex("""(?m)^\s*X\s+""").containsMatchIn(output) -> GhaKind.FAILURE
            lower.contains("completed with 'success'") ||
                lower.contains("completed with \"success\"") ||
                lower.contains("conclusion: success") -> GhaKind.SUCCESS
            lower.contains("cancelled") || lower.contains("timed_out") -> GhaKind.CANCELLED
            lower.contains("in_progress") ||
                lower.contains("queued") ||
                lower.contains("refreshing run status") ||
                Regex("""(?m)^\s*\*\s+""").containsMatchIn(output) -> GhaKind.RUNNING
            else -> null
        } ?: return null

        val lines = output.lines().map { it.trim() }.filter { it.isNotBlank() }
        val titleLine = lines.lastOrNull {
            it.contains("Build", true) || it.contains("workflow", true) || it.contains("Run ", true)
        } ?: "GitHub Actions"
        val summary = lines.lastOrNull()?.take(140) ?: ""
        return GhaStatus(kind, runId, titleLine.take(90), summary)
    }
}
