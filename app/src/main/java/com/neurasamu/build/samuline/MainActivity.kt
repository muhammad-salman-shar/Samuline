package com.neurasamu.build.samuline

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.samuline.exec.ExecutionManager
import com.neurasamu.build.samuline.exec.TermuxAvailability
import com.neurasamu.build.samuline.history.ExecutionRecord
import com.neurasamu.build.samuline.ui.HistoryDetail
import com.neurasamu.build.samuline.ui.HistoryList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SaMulineApp()
            }
        }
    }
}

private fun hasStoragePermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

private fun hasNotifPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private sealed class HistorySheetState {
    object Closed : HistorySheetState()
    object List : HistorySheetState()
    data class Detail(val record: ExecutionRecord) : HistorySheetState()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaMulineApp() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val manager = remember { ExecutionManager(context) }
    val repo = remember { manager.getRepository() }
    val scope = rememberCoroutineScope()

    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
    var outputText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Ready") }
    var outputFontScale by remember { mutableFloatStateOf(1f) }
    var currentExecId by remember { mutableStateOf<String?>(null) }
    var currentWorkDir by remember { mutableStateOf(manager.getCurrentWorkDir()) }

    var historyItems by remember { mutableStateOf<List<ExecutionRecord>>(emptyList()) }
    var historySheet by remember { mutableStateOf<HistorySheetState>(HistorySheetState.Closed) }
    var confirmClearHistory by remember { mutableStateOf(false) }

    var termuxInstalled by remember { mutableStateOf(TermuxAvailability.isTermuxInstalled(context)) }
    var permGranted by remember { mutableStateOf(TermuxAvailability.hasRunCommandPermission(context)) }
    var storageGranted by remember { mutableStateOf(hasStoragePermission(context)) }
    var notifGranted by remember { mutableStateOf(hasNotifPermission(context)) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permGranted = granted
    }

    val storageSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        storageGranted = hasStoragePermission(context)
        notifGranted = hasNotifPermission(context)
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        storageGranted = granted
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    LaunchedEffect(Unit) {
        termuxInstalled = TermuxAvailability.isTermuxInstalled(context)
        permGranted = TermuxAvailability.hasRunCommandPermission(context)
        storageGranted = hasStoragePermission(context)
    }

    DisposableEffect(Unit) {
        manager.onLiveUpdate = { execId, output ->
            if (execId == currentExecId) outputText = output
        }
        manager.onExecutionFinished = { execId ->
            if (execId == currentExecId) {
                val rec = repo.getById(execId)
                if (rec != null) {
                    statusText = when (rec.status) {
                        ExecutionRecord.Status.SUCCESS -> "Success (exit " + rec.exitCode + ")"
                        ExecutionRecord.Status.FAILED -> "Failed (exit " + rec.exitCode + ")"
                        ExecutionRecord.Status.CANCELLED -> "Cancelled"
                        ExecutionRecord.Status.RUNNING -> "Running"
                    }
                    if (rec.workDir.isNotBlank()) currentWorkDir = rec.workDir
                }
                currentExecId = null
            }
        }
        onDispose {
            manager.onLiveUpdate = null
            manager.onExecutionFinished = null
            manager.shutdown()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("SaMuline", fontFamily = FontFamily.Monospace) }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(8.dp)
        ) {
            if (!termuxInstalled) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Termux app required", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "SaMuline uses Termux to run real commands. Install Termux (F-Droid or GitHub release) and reopen this app.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            } else if (!permGranted) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Termux permission needed", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "SaMuline needs the RUN_COMMAND permission from Termux. Tap Grant to request it.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Also make sure allow-external-apps=true is set in Termux ~/.termux/termux.properties.",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                try {
                                    permLauncher.launch(TermuxAvailability.RUN_COMMAND_PERMISSION)
                                } catch (_: Exception) {
                                    statusText = "Grant permission via Settings > Apps > SaMuline > Permissions"
                                }
                            }) { Text("Grant") }
                            TextButton(onClick = {
                                termuxInstalled = TermuxAvailability.isTermuxInstalled(context)
                                permGranted = TermuxAvailability.hasRunCommandPermission(context)
                            }) { Text("Refresh") }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (!storageGranted) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Storage access needed", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "SaMuline needs shared storage access to exchange files with Termux.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    try {
                                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                            data = Uri.parse("package:" + context.packageName)
                                        }
                                        storageSettingsLauncher.launch(intent)
                                    } catch (_: Exception) {}
                                } else {
                                    storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                }
                            }) { Text("Grant") }
                            TextButton(onClick = { storageGranted = hasStoragePermission(context) }) {
                                Text("Refresh")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Notification permission", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Allow notifications to see running status and command results.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                try {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } catch (_: Exception) {}
                            }) { Text("Allow") }
                            TextButton(onClick = { notifGranted = hasNotifPermission(context) }) {
                                Text("Refresh")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("INPUT", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    text = statusText + " | " + currentWorkDir,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))

                IconButton(onClick = {
                    clipboard.setText(AnnotatedString(inputValue.text))
                    statusText = "Input copied"
                }) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy input") }

                IconButton(onClick = {
                    val pasted = clipboard.getText()?.text ?: ""
                    inputValue = inputValue.copy(text = inputValue.text + pasted)
                }) { Icon(Icons.Filled.ContentPaste, contentDescription = "Paste") }

                IconButton(onClick = {
                    inputValue = inputValue.copy(selection = TextRange(0, inputValue.text.length))
                }) { Icon(Icons.Filled.SelectAll, contentDescription = "Select all input") }

                IconButton(onClick = {
                    inputValue = TextFieldValue("")
                }) { Icon(Icons.Filled.Clear, contentDescription = "Clear input") }

                IconButton(onClick = {
                    scope.launch {
                        historyItems = withContext(Dispatchers.IO) { repo.getAll() }
                        historySheet = HistorySheetState.List
                    }
                }) { Icon(Icons.Filled.History, contentDescription = "Command history") }

                if (currentExecId == null) {
                    TextButton(onClick = {
                        val cmd = inputValue.text
                        if (cmd.isBlank()) return@TextButton
                        if (!TermuxAvailability.isFullyAvailable(context)) {
                            statusText = "Termux not ready"
                            return@TextButton
                        }
                        if (!storageGranted) {
                            statusText = "Storage permission required"
                            return@TextButton
                        }
                        scope.launch {
                            val execId = withContext(Dispatchers.IO) {
                                manager.start(cmd, currentWorkDir)
                            }
                            currentExecId = execId
                            outputText = ""
                            statusText = "Running..."
                        }
                    }) {
                        Text("Run", color = Color.Green)
                    }
                } else {
                    TextButton(onClick = {
                        currentExecId?.let { manager.cancel(it) }
                    }) {
                        Text("Stop", color = Color.Red)
                    }
                }
            }

            OutlinedTextField(
                value = inputValue,
                onValueChange = { inputValue = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp),
                placeholder = { Text("Type command...", fontFamily = FontFamily.Monospace) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            )

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("OUTPUT", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    "Zoom " + (outputFontScale * 100).toInt() + "%",
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))

                IconButton(onClick = {
                    clipboard.setText(AnnotatedString(outputText))
                    statusText = "Output copied"
                }) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy output") }

                IconButton(onClick = {
                    outputText = ""
                    statusText = "Output cleared"
                }) { Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear output") }

                IconButton(onClick = {
                    outputFontScale = (outputFontScale - 0.1f).coerceAtLeast(0.5f)
                }) { Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out") }

                IconButton(onClick = {
                    outputFontScale = (outputFontScale + 0.1f).coerceAtMost(2.5f)
                }) { Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in") }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            outputFontScale = (outputFontScale * zoom).coerceIn(0.5f, 2.5f)
                        }
                    }
                    .verticalScroll(rememberScrollState())
            ) {
                SelectionContainer {
                    Text(
                        text = outputText.ifEmpty { "No output yet." },
                        fontFamily = FontFamily.Monospace,
                        fontSize = (13 * outputFontScale).sp
                    )
                }
            }
        }
    }

    when (val state = historySheet) {
        HistorySheetState.Closed -> {}
        HistorySheetState.List -> {
            ModalBottomSheet(onDismissRequest = { historySheet = HistorySheetState.Closed }) {
                HistoryList(
                    records = historyItems,
                    onSelect = { rec -> historySheet = HistorySheetState.Detail(rec) },
                    onClearHistory = { confirmClearHistory = true },
                    onClose = { historySheet = HistorySheetState.Closed }
                )
            }
        }
        is HistorySheetState.Detail -> {
            ModalBottomSheet(onDismissRequest = { historySheet = HistorySheetState.Closed }) {
                HistoryDetail(
                    record = state.record,
                    onBack = { historySheet = HistorySheetState.List },
                    onRerun = { rec ->
                        inputValue = TextFieldValue(rec.command)
                        historySheet = HistorySheetState.Closed
                    }
                )
            }
        }
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear history?") },
            text = { Text("This will permanently delete all saved command history. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { repo.deleteAll() }
                        historyItems = emptyList()
                        confirmClearHistory = false
                        historySheet = HistorySheetState.Closed
                        statusText = "History cleared"
                    }
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") }
            }
        )
    }
}
