package com.neurasamu.build.samuline.shell

data class LintWarning(
    val id: String,
    val message: String,
    val suggestion: String,
    val fixedCommand: String? = null
)

data class LintResult(
    val warnings: List<LintWarning>,
    val isDestructive: Boolean = false,
    val destructiveReason: String? = null
)

data class FixSuggestion(
    val title: String,
    val actionLabel: String?,
    val suggestedCommand: String?,
    val explanation: String
)

object CommandCompatibilityChecker {

    private val pkgMap = mapOf(
        "python3" to "python",
        "pip3" to "python-pip",
        "build-essential" to "clang make",
        "gcc" to "clang",
        "g++" to "clang",
        "sqlite3" to "sqlite",
        "openjdk-17-jdk" to "openjdk-17",
        "openjdk-17-jre" to "openjdk-17",
        "nodejs" to "nodejs",
        "curl" to "curl",
        "wget" to "wget",
        "git" to "git",
        "jq" to "jq",
        "gh" to "gh",
        "vim" to "vim",
        "nano" to "nano"
    )

    private fun mapPkg(pkg: String): String = pkgMap[pkg] ?: pkg

    fun lint(command: String): LintResult {
        val warnings = mutableListOf<LintWarning>()
        var destructive = false
        var destructiveReason: String? = null

        val trimmed = command.trim()
        if (trimmed.isEmpty()) return LintResult(emptyList())

        val compact = trimmed.replace(Regex("\\s+"), " ")
        if (Regex("""rm\s+-[a-zA-Z]*r[a-zA-Z]*f[a-zA-Z]*\s+/(\s|$)""").containsMatchIn(compact) ||
            Regex("""rm\s+-[a-zA-Z]*f[a-zA-Z]*r[a-zA-Z]*\s+/(\s|$)""").containsMatchIn(compact) ||
            Regex("""rm\s+-[a-zA-Z]*r[a-zA-Z]*f[a-zA-Z]*\s+~(\s|$)""").containsMatchIn(compact) ||
            Regex("""rm\s+-[a-zA-Z]*r[a-zA-Z]*f[a-zA-Z]*\s+\${'$'}HOME(\s|$)""").containsMatchIn(compact)
        ) {
            destructive = true
            destructiveReason = "This command recursively deletes root, home, or HOME directory."
        }
        if (compact.contains(":(){ :|:& };:") || compact.contains(":(){:|:&};:")) {
            destructive = true
            destructiveReason = "Fork bomb pattern detected."
        }

        // Skip compatibility lint for multiline scripts/heredocs so source code inside heredocs never false-triggers.
        if (trimmed.contains('\n') || trimmed.contains("<<") || trimmed.contains("EOF")) {
            return LintResult(emptyList(), destructive, destructiveReason)
        }

        val segments = trimmed.split(Regex("""\n|&&|\|\||;|\|"""))
        for (rawSeg in segments) {
            val seg = rawSeg.trim()
            if (seg.isEmpty() || seg.startsWith("#")) continue
            val tokens = seg.split(Regex("\\s+"))
            val head = tokens.firstOrNull() ?: continue

            if (head == "sudo" && tokens.size > 1) {
                val fixed = seg.removePrefix("sudo").trim()
                warnings.add(
                    LintWarning(
                        id = "sudo",
                        message = "Non-rooted Termux does not support sudo.",
                        suggestion = "Remove sudo (or use tsu only on rooted devices).",
                        fixedCommand = command.replace(seg, fixed)
                    )
                )
                continue
            }

            val wrongPkgMgrs = setOf("apt", "apt-get", "yum", "dnf", "pacman", "brew", "snap", "apk", "winget", "choco")
            if (head in wrongPkgMgrs) {
                val isInstall = when (head) {
                    "pacman" -> seg.contains(" -S")
                    "apk" -> seg.contains(" add")
                    else -> seg.contains("install") || seg.contains("add")
                }
                if (isInstall) {
                    val pkgTokens = tokens.dropWhile { it != "install" && it != "add" && it != "-S" }
                        .drop(1)
                        .filter { !it.startsWith("-") }
                    val mapped = pkgTokens.joinToString(" ") { mapPkg(it) }.ifBlank { "<package>" }
                    val fixedSeg = "pkg install -y $mapped"
                    warnings.add(
                        LintWarning(
                            id = "pkgmgr",
                            message = "Termux uses pkg instead of $head.",
                            suggestion = "Use: $fixedSeg",
                            fixedCommand = command.replace(seg, fixedSeg)
                        )
                    )
                    continue
                }
            }

            if (head == "systemctl" || head == "service" || head == "journalctl") {
                warnings.add(
                    LintWarning(
                        id = "systemd",
                        message = "Android/Termux does not have systemd.",
                        suggestion = "Run foreground or background it with: nohup <cmd> >/dev/null 2>&1 &",
                        fixedCommand = null
                    )
                )
                continue
            }

            if (head == "powershell" || head == "cmd" || head == "dir" || head == "ipconfig" ||
                seg.contains("C:\\", true)
            ) {
                val fixedSeg = when (head) {
                    "dir" -> "ls -la " + tokens.drop(1).joinToString(" ")
                    "ipconfig" -> "ifconfig || ip addr"
                    else -> null
                }
                warnings.add(
                    LintWarning(
                        id = "windows",
                        message = "Windows-style command or path detected.",
                        suggestion = "Use POSIX bash equivalents (ls, ip a, /sdcard/...).",
                        fixedCommand = if (fixedSeg != null) command.replace(seg, fixedSeg.trim()) else null
                    )
                )
                continue
            }

            if (seg.contains("/bin/bash") || seg.contains("/usr/bin/") || seg.contains("/etc/") || seg.contains("/tmp/")) {
                warnings.add(
                    LintWarning(
                        id = "fhs",
                        message = "Hardcoded Linux FHS path detected; Termux uses \${'$'}PREFIX.",
                        suggestion = "Use \${'$'}PREFIX/bin/..., \${'$'}PREFIX/etc/..., \${'$'}TMPDIR, or termux-fix-shebang.",
                        fixedCommand = null
                    )
                )
            }

            if (head in setOf("xclip", "xsel", "pbcopy", "wl-copy") || seg.contains("notify-send")) {
                val fixedSeg = when {
                    head == "xclip" || head == "xsel" -> "termux-clipboard-get"
                    head == "pbcopy" || head == "wl-copy" -> "termux-clipboard-set"
                    seg.contains("notify-send") -> "termux-notification --title \"Notification\""
                    else -> null
                }
                warnings.add(
                    LintWarning(
                        id = "gui",
                        message = "Desktop GUI/clipboard tool not available in Termux.",
                        suggestion = "Use termux-clipboard-set/get or termux-notification (requires termux-api).",
                        fixedCommand = if (fixedSeg != null) command.replace(seg, fixedSeg) else null
                    )
                )
            }

            if (seg.contains("/sdcard/", true) && (head == "chmod" || seg.startsWith("./"))) {
                warnings.add(
                    LintWarning(
                        id = "noexec",
                        message = "Shared storage (/sdcard) is usually mounted noexec.",
                        suggestion = "Run with bash script.sh or copy the file into \${'$'}HOME first.",
                        fixedCommand = if (head == "chmod") null else seg.replace("./", "bash ")
                    )
                )
            }
        }

        return LintResult(warnings.distinctBy { it.id }, destructive, destructiveReason)
    }

