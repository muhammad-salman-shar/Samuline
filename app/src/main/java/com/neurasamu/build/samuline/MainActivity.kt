package com.neurasamu.build.samuline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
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
    val session = remember { ShellSession() }
    DisposableEffect(Unit) {
        session.start()
        onDispose { session.close() }
    }

    val clipboard = LocalClipboardManager.current
    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
    var outputText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Ready") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("SaMuline") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Text("INPUT", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = inputValue,
                onValueChange = { inputValue = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                placeholder = { Text("Type command here...") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                )
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = {
                    if (inputValue.text.isNotBlank()) {
                        outputText = ""
                        statusText = "Running..."
                        session.execute(
                            command = inputValue.text,
                            onOutput = { outputText = it },
                            onFinished = { code -> statusText = "Exit: $code" }
                        )
                    }
                }) { Text("Run") }

                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(inputValue.text)) }) { Text("Copy") }
                OutlinedButton(onClick = {
                    val pasted = clipboard.getText()?.text ?: ""
                    inputValue = inputValue.copy(text = inputValue.text + pasted)
                }) { Text("Paste") }
                OutlinedButton(onClick = {
                    inputValue = inputValue.copy(
                        selection = TextRange(0, inputValue.text.length)
                    )
                }) { Text("Select All") }
                OutlinedButton(onClick = { inputValue = TextFieldValue("") }) { Text("Clear") }
            }

            Spacer(Modifier.height(12.dp))
            Text("OUTPUT", style = MaterialTheme.typography.labelLarge)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                SelectionContainer {
                    Text(
                        text = outputText.ifEmpty { "No output yet." },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(outputText)) }) { Text("Copy Output") }
                OutlinedButton(onClick = { outputText = "" }) { Text("Clear Output") }
            }
            Spacer(Modifier.height(4.dp))
            Text(statusText, style = MaterialTheme.typography.labelMedium)
        }
    }
}
