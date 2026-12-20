package com.neurasamu.build.samuline.exec

import android.content.Context
import android.content.Intent
import java.io.File

object TermuxRunner {
    private const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
    private const val BASH_PATH = "/data/data/com.termux/files/usr/bin/bash"
    const val TERMUX_HOME = "/data/data/com.termux/files/home"

    fun run(context: Context, scriptFile: File, workDir: String) {
        val intent = Intent().apply {
            setClassName(TermuxAvailability.TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
            action = ACTION_RUN_COMMAND
            putExtra("com.termux.RUN_COMMAND_PATH", BASH_PATH)
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf(scriptFile.absolutePath))
            putExtra("com.termux.RUN_COMMAND_WORKDIR", workDir)
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", 0)
            putExtra("com.termux.RUN_COMMAND_RUNNER", "app-shell")
        }
        context.startService(intent)
    }
}