    fun analyzeFailure(
        command: String,
        workDir: String,
        exitCode: Int?,
        stderr: String,
        stdout: String
    ): List<FixSuggestion> {
        val text = stderr + "\n" + stdout
        val fixes = mutableListOf<FixSuggestion>()
        val lower = text.lowercase()

        if (exitCode == 127 || lower.contains("command not found") ||
            (lower.contains("no command") && lower.contains("found, did you mean"))
        ) {
            val missing = extractMissingCommand(text)
            if (missing != null) {
                val pkg = mapPkg(missing)
                fixes.add(
                    FixSuggestion(
                        title = "Missing command: $missing",
                        actionLabel = "Install $pkg",
                        suggestedCommand = "pkg install -y $pkg",
                        explanation = "Install the package that provides '$missing' in Termux."
                    )
                )
            }
        }

        if (lower.contains("bad interpreter") && (text.contains("/bin/bash") || text.contains("/usr/bin/env"))) {
            val file = extractFileFromError(text)
            fixes.add(
                FixSuggestion(
                    title = "Bad shebang interpreter",
                    actionLabel = "Fix Shebang",
                    suggestedCommand = "termux-fix-shebang ${file ?: "script.sh"}",
                    explanation = "Rewrite the shebang line to Termux's \${'$'}PREFIX path."
                )
            )
        }

        if (text.contains("\r") || lower.contains("\$'\\r': command not found") || lower.contains("^m")) {
            val file = extractFileFromError(text) ?: command.substringAfterLast(" ").trim().ifBlank { "script.sh" }
            fixes.add(
                FixSuggestion(
                    title = "Windows CRLF line endings detected",
                    actionLabel = "Strip CRLF",
                    suggestedCommand = "sed -i 's/\\r\$//' $file",
                    explanation = "Convert CRLF to LF so bash can execute the script."
                )
            )
        }

        if (lower.contains("permission denied") && (text.contains("/sdcard") || text.contains("~/storage"))) {
            fixes.add(
                FixSuggestion(
                    title = "Storage permission issue",
                    actionLabel = "Setup Storage",
                    suggestedCommand = "termux-setup-storage",
                    explanation = "Grant Termux shared storage access and ensure SaMuline has MANAGE_EXTERNAL_STORAGE."
                )
            )
        }

        if (lower.contains("dubious ownership")) {
            fixes.add(
                FixSuggestion(
                    title = "Git dubious ownership",
                    actionLabel = "Trust Repo",
                    suggestedCommand = "git config --global --add safe.directory \"$workDir\"",
                    explanation = "Mark this repository directory as safe for git."
                )
            )
        }

        if (lower.contains("not logged into any github hosts") || lower.contains("gh auth login")) {
            fixes.add(
                FixSuggestion(
                    title = "GitHub CLI not authenticated",
                    actionLabel = "Run gh auth login",
                    suggestedCommand = "gh auth login",
                    explanation = "Authenticate GitHub CLI using device login."
                )
            )
        }

        if (lower.contains("termux-api") || (command.contains("termux-") && lower.contains("not found"))) {
            fixes.add(
                FixSuggestion(
                    title = "Termux:API command missing",
                    actionLabel = "Install termux-api",
                    suggestedCommand = "pkg install -y termux-api",
                    explanation = "Also install the Termux:API companion app from F-Droid/GitHub."
                )
            )
        }

        if (lower.contains("no space left on device") || lower.contains("enotempty")) {
            fixes.add(
                FixSuggestion(
                    title = "Storage full or directory busy",
                    actionLabel = null,
                    suggestedCommand = null,
                    explanation = "Free up storage space or remove the target directory before retrying."
                )
            )
        }

        return fixes.distinctBy { it.title }
    }

