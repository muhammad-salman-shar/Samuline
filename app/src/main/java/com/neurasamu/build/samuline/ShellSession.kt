package com.neurasamu.build.samuline

import java.io.BufferedWriter
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShellSession {
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null
    private var readJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)
    private val endMarker = "__SAMULINE_END__"
    private val exitPrefix = "__SAMULINE_EXIT__"

    fun start() {
        try {
            val pb = ProcessBuilder("/system/bin/sh")
            pb.redirectErrorStream(true)
            pb.directory(File("/"))
            process = pb.start()
            writer = BufferedWriter(OutputStreamWriter(process!!.outputStream))
            reader = BufferedReader(InputStreamReader(process!!.inputStream))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun execute(command: String, onOutput: (String) -> Unit, onFinished: (Int) -> Unit) {
        try {
            val fullCommand = "$command; echo ${exitPrefix}\$?; echo $endMarker"
            writer?.write(fullCommand + "\n")
            writer?.flush()
            readJob?.cancel()
            readJob = scope.launch {
                val sb = StringBuilder()
                var exitCode = 0
                var line: String?
                try {
                    while (true) {
                        line = reader?.readLine() ?: break
                        if (line == endMarker) break
                        if (line.startsWith(exitPrefix)) {
                            exitCode = line.removePrefix(exitPrefix).trim().toIntOrNull() ?: 0
                            continue
                        }
                        sb.append(line).append("\n")
                        withContext(Dispatchers.Main) { onOutput(sb.toString()) }
                    }
                    withContext(Dispatchers.Main) {
                        onOutput(sb.toString())
                        onFinished(exitCode)
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        onOutput("Error: ${e.message}")
                        onFinished(-1)
                    }
                }
            }
        } catch (e: Exception) {
            onOutput("Error: ${e.message}")
            onFinished(-1)
        }
    }

    fun close() {
        try {
            readJob?.cancel()
            writer?.close()
            reader?.close()
            process?.destroy()
        } catch (_: Exception) {}
    }
}
