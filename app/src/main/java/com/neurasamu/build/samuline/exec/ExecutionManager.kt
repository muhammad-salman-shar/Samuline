package com.neurasamu.build.samuline.exec

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.neurasamu.build.samuline.history.ExecutionRecord
import com.neurasamu.build.samuline.history.HistoryRepository
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ExecutionManager(private val context: Context) {
    private val repo = HistoryRepository(context)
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
        val pidFile: File
    )

    fun start(command: String, currentDir: String): String {
        val execId = UUID.randomUUID().toString()
        val execDir = File(getExternalExecDir(), execId).apply { mkdirs() }
        val scriptFile = File(execDir, "script.sh")
        val outFile = File(execDir, "stdout.log")
        val errFile = File(execDir, "stderr.log")
        val pidFile = File(execDir, "pid.txt")
        val pwdFile = File(execDir, "pwd.txt")
        val exitFile = File(execDir, "exit.txt")

        val workDir = if (currentDir.isNotBlank()) currentDir else TermuxRunner.TERMUX_HOME
        val escaped = workDir.replace("\\", "\\\\").replace("\"", "\\\"")

        val script = StringBuilder().apply {
            append("cd \"")
            append(escaped)
            append("\" 2>/dev/null || cd \"")
            append(TermuxRunner.TERMUX_HOME)
            append("\"\n")
            append("echo \$\$ > \"")
            append(pidFile.absolutePath)
            append("\"\n")
            append("{\n")
            append(command)
            append("\n} > \"")
            append(outFile.absolutePath)
            append("\" 2> \"")
            append(errFile.absolutePath)
            append("\"\n")
            append("RC=\$?\n")
            append("pwd > \"")
            append(pwdFile.absolutePath)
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

        val runningExec = RunningExec(record, outFile, errFile, exitFile, pwdFile, pidFile)
        running[execId] = runningExec

        try {
            ExecutionService.start(context, command)
            TermuxRunner.run(context, scriptFile, TermuxRunner.TERMUX_HOME)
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

        val outText = safeRead(re.outFile)
        val errText = safeRead(re.errFile)
        val combined = buildCombined(outText, errText)
        mainHandler.post { onLiveUpdate?.invoke(execId, combined) }

        if (re.exitFile.exists()) {
            try { Thread.sleep(80) } catch (_: Exception) {}
            val finalOut = safeRead(re.outFile)
            val finalErr = safeRead(re.errFile)
            val exitCode = safeRead(re.exitFile).trim().toIntOrNull() ?: -1
            val newWorkDir = safeRead(re.pwdFile).trim()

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

            val finalCombined = buildCombined(finalOut, finalErr) +
                "\n\n[Exit code: " + exitCode + "]"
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
                TermuxRunner.run(context, killScript, TermuxRunner.TERMUX_HOME)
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
            repo.getLastWorkDir() ?: TermuxRunner.TERMUX_HOME
        } catch (_: Exception) {
            TermuxRunner.TERMUX_HOME
        }
    }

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
