package com.neurasamu.build.samuline.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.samuline.history.ExecutionRecord
import com.neurasamu.build.samuline.history.HistoryHit
import com.neurasamu.build.samuline.shell.CommandCompatibilityChecker
import com.neurasamu.build.samuline.terminal.TerminalBuffer
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DATE_FMT = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
private const val HISTORY_DETAIL_DISPLAY_LIMIT = 2000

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

private fun applyHighlight(base: AnnotatedString, query: String): AnnotatedString {
    if (query.isBlank()) return base
    val builder = AnnotatedString.Builder()
    builder.append(base)
    val lower = base.text.lowercase()
    val q = query.lowercase()
    var idx = 0
    while (true) {
        val found = lower.indexOf(q, idx)
        if (found < 0) break
        builder.addStyle(
            SpanStyle(background = Color(0xFFFFEB3B), color = Color.Black),
            found,
            found + q.length
        )
        idx = found + q.length
    }
    return builder.toAnnotatedString()
}

@Composable
fun HistoryList(
    hits: List<HistoryHit>,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    onSelect: (ExecutionRecord) -> Unit,
    onClearHistory: () -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Command History", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClearHistory) {
                Icon(Icons.Filled.Delete, contentDescription = "Clear history")
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search history and logs", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
        )
        if (searching) {
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        if (hits.isEmpty()) {
            Text("No history matches.", style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(hits, key = { it.record.id }) { hit ->
                    val rec = hit.record
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(rec) }
                            .padding(vertical = 10.dp)
                    ) {
                        val preview = rec.command.replace("\n", " ").let {
                            if (it.length > 100) it.substring(0, 100) + "..." else it
                        }
                        Text(
                            text = preview,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        )
                        if (!hit.snippet.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "... " + hit.snippet,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = Color(0xFFBDBDBD)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        val code = rec.exitCode?.let { " exit=" + it } ?: ""
                        Text(
                            text = DATE_FMT.format(Date(rec.startTime)) + " | " + rec.status.value + code,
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val output = remember(record.id) { buildRecordOutput(record) }
    val parsed = remember(record.id, output) {
        val tb = TerminalBuffer()
        tb.setRaw(output)
        val total = tb.lineCount
        val colored = tb.toAnnotatedLines(limit = HISTORY_DETAIL_DISPLAY_LIMIT)
        Pair(total, colored)
    }
    val totalLines = parsed.first
    val baseLines = parsed.second
    var query by remember(record.id) { mutableStateOf("") }
    var currentMatch by remember(record.id) { mutableIntStateOf(0) }
    val matchLineIndices = remember(baseLines, query) {
        if (query.isBlank()) emptyList()
        else baseLines.mapIndexedNotNull { idx, line -> if (line.text.contains(query, true)) idx else null }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(matchLineIndices) {
        if (matchLineIndices.isNotEmpty()) {
            currentMatch = 0
            try { listState.animateScrollToItem(matchLineIndices[0]) } catch (_: Exception) {}
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Execution Details", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { clipboard.setText(AnnotatedString(record.command)) }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy command")
            }
            IconButton(onClick = { clipboard.setText(AnnotatedString(output)) }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy output")
            }
            IconButton(onClick = { onRerun(record) }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Rerun command")
            }
        }

        if (record.status == ExecutionRecord.Status.FAILED || (record.exitCode != null && record.exitCode != 0)) {
            val errText = readFileSafe(record.stderrFile)
            val outText = readFileSafe(record.stdoutFile)
            val aiPrompt = remember(record.id) {
                CommandCompatibilityChecker.buildAiErrorPrompt(
                    record.command, record.workDir, record.exitCode, errText, outText
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(aiPrompt))
                }) {
                    Text("Copy Error for AI", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Command", style = MaterialTheme.typography.labelMedium)
        val linkedCommand = remember(record.command) {
            LinkHandler.annotateLinksFromText(record.command) { lm ->
                LinkHandler.openLink(context, lm.raw)
            }
        }
        Text(
            text = linkedCommand,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(6.dp))
        val code = record.exitCode?.toString() ?: "-"
        val dur = if (record.endTime != null) {
            (record.endTime - record.startTime).toString() + " ms"
        } else "-"
        Text(
            text = "Status: " + record.status.value + " | Exit: " + code + " | Duration: " + dur + " | Lines: " + totalLines,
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

        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; currentMatch = 0 },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search output", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search output") },
            trailingIcon = {
                if (query.isNotBlank()) {
                    val total = matchLineIndices.size
                    val shown = if (total == 0) 0 else currentMatch + 1
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$shown / $total", fontSize = 11.sp)
                        IconButton(onClick = {
                            if (matchLineIndices.isNotEmpty()) {
                                currentMatch = (currentMatch - 1 + matchLineIndices.size) % matchLineIndices.size
                                scope.launch {
                                    try { listState.animateScrollToItem(matchLineIndices[currentMatch]) } catch (_: Exception) {}
                                }
                            }
                        }) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match") }
                        IconButton(onClick = {
                            if (matchLineIndices.isNotEmpty()) {
                                currentMatch = (currentMatch + 1) % matchLineIndices.size
                                scope.launch {
                                    try { listState.animateScrollToItem(matchLineIndices[currentMatch]) } catch (_: Exception) {}
                                }
                            }
                        }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match") }
                    }
                }
            },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
        )

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Output", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            Text("Lines: $totalLines", style = MaterialTheme.typography.labelSmall)
        }
        if (totalLines > HISTORY_DETAIL_DISPLAY_LIMIT) {
            Text(
                "[Showing last $HISTORY_DETAIL_DISPLAY_LIMIT of $totalLines lines]",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = Color(0xFF9E9E9E)
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().height(320.dp)
        ) {
            itemsIndexed(baseLines) { _, line ->
                val linked = remember(line, query) {
                    val hl = applyHighlight(line, query)
                    LinkHandler.addLinksToAnnotated(hl) { lm ->
                        LinkHandler.openLink(context, lm.raw)
                    }
                }
                Text(
                    text = linked,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
        }
    }
}
