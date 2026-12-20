package com.neurasamu.build.samuline.shell

sealed class BuiltInResult {
    data class Handled(val action: String, val arg: String? = null) : BuiltInResult()
    data class PassThrough(val command: String) : BuiltInResult()
    object None : BuiltInResult()
}

object ShellBuiltIns {
    private val metaHeads = setOf(
        "cd", "exit", "quit", ":q", "clear", "cls", "clearall", "reset",
        "history", "pwd", "copy", "!!", "rerun", "bg", "single", "multi",
        "live", "raw", "help", ":help", "open", "xdg-open", "start",
        "termux-open-url", "termux-open"
    )

    fun isMetaCommand(cmd: String): Boolean {
        val t = cmd.trim()
        if (t.isEmpty()) return false
        val head = t.split(Regex("\\s+"), limit = 2).firstOrNull() ?: return false
        return head in metaHeads
    }

    fun parse(raw: String): BuiltInResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return BuiltInResult.None
        if (trimmed.startsWith("\\")) {
            val stripped = trimmed.substring(1).trim()
            return if (stripped.isEmpty()) BuiltInResult.None else BuiltInResult.PassThrough(stripped)
        }
        if (trimmed.contains('\n') || trimmed.contains("&&") || trimmed.contains("||") ||
            trimmed.contains(';') || trimmed.contains('|') || trimmed.contains('>') ||
            trimmed.contains('<') || trimmed.contains('`')
        ) {
            return BuiltInResult.None
        }
        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        val head = parts[0]
        val rest = parts.getOrNull(1)?.trim() ?: ""
        return when (head) {
            "cd" -> BuiltInResult.Handled("cd", rest)
            "exit", "quit", ":q" -> BuiltInResult.Handled("exit")
            "clear", "cls" -> BuiltInResult.Handled("clear")
            "clearall", "reset" -> BuiltInResult.Handled("clearall")
            "history" -> BuiltInResult.Handled("history", rest.ifBlank { null })
            "pwd" -> BuiltInResult.Handled("pwd")
            "copy" -> BuiltInResult.Handled("copy")
            "!!", "rerun" -> BuiltInResult.Handled("rerun")
            "bg" -> BuiltInResult.Handled("bg")
            "single", "multi" -> BuiltInResult.Handled("mode", head)
            "live", "raw" -> BuiltInResult.Handled("render", head)
            "help", ":help" -> BuiltInResult.Handled("help")
            "open", "xdg-open", "start", "termux-open-url", "termux-open" ->
                BuiltInResult.Handled("open", rest.ifBlank { null })
            else -> BuiltInResult.None
        }
    }
}
