package com.neurasamu.build.samuline

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.File

class ShellSession(context: Context) : TerminalSessionClient {
    private val appContext = context.applicationContext
    private var session: TerminalSession? = null
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("samuline_prefs", Context.MODE_PRIVATE)
    private val history = mutableListOf<String>()
    private val maxHistory = 200
    private val mainHandler = Handler(Looper.getMainLooper())

    var onSessionUpdate: (() -> Unit)? = null

    init {
        val saved = prefs.getStringSet("history", emptySet()) ?: emptySet()
        history.addAll(saved.toList())
    }

    private fun addToHistory(command: String) {
        history.remove(command)
        history.add(0, command)
        while (history.size > maxHistory) history.removeAt(history.size - 1)
        prefs.edit().putStringSet("history", history.toSet()).apply()
    }

    fun getHistory(): List<String> = history.toList()

    fun start() {
        if (session != null) return
        try {
            val homeDir = File(appContext.filesDir, "home").apply { mkdirs() }
            val shell = "/system/bin/sh"
            val args = arrayOf<String>()
            val env = arrayOf(
                "TERM=xterm-256color",
                "PATH=/system/bin:/system/xbin:/vendor/bin:/product/bin:/data/local/bin",
                "HOME=" + homeDir.absolutePath,
                "SHELL=" + shell,
                "USER=samuline",
                "COLORTERM=truecolor",
                "LANG=en_US.UTF-8"
            )
            session = TerminalSession(
                shell,
                homeDir.absolutePath,
                args,
                env,
                2000,
                this,
                "main"
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun execute(command: String) {
        val s = session ?: return
        addToHistory(command)
        s.write(command + "\r")
    }

    fun interrupt() {
        session?.write("\u0003")
    }

    fun clearOutput() {
        try {
            session?.emulator?.screen?.clearTranscript()
        } catch (_: Exception) {}
        notifyUpdate()
    }

    fun getOutputText(): String {
        return try {
            session?.emulator?.screen?.getTranscriptText() ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun close() {
        try {
            session?.finishIfRunning()
        } catch (_: Exception) {}
        session = null
    }

    private fun notifyUpdate() {
        mainHandler.post { onSessionUpdate?.invoke() }
    }

    override fun onTextChanged(changedSession: TerminalSession?) {
        notifyUpdate()
    }

    override fun onTitleChanged(changedSession: TerminalSession?) {}
    override fun onSessionFinished(finishedSession: TerminalSession?) {}
    override fun onCopyTextToClipboard(session: TerminalSession?, text: String?) {}
    override fun onPasteTextFromClipboard(session: TerminalSession?) {}
    override fun onBell(session: TerminalSession?) {}
    override fun onColorsChanged(session: TerminalSession?) {}
    override fun onTerminalCursorStateChange(state: Boolean) {}
    override fun getTerminalCursorStyle(): Int = 0
    override fun logError(tag: String?, message: String?) {}
    override fun logWarn(tag: String?, message: String?) {}
    override fun logInfo(tag: String?, message: String?) {}
    override fun logDebug(tag: String?, message: String?) {}
    override fun logVerbose(tag: String?, message: String?) {}
    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {}
    override fun logStackTrace(tag: String?, e: Exception?) {}
}
