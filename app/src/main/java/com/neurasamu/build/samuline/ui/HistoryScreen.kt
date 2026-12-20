package com.neurasamu.build.samuline.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.samuline.history.ExecutionRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DATE_FMT = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

fun readFileSafe(path: String): String {
    return try {
        val f = File(path)
        if (f.exists()) f.readText() else ""
    } catch (_: Exception) {
        ""
    }
}

fun buildRecordOutput(record: ExecutionRecord): String {
    val out = readFileSafe(record.stdoutFile)
    val err = readFileSafe(record.stderrFile)
    val sb = StringBuilder()
    if (out.isNotEmpty()) sb.append(out)
    if (err.isNotEmpty()) {
        if (sb.isNotEmpty() && !out.endsWith("\n")) sb.append("\n")
        sb.append("[STDERR]\n").append(err)
    }
    return sb.toString()
}

@Composable
fun HistoryList(
    records: List<ExecutionRecord>,
    onSelect: (ExecutionRecord) -> Unit,
    onClearHistory: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Command History", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClearHistory) {
                Icon(Icons.Filled.Delete, contentDescription = "Clear history")
            }
        }
        Spacer(Modifier.height(8.dp))
        if (records.isEmpty()) {
            Text("No history yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(records, key = { it.id }) { rec ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(rec) }
                            .padding(vertical = 10.dp)
                    ) {
                        val preview = rec.command.replace("\n", " ").let {
                            if (it.length > 80) it.substring(0, 80) + "..." else it
                        }
                        Text(
                            text = preview,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        val status = rec.status.value
                        val code = rec.exitCode?.let { " exit=" + it } ?: ""
                        Text(
                            text = DATE_FMT.format(Date(rec.startTime)) + " | " + status + code,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryDetail(
    record: ExecutionRecord,
    onBack: () -> Unit,
    onRerun: (ExecutionRecord) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val output = remember(record.id) { buildRecordOutput(record) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Execution Details", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                clipboard.setText(AnnotatedString(record.command))
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy command")
            }
            IconButton(onClick = {
                clipboard.setText(AnnotatedString(output))
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy output")
            }
            IconButton(onClick = { onRerun(record) }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Rerun command")
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Command", style = MaterialTheme.typography.labelMedium)
        SelectionContainer {
            Text(
                text = record.command,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp
            )
        }

        Spacer(Modifier.height(8.dp))
        val status = record.status.value
        val code = record.exitCode?.toString() ?: "-"
        val dur = if (record.endTime != null) {
            (record.endTime - record.startTime).toString() + " ms"
        } else "-"
        Text(
            text = "Status: " + status + " | Exit: " + code + " | Duration: " + dur,
            style = MaterialTheme.typography.labelSmall
        )
        Text(
            text = "Started: " + DATE_FMT.format(Date(record.startTime)),
            style = MaterialTheme.typography.labelSmall
        )
        Text(
            text = "Work dir: " + record.workDir,
            style = MaterialTheme.typography.labelSmall
        )

        Spacer(Modifier.height(8.dp))
        Text("Output", style = MaterialTheme.typography.labelMedium)
        SelectionContainer {
            Text(
                text = output.ifEmpty { "(empty)" },
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}
