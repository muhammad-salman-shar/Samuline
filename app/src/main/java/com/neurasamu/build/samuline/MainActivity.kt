package com.neurasamu.build.samuline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SaMulineApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaMulineApp() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        val context = LocalContext.current
        val shellSession = remember { ShellSession(context) }
        val clipboard = LocalClipboardManager.current

        var inputValue by remember { mutableStateOf(TextFieldValue("")) }
        var outputText by remember { mutableStateOf("") }
        var statusText by remember { mutableStateOf("Ready") }
        var outputFontScale by remember { mutableFloatStateOf(1f) }
        var historyOpen by remember { mutableStateOf(false) }
        var historyItems by remember { mutableStateOf<List<String>>(emptyList()) }

        DisposableEffect(Unit) {
            shellSession.start()
            shellSession.onSessionUpdate = {
                outputText = shellSession.getOutputText()
            }
            onDispose {
                shellSession.onSessionUpdate = null
                shellSession.close()
            }
        }

        val outputScroll = rememberScrollState()

        LaunchedEffect(outputScroll.maxValue) {
            try {
                if (outputScroll.maxValue > 0) {
                    outputScroll.animateScrollTo(outputScroll.maxValue)
                }
            } catch (_: Exception) {}
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "SaMuline",
                            fontFamily = FontFamily.Monospace
                        )
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("INPUT", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    Text(statusText, style = MaterialTheme.typography.labelSmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(inputValue.text))
                        statusText = "Copied"
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
                    }
                    IconButton(onClick = {
                        val pasted = clipboard.getText()?.text ?: ""
                        inputValue = inputValue.copy(text = inputValue.text + pasted)
                    }) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste")
                    }
                    IconButton(onClick = {
                        inputValue = inputValue.copy(
                            selection = TextRange(0, inputValue.text.length)
                        )
                    }) {
                        Icon(Icons.Filled.SelectAll, contentDescription = "Select All")
                    }
                    IconButton(onClick = {
                        inputValue = TextFieldValue("")
                    }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear")
                    }
                    IconButton(onClick = {
                        historyItems = shellSession.getHistory()
                        historyOpen = true
                    }) {
                        Icon(Icons.Filled.History, contentDescription = "History")
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = {
                        val cmd = inputValue.text.trim()
                        if (cmd.isNotEmpty()) {
                            shellSession.execute(cmd)
                            inputValue = TextFieldValue("")
                            statusText = "Last: " + cmd.take(40)
                        }
                    }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Run")
                        Spacer(Modifier.width(4.dp))
                        Text("Run")
                    }
                }

                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { inputValue = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    placeholder = {
                        Text("Type command...", fontFamily = FontFamily.Monospace)
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = (13 * outputFontScale).sp
                    )
                )

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("OUTPUT", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Zoom: " + (outputFontScale * 100).toInt().toString() + "%",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(outputText))
                        statusText = "Output copied"
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Output")
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(outputText))
                        statusText = "All output copied"
                    }) {
                        Icon(Icons.Filled.SelectAll, contentDescription = "Select All Output")
                    }
                    IconButton(onClick = {
                        shellSession.clearOutput()
                        outputText = ""
                    }) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear Output")
                    }
                    IconButton(onClick = {
                        shellSession.interrupt()
                        statusText = "Sent Ctrl+C"
                    }) {
                        Icon(Icons.Filled.Stop, contentDescription = "Interrupt")
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        outputFontScale = (outputFontScale - 0.1f).coerceAtLeast(0.5f)
                    }) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out")
                    }
                    IconButton(onClick = {
                        outputFontScale = (outputFontScale + 0.1f).coerceAtMost(2.5f)
                    }) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In")
                    }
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
                        .verticalScroll(outputScroll)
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

        if (historyOpen) {
            ModalBottomSheet(onDismissRequest = { historyOpen = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text("Command History", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (historyItems.isEmpty()) {
                        Text("No history yet.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        LazyColumn {
                            items(historyItems) { cmd ->
                                Text(
                                    text = cmd,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            inputValue = TextFieldValue(cmd)
                                            historyOpen = false
                                        }
                                        .padding(vertical = 10.dp)
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}
