package com.neurasamu.build.samuline.exec

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.neurasamu.build.samuline.ci.GhaKind
import com.neurasamu.build.samuline.ci.GitHubActionsWatcher
import com.neurasamu.build.samuline.data.SaMulinePrefs
import com.neurasamu.build.samuline.history.ExecutionRecord
import com.neurasamu.build.samuline.history.HistoryRepository
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ExecutionManager(private val context: Context) {
    private val repo = HistoryRepository(context)
    private val prefs = SaMulinePrefs(context)
    private val executor = Executors.newScheduledThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = ConcurrentHashMap<String, RunningExec>()
    @Volatile private var shutDown = false

    var onLiveUpdate: ((String, String) -> Unit)? = null
    var onExecutionFinished: ((String) -> Unit)? = null

    private class RunningExec(
        val record: ExecutionRecord,
        val outFile: File,
        val errFile: File,
        val exitFile: File,
        val pwdFile: File,
        val pidFile: File,
        val branchFile: File,
        var lastOutLen: Long = -1L,
        var lastErrLen: Long = -1L,
        var lastCombined: String = "",
        var lastGhaKind: GhaKind? = null,
        var lastGhaSummary: String = ""
    )

    fun start(command: String, currentDir: String): String {
        val execId = UUID.randomUUID().toString()
        val execDir = File(getExternalExecDir(), execId).apply { mkdirs() }
        val scriptFile = File(execDir, "script.sh")
        val outFile = File(execDir, "stdout.log")
        val errFile = File(execDir, "stderr.log")
        val pidFile = File(execDir, "pid.txt")
        val pwdFile = File(execDir, "pwd.txt")
        val branchFile = File(execDir, "branch.txt")
        val exitFile = File(execDir, "exit.txt")

        val workDir = if (currentDir.isNotBlank()) currentDir else prefs.termuxHome
        val escaped = workDir.replace("\\", "\\\\").replace("\"", "\\\"")
        val homeEscaped = prefs.termuxHome.replace("\\", "\\\\").replace("\"", "\\\"")

        val autoWatch = prefs.autoWatch && command.contains("git push") && !command.contains("gh run")
        val repoCfg = prefs.ghRepo.trim()

        val script = StringBuilder().apply {
            append("cd \"")
            append(escaped)
            append("\" 2>/dev/null || cd \"")
            append(homeEscaped)
            append("\"\n")
            append("export TERM=xterm-256color\n")
            append("export COLORTERM=truecolor\n")
            append("export FORCE_COLOR=1\n")
            append("echo \$\$ > \"")
            append(pidFile.absolutePath)
            append("\"\n")
            append("{\n")
            append(command)
            append("\n")
            append("__SAMULINE_RC=\$?\n")
            if (autoWatch) {
                append("if [ \$__SAMULINE_RC -eq 0 ] && command -v gh >/dev/null 2>&1; then\n")
                if (repoCfg.isNotEmpty()) {
                    append("  REPO=\"")
                    append(repoCfg)
                    append("\"\n")
                } else {
                    append("  REPO=\$(git remote get-url origin 2>/dev/null | sed -E 's#.*github.com[:/]([^/]+/[^/.]+).*#\\1#')\n")
                }
                append("  if [ -n \"\$REPO\" ]; then\n")
                append("    RID=\$(gh run list --repo \"\$REPO\" --limit 1 --json databaseId --jq '.[0].databaseId' 2>/dev/null)\n")
                append("    if [ -n \"\$RID\" ]; then gh run watch \"\$RID\" --repo \"\$REPO\" --exit-status; fi\n")
                append("  fi\n")
                append("fi\n")
            }
            append("(exit \$__SAMULINE_RC)\n")
            append("} > \"")
            append(outFile.absolutePath)
            append("\" 2> \"")
            append(errFile.absolutePath)
            append("\"\n")
            append("RC=\$?\n")
            append("pwd > \"")
            append(pwdFile.absolutePath)
            append("\"\n")
            append("git rev-parse --abbrev-ref HEAD 2>/dev/null > \"")
            append(branchFile.absolutePath)
            append("\" || : > \"")
            append(branchFile.absolutePath)
            append("\"\n")
            append("echo \$RC > \"")
            append(exitFile.absolutePath)
            append("\"\n")
        }.toString()

        try {
            scriptFile.writeText(script)
        } catch (e: Exception) {
            val failed = ExecutionRecord(
                id = execId,
                command = command,
                workDir = workDir,
                startTime = System.currentTimeMillis(),
                endTime = System.currentTimeMillis(),
                exitCode = -1,
                status = ExecutionRecord.Status.FAILED,
                stdoutFile = outFile.absolutePath,
                stderrFile = errFile.absolutePath
            )
            repo.insert(failed)
            NotificationHelper.notifyFinished(context, command, "Failed", -1)
            mainHandler.post { onExecutionFinished?.invoke(execId) }
            return execId
        }

        val record = ExecutionRecord(
            id = execId,
            command = command,
            workDir = workDir,
            startTime = System.currentTimeMillis(),
            endTime = null,
            exitCode = null,
            status = ExecutionRecord.Status.RUNNING,
            stdoutFile = outFile.absolutePath,
            stderrFile = errFile.absolutePath
        )
        repo.insert(record)

        val runningExec = RunningExec(record, outFile, errFile, exitFile, pwdFile, pidFile, branchFile)
        running[execId] = runningExec

        try {
            ExecutionService.start(context, command)
            TermuxRunner.run(context, scriptFile, prefs.termuxHome)
        } catch (e: Exception) {
            val failed = record.copy(
                endTime = System.currentTimeMillis(),
                exitCode = -1,
                status = ExecutionRecord.Status.FAILED
            )
            repo.update(failed)
            running.remove(execId)
            if (running.isEmpty()) ExecutionService.stop(context)
            NotificationHelper.notifyFinished(context, command, "Failed", -1)
            mainHandler.post { onExecutionFinished?.invoke(execId) }
            return execId
        }

        schedulePoll(execId, 300)

        try {
            executor.schedule({
                try {
                    val current = running[execId]
                    if (current != null && !current.exitFile.exists() && !current.pidFile.exists() && !current.outFile.exists()) {
                        val dbRec = repo.getById(execId)
                        if (dbRec != null && dbRec.status == ExecutionRecord.Status.RUNNING) {
                            val updated = dbRec.copy(
                                endTime = System.currentTimeMillis(),
                                exitCode = -1,
                                status = ExecutionRecord.Status.FAILED
                            )
                            repo.update(updated)
                            running.remove(execId)
                            if (running.isEmpty()) ExecutionService.stop(context)
                            NotificationHelper.notifyFinished(context, command, "Failed", -1)
                            mainHandler.post {
                                onLiveUpdate?.invoke(
                                    execId,
                                    "[Error] Termux did not start the script.\n" +
                                        "1. allow-external-apps=true in ~/.termux/termux.properties\n" +
                                        "2. Force-stop Termux and reopen once after setting\n" +
                                        "3. RUN_COMMAND permission granted\n" +
                                        "4. Storage access granted to SaMuline"
                                )
                                onExecutionFinished?.invoke(execId)
                            }
                        }
                    }
                } catch (_: Exception) {}
            }, 10000, TimeUnit.MILLISECONDS)
        } catch (_: Exception) {}

        return execId
    }

    private fun schedulePoll(execId: String, delayMs: Long) {
        if (shutDown) return
        try {
            executor.schedule({
                try { pollOnce(execId) } catch (_: Exception) {}
            }, delayMs, TimeUnit.MILLISECONDS)
        } catch (_: Exception) {}
    }

    private fun pollOnce(execId: String) {
        if (shutDown) return
        val re = running[execId] ?: return

        val outLen = if (re.outFile.exists()) re.outFile.length() else 0L
        val errLen = if (re.errFile.exists()) re.errFile.length() else 0L
        val exitExists = re.exitFile.exists()

        if (outLen != re.lastOutLen || errLen != re.lastErrLen || exitExists) {
            re.lastOutLen = outLen
            re.lastErrLen = errLen
            val outText = safeRead(re.outFile)
            val errText = safeRead(re.errFile)
            val combined = buildCombined(outText, errText)
            if (combined != re.lastCombined) {
                re.lastCombined = combined
                mainHandler.post { onLiveUpdate?.invoke(execId, combined) }
            }

            val gha = GitHubActionsWatcher.parse(re.record.command, combined)
            if (gha != null && gha.kind == GhaKind.RUNNING) {
                if (re.lastGhaKind != GhaKind.RUNNING || re.lastGhaSummary != gha.summary) {
                    re.lastGhaKind = GhaKind.RUNNING
                    re.lastGhaSummary = gha.summary
                    NotificationHelper.notifyGhaProgress(context, gha, execId)
                }
            }
        }

        if (exitExists) {
            try { Thread.sleep(80) } catch (_: Exception) {}
            val finalOut = safeRead(re.outFile)
            val finalErr = safeRead(re.errFile)
            val exitCode = safeRead(re.exitFile).trim().toIntOrNull() ?: -1
            val newWorkDir = safeRead(re.pwdFile).trim()
            val newBranch = safeRead(re.branchFile).trim()
            if (newBranch.isNotEmpty()) prefs.lastBranch = newBranch

            val current = repo.getById(execId)
            if (current != null && current.status == ExecutionRecord.Status.CANCELLED) {
                running.remove(execId)
                if (running.isEmpty()) ExecutionService.stop(context)
                mainHandler.post { onExecutionFinished?.invoke(execId) }
                return
            }

            val status = if (exitCode == 0) ExecutionRecord.Status.SUCCESS else ExecutionRecord.Status.FAILED
            val updated = re.record.copy(
                endTime = System.currentTimeMillis(),
                exitCode = exitCode,
                status = status,
                workDir = if (newWorkDir.isNotBlank()) newWorkDir else re.record.workDir
            )
            repo.update(updated)
            running.remove(execId)
            if (running.isEmpty()) ExecutionService.stop(context)
            NotificationHelper.notifyFinished(
                context,
                updated.command,
                if (status == ExecutionRecord.Status.SUCCESS) "Success" else "Failed",
                exitCode
            )

            val finalCombined = buildCombined(finalOut, finalErr) + "\n\n[Exit code: " + exitCode + "]"
            val finalGha = GitHubActionsWatcher.parse(updated.command, finalCombined)
            if (finalGha != null && finalGha.kind != GhaKind.RUNNING) {
                NotificationHelper.notifyGhaFinished(context, finalGha, execId, updated.command)
            }

            mainHandler.post {
                onLiveUpdate?.invoke(execId, finalCombined)
                onExecutionFinished?.invoke(execId)
            }
            return
        }

        schedulePoll(execId, 300)
    }

    fun cancel(execId: String) {
        val re = running[execId] ?: return
        val outText = safeRead(re.outFile)
        val errText = safeRead(re.errFile)
        val pid = safeRead(re.pidFile).trim()

        val current = repo.getById(execId)
        if (current != null && current.status == ExecutionRecord.Status.RUNNING) {
            val updated = current.copy(
                endTime = System.currentTimeMillis(),
                exitCode = 130,
                status = ExecutionRecord.Status.CANCELLED
            )
            repo.update(updated)
        }
        running.remove(execId)
        if (running.isEmpty()) ExecutionService.stop(context)
        NotificationHelper.notifyFinished(context, re.record.command, "Cancelled", 130)

        try {
            if (pid.isNotEmpty()) {
                val parentDir = re.outFile.parentFile ?: return
                val killScript = File(parentDir, "cancel.sh")
                killScript.writeText(
                    "PID=" + pid + "\n" +
                        "if [ -n \"\$PID\" ]; then\n" +
                        "  pkill -TERM -P \$PID 2>/dev/null\n" +
                        "  kill -TERM \$PID 2>/dev/null\n" +
                        "  sleep 1\n" +
                        "  kill -KILL \$PID 2>/dev/null\n" +
                        "fi\n"
                )
                TermuxRunner.run(context, killScript, prefs.termuxHome)
            }
        } catch (_: Exception) {}

        val finalCombined = buildCombined(outText, errText) + "\n\n[Cancelled]"
        mainHandler.post {
            onLiveUpdate?.invoke(execId, finalCombined)
            onExecutionFinished?.invoke(execId)
        }
    }

    fun getLiveOutput(execId: String): String {
        val re = running[execId] ?: return ""
        return buildCombined(safeRead(re.outFile), safeRead(re.errFile))
    }

    fun getCurrentWorkDir(): String {
        return try {
            repo.getLastWorkDir() ?: prefs.termuxHome
        } catch (_: Exception) {
            prefs.termuxHome
        }
    }

    fun getCurrentBranch(): String = prefs.lastBranch

    fun getRepository(): HistoryRepository = repo

    private fun getExternalExecDir(): File {
        val base = android.os.Environment.getExternalStorageDirectory()
        val dir = File(base, "SaMuline/exec")
        dir.mkdirs()
        return dir
    }

    private fun safeRead(file: File): String {
        return try {
            if (file.exists()) file.readText() else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun buildCombined(stdout: String, stderr: String): String {
        if (stderr.isEmpty()) return stdout
        val sb = StringBuilder()
        if (stdout.isNotEmpty()) {
            sb.append(stdout)
            if (!stdout.endsWith("\n")) sb.append("\n")
        }
        sb.append("[STDERR]\n")
        sb.append(stderr)
        return sb.toString()
    }

    fun shutdown() {
        shutDown = true
        try { executor.shutdownNow() } catch (_: Exception) {}
    }
}