    private fun extractMissingCommand(text: String): String? {
        Regex("""([\w.-]+): (?:command )?not found""").find(text)?.let { return it.groupValues[1] }
        Regex("""No command ([\w.-]+) found""").find(text)?.let { return it.groupValues[1] }
        return null
    }

    private fun extractFileFromError(text: String): String? {
        val m = Regex("""(?:bad interpreter:\s*|cannot execute\s*|:\s*)([^\s:]+\.(?:sh|py|pl))""").find(text)
        return m?.groupValues?.getOrNull(1)
    }

    fun buildAiErrorPrompt(
        command: String,
        workDir: String,
        exitCode: Int?,
        stderr: String,
        stdout: String
    ): String {
        val stripAnsi = Regex("""\u001B\[[0-9;]*[A-Za-z]""")
        val cleanErr = stripAnsi.replace(stderr, "").trim()
        val cleanOut = stripAnsi.replace(stdout, "").trim()
        val tailSource = cleanErr.ifEmpty { cleanOut }
        val tail = tailSource.lines().takeLast(30).joinToString("\n")
        return buildString {
            append("Command: ").append(command).append("\n")
            append("Work dir: ").append(workDir).append("\n")
            append("Exit code: ").append(exitCode ?: -1).append("\n")
            append("Environment: Android / Termux via SaMuline\n")
            append("Error output:\n")
            append(tail.ifEmpty { "(no output)" })
        }
    }
}
