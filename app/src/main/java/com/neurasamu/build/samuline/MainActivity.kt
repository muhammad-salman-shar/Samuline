package com.neurasamu.build.samuline

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.samuline.data.PendingCommand
import com.neurasamu.build.samuline.data.SaMulinePrefs
import com.neurasamu.build.samuline.exec.ExecutionManager
import com.neurasamu.build.samuline.exec.TermuxAvailability
import com.neurasamu.build.samuline.history.ExecutionRecord
import com.neurasamu.build.samuline.history.HistoryHit
import com.neurasamu.build.samuline.shell.BuiltInResult
import com.neurasamu.build.samuline.shell.CommandCompatibilityChecker
import com.neurasamu.build.samuline.shell.FixSuggestion
import com.neurasamu.build.samuline.shell.LintWarning
import com.neurasamu.build.samuline.shell.ShellBuiltIns
import com.neurasamu.build.samuline.terminal.TerminalBuffer
import com.neurasamu.build.samuline.ui.ExtraKeysSideBar
import com.neurasamu.build.samuline.ui.HistoryDetail
import com.neurasamu.build.samuline.ui.HistoryList
import com.neurasamu.build.samuline.ui.LinkHandler
import com.neurasamu.build.samuline.ui.LinkMatch
import com.neurasamu.build.samuline.ui.SingleAction
import com.neurasamu.build.samuline.ui.SingleActionFab
import com.neurasamu.build.samuline.ui.applyTextFieldKey
import com.neurasamu.build.samuline.ui.readFileSafe
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.neurasamu.build.samuline.data.OverlayButtonState
import com.neurasamu.build.samuline.exec.OverlayButtonService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_DISPLAY_LINES = 600

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SaMulineApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val execId = intent.getStringExtra("execution_id")
        if (!execId.isNullOrBlank()) PendingCommand.executionId.value = execId
        val autoCmd = intent.getStringExtra("auto_command")
        if (!autoCmd.isNullOrBlank()) PendingCommand.command.value = autoCmd
    }
}

private fun hasStoragePermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

private fun hasOverlayPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Settings.canDrawOverlays(context)
    } else {
        true
    }
}

private fun hasNotifPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun toast(context: android.content.Context, msg: String) {
    try { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() } catch (_: Exception) {}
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
    val prefs = remember { SaMulinePrefs(context) }
    val manager = remember { ExecutionManager(context) }
    val repo = remember { manager.getRepository() }
    val scope = rememberCoroutineScope()

    val combinedChannel = remember { Channel<String>(Channel.CONFLATED) }
    val fullCombinedHolder = remember { arrayOf("") }
    val fullPlainHolder = remember { arrayOf("") }
    val reprocessFlag = remember { booleanArrayOf(false) }
    val detectedLinksHolder = remember { arrayOf<List<LinkMatch>>(emptyList()) }

    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
    val inputLineCount by remember {
        derivedStateOf {
            val t = inputValue.text
            if (t.isEmpty()) 0 else t.count { it == '\n' } + 1
        }
    }
    var displayLines by remember { mutableStateOf<List<AnnotatedString>>(emptyList()) }
    var outputLineCount by remember { mutableIntStateOf(0) }
    var hasLinks by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Ready") }
    var outputFontScale by remember { mutableFloatStateOf(1f) }
    var currentExecId by remember { mutableStateOf<String?>(null) }
    var currentWorkDir by remember { mutableStateOf(prefs.termuxHome) }
    var currentBranch by remember { mutableStateOf(prefs.lastBranch) }

    var buttonMode by remember { mutableStateOf(prefs.buttonMode) }
    var liveRender by remember { mutableStateOf(prefs.liveRender) }
    var extraKeysExpanded by remember { mutableStateOf(prefs.extraKeysExpanded) }
    var compatHints by remember { mutableStateOf(prefs.compatHints) }
    var fabFloating by remember { mutableStateOf(prefs.fabFloating) }
    var fabOffset by remember { mutableStateOf(Offset(prefs.fabX, prefs.fabY)) }
    var ctrlLatched by remember { mutableStateOf(false) }
    var altLatched by remember { mutableStateOf(false) }
    var singleAction by remember { mutableStateOf(SingleAction.PASTE) }
    var pendingSingleCopy by remember { mutableStateOf(false) }

    var historyHits by remember { mutableStateOf<List<HistoryHit>>(emptyList()) }
    var historyQuery by remember { mutableStateOf("") }
    var historySearching by remember { mutableStateOf(false) }
    var historySheet by remember { mutableStateOf<HistorySheetState>(HistorySheetState.Closed) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var overlayEnabled by remember { mutableStateOf(prefs.overlayEnabled) }
    var hasOverlayPerm by remember { mutableStateOf(hasOverlayPermission(context)) }

    var termuxInstalled by remember { mutableStateOf(TermuxAvailability.isTermuxInstalled(context)) }
    var permGranted by remember { mutableStateOf(TermuxAvailability.hasRunCommandPermission(context)) }
    var storageGranted by remember { mutableStateOf(hasStoragePermission(context)) }
    var notifGranted by remember { mutableStateOf(hasNotifPermission(context)) }

    var lintWarnings by remember { mutableStateOf<List<LintWarning>>(emptyList()) }
    var pendingRunCommand by remember { mutableStateOf<String?>(null) }
    var destructiveConfirmCommand by remember { mutableStateOf<String?>(null) }
    var postFixes by remember { mutableStateOf<List<FixSuggestion>>(emptyList()) }
    var pendingCdFromDir by remember { mutableStateOf<String?>(null) }
    var promptSheetOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var confirmExitRunning by remember { mutableStateOf(false) }
    var linksSheetOpen by remember { mutableStateOf(false) }

    val outputListState = rememberLazyListState()
    val pendingCommandFlow by PendingCommand.command.collectAsState()
    val pendingExecIdFlow by PendingCommand.executionId.collectAsState()

    val activityCtx = context as? ComponentActivity
    DisposableEffect(activityCtx) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = hasOverlayPermission(context)
            }
        }
        activityCtx?.lifecycle?.addObserver(observer)
        onDispose { activityCtx?.lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(singleAction) {
        OverlayButtonState.currentAction.value = singleAction
    }

    LaunchedEffect(buttonMode, overlayEnabled, hasOverlayPerm) {
        OverlayButtonState.singleModeActive.value = (buttonMode == "SINGLE")
        if (buttonMode == "SINGLE" && overlayEnabled && hasOverlayPerm) {
            if (!OverlayButtonState.overlayRunning.value) {
                OverlayButtonService.start(context)
            }
        } else {
            OverlayButtonService.stop(context)
        }
    }


    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> permGranted = granted }

    val storageSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        storageGranted = hasStoragePermission(context)
        notifGranted = hasNotifPermission(context)
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> storageGranted = granted }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

    // Single-threaded incremental output processor via conflated channel
    LaunchedEffect(Unit) {
        val terminal = TerminalBuffer()
        var lastProcessed = ""
        var lastLive = liveRender
        for (combined in combinedChannel) {
            val forceFull = reprocessFlag[0] || lastProcessed.isEmpty() ||
                !combined.startsWith(lastProcessed) || lastLive != liveRender
            if (forceFull) {
                reprocessFlag[0] = false
                lastLive = liveRender
                terminal.setRaw(combined)
            } else if (combined.length > lastProcessed.length) {
                terminal.feed(combined.substring(lastProcessed.length))
            }
            lastProcessed = combined
            fullCombinedHolder[0] = combined

            val processed = withContext(Dispatchers.Default) {
                val plain: String
                val linesToShow: List<AnnotatedString>
                val totalLines: Int
                if (liveRender) {
                    plain = terminal.toPlainText()
                    totalLines = terminal.lineCount
                    linesToShow = terminal.toAnnotatedLines(limit = MAX_DISPLAY_LINES)
                } else {
                    plain = combined
                    val rawLines = if (combined.isEmpty()) emptyList() else combined.split('\n')
                    totalLines = if (combined.isEmpty()) 0 else rawLines.size
                    val start = maxOf(0, rawLines.size - MAX_DISPLAY_LINES)
                    linesToShow = rawLines.subList(start, rawLines.size).map { AnnotatedString(it) }
                }
                val displayText = linesToShow.joinToString("\n") { it.text }
                val links = LinkHandler.findLinks(displayText)
                val linked = linesToShow.map { base ->
                    LinkHandler.addLinksToAnnotated(base) { lm -> LinkHandler.openLink(context, lm.raw) }
                }
                Triple(plain, linked, Pair(totalLines, links))
            }
            fullPlainHolder[0] = processed.first
            val linked = processed.second
            val totalLines = processed.third.first
            val links = processed.third.second
            detectedLinksHolder[0] = links
            withContext(Dispatchers.Main) {
                val wasAtBottom = !outputListState.canScrollForward
                displayLines = linked
                outputLineCount = totalLines
                hasLinks = links.isNotEmpty()
                if (wasAtBottom && linked.isNotEmpty()) {
                    try { outputListState.scrollToItem(linked.lastIndex) } catch (_: Exception) {}
                }
            }
        }
    }

    LaunchedEffect(liveRender) {
        reprocessFlag[0] = true
        combinedChannel.trySend(fullCombinedHolder[0])
    }

    // History debounced search
    LaunchedEffect(historyQuery, historySheet) {
        if (historySheet != HistorySheetState.List) return@LaunchedEffect
        historySearching = true
        delay(250)
        historyHits = withContext(Dispatchers.IO) { repo.search(historyQuery) }
        historySearching = false
    }

    LaunchedEffect(currentExecId) {
        if (currentExecId == null) {
            currentWorkDir = manager.getCurrentWorkDir()
            currentBranch = manager.getCurrentBranch()
        }
    }

    LaunchedEffect(pendingExecIdFlow) {
        val id = pendingExecIdFlow
        if (id != null) {
            val rec = withContext(Dispatchers.IO) { repo.getById(id) }
            if (rec != null) historySheet = HistorySheetState.Detail(rec)
            PendingCommand.executionId.value = null
        }
    }

    LaunchedEffect(pendingCommandFlow) {
        val cmd = pendingCommandFlow
        if (cmd != null) {
            inputValue = TextFieldValue(cmd)
            if (buttonMode == "SINGLE") singleAction = SingleAction.RUN
            PendingCommand.command.value = null
        }
    }

    fun clearOutputOnly() {
        fullCombinedHolder[0] = ""
        fullPlainHolder[0] = ""
        reprocessFlag[0] = true
        combinedChannel.trySend("")
        displayLines = emptyList()
        outputLineCount = 0
        hasLinks = false
        detectedLinksHolder[0] = emptyList()
        postFixes = emptyList()
    }

    fun clearInputOnly() {
        inputValue = TextFieldValue("")
    }

    fun copyOutputOnly(): Boolean {
        val text = fullPlainHolder[0]
        if (text.isBlank()) {
            toast(context, "No output to copy")
            statusText = "No output to copy"
            return false
        }
        clipboard.setText(AnnotatedString(text))
        toast(context, "Output copied")
        statusText = "Output copied"
        return true
    }

    fun runRealCommand(cmd: String) {
        if (!TermuxAvailability.isFullyAvailable(context)) {
            statusText = "Termux not ready"
            toast(context, "Termux not ready")
            return
        }
        if (!storageGranted) {
            statusText = "Storage permission required"
            toast(context, "Storage permission required")
            return
        }
        pendingSingleCopy = false
        scope.launch {
            val execId = withContext(Dispatchers.IO) { manager.start(cmd, currentWorkDir) }
            currentExecId = execId
            fullCombinedHolder[0] = ""
            fullPlainHolder[0] = ""
            reprocessFlag[0] = true
            combinedChannel.trySend("")
            displayLines = emptyList()
            outputLineCount = 0
            hasLinks = false
            detectedLinksHolder[0] = emptyList()
            postFixes = emptyList()
            statusText = "Running..."
            if (buttonMode == "SINGLE") singleAction = SingleAction.STOP
        }
    }

    fun handleBuiltIn(result: BuiltInResult.Handled) {
        when (result.action) {
            "cd" -> {
                val arg = result.arg?.trim() ?: ""
                val home = prefs.termuxHome
                if (arg.isEmpty() || arg == "~" || arg == "\$HOME") {
                    val old = currentWorkDir
                    prefs.prevWorkDir = old
                    currentWorkDir = home
                    prefs.addRecentDir(home)
                    currentBranch = ""
                    prefs.lastBranch = ""
                    clearInputOnly()
                    statusText = "-> ~"
                    if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
                } else if (arg == "-") {
                    val prev = prefs.prevWorkDir
                    if (prev.isBlank()) {
                        statusText = "No previous directory"
                        toast(context, "No previous directory")
                        if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
                    } else {
                        val old = currentWorkDir
                        prefs.prevWorkDir = old
                        currentWorkDir = prev
                        prefs.addRecentDir(prev)
                        clearInputOnly()
                        statusText = "-> $prev"
                        if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
                    }
                } else {
                    pendingCdFromDir = currentWorkDir
                    clearInputOnly()
                    runRealCommand("cd \"$arg\"")
                }
            }
            "exit" -> {
                if (currentExecId != null) {
                    confirmExitRunning = true
                } else {
                    clearInputOnly()
                    if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
                    try { (context as? ComponentActivity)?.finishAndRemoveTask() } catch (_: Exception) {}
                }
            }
            "clear" -> {
                clearOutputOnly()
                clearInputOnly()
                statusText = "Output cleared"
                if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
            }
            "clearall" -> {
                clearOutputOnly()
                clearInputOnly()
                statusText = "Cleared"
                if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
            }
            "history" -> {
                historyQuery = result.arg ?: ""
                historySheet = HistorySheetState.List
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
            }
            "pwd" -> {
                fullCombinedHolder[0] = currentWorkDir + "\n"
                combinedChannel.trySend(currentWorkDir + "\n")
                statusText = "PWD"
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.COPY
            }
            "copy" -> {
                copyOutputOnly()
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.CLEAR_ALL
            }
            "rerun" -> {
                scope.launch {
                    val last = withContext(Dispatchers.IO) {
                        repo.getAll().firstOrNull { !ShellBuiltIns.isMetaCommand(it.command) }
                    }
                    if (last != null) {
                        inputValue = TextFieldValue(last.command)
                        if (buttonMode == "SINGLE") singleAction = SingleAction.RUN
                    } else {
                        statusText = "No command to rerun"
                    }
                }
            }
            "bg" -> {
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
                try { (context as? ComponentActivity)?.moveTaskToBack(true) } catch (_: Exception) {}
            }
            "mode" -> {
                buttonMode = if (result.arg == "single") "SINGLE" else "MULTI"
                prefs.buttonMode = buttonMode
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
                statusText = "Mode: $buttonMode"
            }
            "render" -> {
                liveRender = result.arg == "live"
                prefs.liveRender = liveRender
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
                statusText = if (liveRender) "Live Render ON" else "Raw Log"
            }
            "open" -> {
                val target = result.arg
                if (target.isNullOrBlank()) {
                    statusText = "Usage: open <url|file>"
                } else {
                    LinkHandler.openLink(context, target)
                    statusText = "Opened: $target"
                }
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
            }
            "help" -> {
                val helpText = """
Available SaMuline built-ins:
  cd [path]        Change working directory (cd, cd ~, cd -, cd /path)
  pwd              Show full current working directory
  clear | cls      Clear OUTPUT panel (history preserved)
  clearall|reset   Clear INPUT and OUTPUT panels (history preserved)
  history [query]  Open History sheet (optional search query)
  copy             Copy OUTPUT text only (ANSI stripped)
  !! | rerun       Re-run last real shell command
  bg               Send SaMuline to background (keeps running)
  single | multi   Switch button mode
  live | raw       Switch output render mode
  help | :help     Show this help
  open <target>    Open URL/file natively (xdg-open/open/start/termux-open-url/termux-open)
  exit | quit | :q Exit SaMuline (prompts if command is running)
Tip: Prefix with backslash to send a built-in name to real bash.
""".trimIndent() + "\n"
                fullCombinedHolder[0] = helpText
                combinedChannel.trySend(helpText)
                clearInputOnly()
                if (buttonMode == "SINGLE") singleAction = SingleAction.COPY
            }
        }
    }

    fun submitCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty()) {
            if (buttonMode == "SINGLE") singleAction = SingleAction.PASTE
            return
        }
        val parsed = ShellBuiltIns.parse(cmd)
        when (parsed) {
            is BuiltInResult.Handled -> handleBuiltIn(parsed)
            is BuiltInResult.PassThrough -> runRealCommand(parsed.command)
            else -> {
                if (compatHints) {
                    val lint = CommandCompatibilityChecker.lint(cmd)
                    if (lint.isDestructive) {
                        destructiveConfirmCommand = cmd
                        return
                    }
                    if (lint.warnings.isNotEmpty()) {
                        lintWarnings = lint.warnings
                        pendingRunCommand = cmd
                        return
                    }
                }
                runRealCommand(cmd)
            }
        }
    }

    DisposableEffect(Unit) {
        OverlayButtonState.onActionClick = {
            val action = singleAction
            when (action) {
                SingleAction.PASTE -> {
                    val pasted = clipboard.getText()?.text ?: ""
                    if (pasted.isBlank()) {
                        toast(context, "Clipboard empty")
                        statusText = "Clipboard empty"
                    } else {
                        inputValue = TextFieldValue(pasted)
                        singleAction = SingleAction.RUN
                        statusText = "Pasted"
                    }
                }
                SingleAction.RUN -> {
                    if (currentExecId != null) {
                        singleAction = SingleAction.STOP
                    } else if (inputValue.text.isBlank()) {
                        singleAction = SingleAction.PASTE
                    } else {
                        submitCommand(inputValue.text)
                    }
                }
                SingleAction.STOP -> {
                    currentExecId?.let { manager.cancel(it) }
                    singleAction = SingleAction.COPY
                }
                SingleAction.COPY -> {
                    copyOutputOnly()
                    singleAction = SingleAction.CLEAR_ALL
                }
                SingleAction.CLEAR_ALL -> {
                    clearInputOnly()
                    clearOutputOnly()
                    singleAction = SingleAction.PASTE
                    statusText = "Cleared"
                }
            }
        }
        onDispose { OverlayButtonState.onActionClick = null }
    }

    DisposableEffect(Unit) {
        manager.onLiveUpdate = { execId, output ->
            if (execId == currentExecId) {
                fullCombinedHolder[0] = output
                combinedChannel.trySend(output)
            }
        }
        manager.onExecutionFinished = { execId ->
            if (execId == currentExecId) {
                scope.launch {
                    val rec = withContext(Dispatchers.IO) { repo.getById(execId) }
                    if (rec != null) {
                        statusText = when (rec.status) {
                            ExecutionRecord.Status.SUCCESS -> "Success (exit " + rec.exitCode + ")"
                            ExecutionRecord.Status.FAILED -> "Failed (exit " + rec.exitCode + ")"
                            ExecutionRecord.Status.CANCELLED -> "Cancelled"
                            ExecutionRecord.Status.RUNNING -> "Running"
                        }
                        val cdCmd = rec.command.trim().startsWith("cd ")
                        if (cdCmd) {
                            if (rec.status == ExecutionRecord.Status.SUCCESS && rec.workDir.isNotBlank()) {
                                val old = pendingCdFromDir ?: currentWorkDir
                                prefs.prevWorkDir = old
                                currentWorkDir = rec.workDir
                                prefs.addRecentDir(rec.workDir)
                                currentBranch = manager.getCurrentBranch()
                            }
                            pendingCdFromDir = null
                            if (buttonMode == "SINGLE") {
                                singleAction = if (rec.status == ExecutionRecord.Status.SUCCESS) SingleAction.PASTE else SingleAction.COPY
                            }
                        } else {
                            if (rec.workDir.isNotBlank()) currentWorkDir = rec.workDir
                            currentBranch = manager.getCurrentBranch()
                            if (rec.status == ExecutionRecord.Status.FAILED || (rec.exitCode != null && rec.exitCode != 0)) {
                                val err = readFileSafe(rec.stderrFile)
                                val out = readFileSafe(rec.stdoutFile)
                                postFixes = withContext(Dispatchers.Default) {
                                    CommandCompatibilityChecker.analyzeFailure(
                                        rec.command, rec.workDir, rec.exitCode, err, out
                                    )
                                }
                            } else {
                                postFixes = emptyList()
                            }
                            if (buttonMode == "SINGLE") {
                                singleAction = SingleAction.COPY
                            } else {
                                pendingSingleCopy = true
                            }
                        }
                    }
                    currentExecId = null
                }
            }
        }
        onDispose {
            manager.onLiveUpdate = null
            manager.onExecutionFinished = null
            manager.shutdown()
        }
    }

    fun promptBadgeText(workDir: String, branch: String): String {
        val home = prefs.termuxHome
        val display = when {
            workDir == home -> "~"
            workDir == "/" -> "/"
            workDir == "/sdcard" || workDir == "/storage/emulated/0" -> "/sdcard"
            else -> workDir.trimEnd('/').substringAfterLast('/').ifBlank { "/" }
        }
        return if (branch.isNotBlank()) "\$ $display · $branch" else "\$ $display"
    }

    fun setInputFromPaste(text: String) {
        inputValue = TextFieldValue(text)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SaMuline", fontFamily = FontFamily.Monospace) },
                actions = {
                    if (buttonMode == "SINGLE") {
                        IconButton(onClick = {
                            fabFloating = !fabFloating
                            prefs.fabFloating = fabFloating
                            if (fabFloating) {
                                if (prefs.fabX >= 0f && prefs.fabY >= 0f) {
                                    fabOffset = Offset(prefs.fabX, prefs.fabY)
                                } else {
                                    fabOffset = Offset(-1f, -1f)
                                }
                            }
                        }) {
                            Icon(
                                Icons.Filled.DragIndicator,
                                contentDescription = "Toggle floating button",
                                tint = if (fabFloating) Color(0xFF4DD0E1) else Color.Unspecified
                            )
                        }
                    }
                    IconButton(onClick = {
                        buttonMode = if (buttonMode == "MULTI") "SINGLE" else "MULTI"
                        prefs.buttonMode = buttonMode
                        if (buttonMode == "SINGLE") {
                            singleAction = when {
                                currentExecId != null -> SingleAction.STOP
                                pendingSingleCopy && fullPlainHolder[0].isNotBlank() -> SingleAction.COPY
                                inputValue.text.isNotBlank() -> SingleAction.RUN
                                else -> SingleAction.PASTE
                            }
                        }
                        statusText = "Mode: $buttonMode"
                    }) {
                        Icon(Icons.Filled.Build, contentDescription = "Toggle Multi/Single mode")
                    }
                    IconButton(onClick = { settingsOpen = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(modifier = Modifier.padding(padding).fillMaxSize()) {
            val density = LocalDensity.current
            val maxWpx = with(density) { maxWidth.toPx() }
            val maxHpx = with(density) { maxHeight.toPx() }
            val fabWPx = with(density) { 150.dp.toPx() }
            val fabHPx = with(density) { 64.dp.toPx() }

            LaunchedEffect(fabFloating, maxWidth, maxHeight) {
                if (fabFloating) {
                    val maxX = (maxWpx - fabWPx).coerceAtLeast(0f)
                    val maxY = (maxHpx - fabHPx).coerceAtLeast(0f)
                    if (fabOffset.x < 0f || fabOffset.y < 0f) {
                        fabOffset = Offset(maxX, maxY)
                    } else {
                        fabOffset = Offset(fabOffset.x.coerceIn(0f, maxX), fabOffset.y.coerceIn(0f, maxY))
                    }
                    prefs.fabX = fabOffset.x
                    prefs.fabY = fabOffset.y
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .imePadding()
            ) {
                if (!termuxInstalled) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Termux app required", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "SaMuline uses Termux to run real commands. Install Termux and reopen this app.",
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
                                "SaMuline needs RUN_COMMAND permission from Termux. Tap Grant to request it.",
                                style = MaterialTheme.typography.bodySmall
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

                // INPUT Header + Line Counter + Prompt Badge
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("INPUT", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Lines: $inputLineCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9E9E9E)
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                    TextButton(
                        onClick = { promptSheetOpen = true },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = promptBadgeText(currentWorkDir, currentBranch),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                if (buttonMode == "MULTI") {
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
                                historyHits = withContext(Dispatchers.IO) { repo.search(historyQuery) }
                                historySheet = HistorySheetState.List
                            }
                        }) { Icon(Icons.Filled.History, contentDescription = "Command history") }

                        if (currentExecId == null) {
                            TextButton(onClick = { submitCommand(inputValue.text) }) {
                                Text("Run", color = Color.Green)
                            }
                        } else {
                            TextButton(onClick = { currentExecId?.let { manager.cancel(it) } }) {
                                Text("Stop", color = Color.Red)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { newVal ->
                        if (ctrlLatched) {
                            val oldText = inputValue.text
                            val newText = newVal.text
                            if (newText.length == oldText.length + 1) {
                                val added = newText.lastOrNull()
                                when (added) {
                                    'a' -> {
                                        inputValue = inputValue.copy(
                                            selection = TextRange(0, inputValue.text.length)
                                        )
                                        ctrlLatched = false
                                        return@OutlinedTextField
                                    }
                                    'c' -> {
                                        if (currentExecId != null) {
                                            currentExecId?.let { manager.cancel(it) }
                                        } else {
                                            clipboard.setText(AnnotatedString(inputValue.text))
                                            statusText = "Copied input"
                                        }
                                        ctrlLatched = false
                                        return@OutlinedTextField
                                    }
                                    'v' -> {
                                        val pasted = clipboard.getText()?.text ?: ""
                                        inputValue = inputValue.copy(text = oldText + pasted)
                                        ctrlLatched = false
                                        return@OutlinedTextField
                                    }
                                    'l' -> {
                                        clearOutputOnly()
                                        ctrlLatched = false
                                        return@OutlinedTextField
                                    }
                                }
                            }
                        }
                        inputValue = newVal
                        if (buttonMode == "SINGLE") {
                            if (singleAction == SingleAction.PASTE && newVal.text.isNotEmpty()) {
                                singleAction = SingleAction.RUN
                            } else if (singleAction == SingleAction.RUN && newVal.text.isEmpty()) {
                                singleAction = SingleAction.PASTE
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    placeholder = { Text("Type command...", fontFamily = FontFamily.Monospace) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                )

                // Compatibility Lint Card
                if (lintWarnings.isNotEmpty() && pendingRunCommand != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1200)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB300))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Error, contentDescription = "Warning", tint = Color(0xFFFFB300))
                                Spacer(Modifier.width(6.dp))
                                Text("Termux Compatibility", style = MaterialTheme.typography.labelLarge)
                            }
                            lintWarnings.forEach { w ->
                                Spacer(Modifier.height(4.dp))
                                Text(w.message, style = MaterialTheme.typography.bodySmall)
                                Text(w.suggestion, style = MaterialTheme.typography.labelSmall, color = Color(0xFFBDBDBD))
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val firstFix = lintWarnings.firstOrNull { it.fixedCommand != null }
                                if (firstFix != null) {
                                    Button(onClick = {
                                        inputValue = TextFieldValue(firstFix.fixedCommand ?: "")
                                        lintWarnings = emptyList()
                                        pendingRunCommand = null
                                        if (buttonMode == "SINGLE") singleAction = SingleAction.RUN
                                    }) { Text("Apply Fix") }
                                }
                                OutlinedButton(onClick = {
                                    val c = pendingRunCommand
                                    lintWarnings = emptyList()
                                    pendingRunCommand = null
                                    if (c != null) runRealCommand(c)
                                }) { Text("Run Anyway") }
                                TextButton(onClick = {
                                    lintWarnings = emptyList()
                                    pendingRunCommand = null
                                }) { Text("Dismiss") }
                            }
                        }
                    }
                }

                // Device auth chip
                val deviceAuth = remember(fullCombinedHolder[0]) { LinkHandler.detectDeviceAuth(fullCombinedHolder[0]) }
                if (deviceAuth != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = {
                            clipboard.setText(AnnotatedString(deviceAuth.code))
                            LinkHandler.openLink(context, deviceAuth.url)
                            statusText = "Copied code ${deviceAuth.code}"
                        }) {
                            Icon(Icons.Filled.Link, contentDescription = "Open device login")
                            Spacer(Modifier.width(4.dp))
                            Text("Copy Code (${deviceAuth.code}) & Open")
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("OUTPUT", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Lines: $outputLineCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9E9E9E)
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        liveRender = !liveRender
                        prefs.liveRender = liveRender
                        statusText = if (liveRender) "Live Render ON" else "Raw Log"
                    }) {
                        Text(if (liveRender) "Live Render" else "Raw Log", fontSize = 11.sp)
                    }
                    if (hasLinks) {
                        IconButton(onClick = { linksSheetOpen = true }) {
                            Icon(Icons.Filled.Link, contentDescription = "Detected links")
                        }
                    }
                    Text(
                        "Zoom " + (outputFontScale * 100).toInt() + "%",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                if (buttonMode == "MULTI") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))

                        IconButton(onClick = { copyOutputOnly() }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy output")
                        }

                        IconButton(onClick = {
                            clearOutputOnly()
                            statusText = "Output cleared"
                        }) { Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear output") }

                        IconButton(onClick = {
                            outputFontScale = (outputFontScale - 0.1f).coerceAtLeast(0.5f)
                        }) { Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out") }

                        IconButton(onClick = {
                            outputFontScale = (outputFontScale + 0.1f).coerceAtMost(2.5f)
                        }) { Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in") }
                    }
                }

                // Post-failure Fix Card
                if (postFixes.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A0A0A)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE53935))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Error, contentDescription = "Error", tint = Color(0xFFE53935))
                                Spacer(Modifier.width(6.dp))
                                Text("Suggested Fixes", style = MaterialTheme.typography.labelLarge)
                            }
                            postFixes.forEach { fix ->
                                Spacer(Modifier.height(4.dp))
                                Text(fix.title, style = MaterialTheme.typography.bodySmall)
                                Text(fix.explanation, style = MaterialTheme.typography.labelSmall, color = Color(0xFFBDBDBD))
                                if (fix.suggestedCommand != null) {
                                    TextButton(onClick = {
                                        val c = fix.suggestedCommand
                                        postFixes = emptyList()
                                        inputValue = TextFieldValue(c)
                                        if (buttonMode == "SINGLE") singleAction = SingleAction.RUN
                                        else submitCommand(c)
                                    }) {
                                        Text(fix.actionLabel ?: "Apply")
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    val aiPrompt = CommandCompatibilityChecker.buildAiErrorPrompt(
                                        inputValue.text.ifBlank { "command" },
                                        currentWorkDir,
                                        null,
                                        fullPlainHolder[0],
                                        fullPlainHolder[0]
                                    )
                                    clipboard.setText(AnnotatedString(aiPrompt))
                                    toast(context, "Error prompt copied")
                                }) { Text("Copy Error for AI") }
                                TextButton(onClick = { postFixes = emptyList() }) { Text("Dismiss") }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    SelectionContainer {
                        LazyColumn(
                            state = outputListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            if (event.changes.size >= 2) {
                                                val zoom = event.calculateZoom()
                                                if (zoom != 1f) {
                                                    outputFontScale = (outputFontScale * zoom).coerceIn(0.5f, 2.5f)
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                        }
                                    }
                                }
                        ) {
                            if (outputLineCount > MAX_DISPLAY_LINES) {
                                item(key = "trunc-notice") {
                                    Text(
                                        "[Showing last $MAX_DISPLAY_LINES of $outputLineCount lines - full output preserved for Copy/History]",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = (11 * outputFontScale).sp,
                                        color = Color(0xFF9E9E9E),
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            }
                            itemsIndexed(displayLines) { _, line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (13 * outputFontScale).sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // Extra Keys Side Bar
            ExtraKeysSideBar(
                expanded = extraKeysExpanded,
                ctrlLatched = ctrlLatched,
                altLatched = altLatched,
                onToggle = {
                    extraKeysExpanded = !extraKeysExpanded
                    prefs.extraKeysExpanded = extraKeysExpanded
                },
                onKey = { key ->
                    when (key) {
                        "CTRL" -> ctrlLatched = !ctrlLatched
                        "ALT" -> altLatched = !altLatched
                        "ESC" -> {
                            ctrlLatched = false
                            altLatched = false
                        }
                        "^C" -> {
                            if (currentExecId != null) {
                                currentExecId?.let { manager.cancel(it) }
                            } else {
                                ctrlLatched = false
                            }
                        }
                        else -> {
                            inputValue = applyTextFieldKey(inputValue, key, altLatched)
                            if (key != "TAB") altLatched = false
                        }
                    }
                },
                modifier = Modifier.align(Alignment.CenterStart).padding(top = 120.dp)
            )

            // Single Mode Action Button (anchored or floating draggable)
            if (buttonMode == "SINGLE") {
                val onFabClick: () -> Unit = {
                    when (singleAction) {
                        SingleAction.PASTE -> {
                            val pasted = clipboard.getText()?.text ?: ""
                            if (pasted.isBlank()) {
                                toast(context, "Clipboard empty")
                                statusText = "Clipboard empty"
                            } else {
                                inputValue = TextFieldValue(pasted)
                                singleAction = SingleAction.RUN
                                statusText = "Pasted"
                            }
                        }
                        SingleAction.RUN -> {
                            if (inputValue.text.isBlank()) {
                                singleAction = SingleAction.PASTE
                            } else {
                                submitCommand(inputValue.text)
                            }
                        }
                        SingleAction.STOP -> {
                            currentExecId?.let { manager.cancel(it) }
                            singleAction = SingleAction.COPY
                        }
                        SingleAction.COPY -> {
                            copyOutputOnly()
                            singleAction = SingleAction.CLEAR_ALL
                        }
                        SingleAction.CLEAR_ALL -> {
                            clearInputOnly()
                            clearOutputOnly()
                            singleAction = SingleAction.PASTE
                            statusText = "Cleared"
                        }
                    }
                }

                if (fabFloating) {
                    SingleActionFab(
                        state = singleAction,
                        onClick = onFabClick,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .graphicsLayer {
                                translationX = fabOffset.x
                                translationY = fabOffset.y
                            }
                            .pointerInput(fabFloating, maxWpx, maxHpx) {
                                detectDragGestures(
                                    onDrag = { change, drag ->
                                        change.consume()
                                        val maxX = (maxWpx - fabWPx).coerceAtLeast(0f)
                                        val maxY = (maxHpx - fabHPx).coerceAtLeast(0f)
                                        fabOffset = Offset(
                                            (fabOffset.x + drag.x).coerceIn(0f, maxX),
                                            (fabOffset.y + drag.y).coerceIn(0f, maxY)
                                        )
                                    },
                                    onDragEnd = {
                                        prefs.fabX = fabOffset.x
                                        prefs.fabY = fabOffset.y
                                    }
                                )
                            }
                    )
                } else {
                    SingleActionFab(
                        state = singleAction,
                        onClick = onFabClick,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                    )
                }
            }
        }
    }

    // History Bottom Sheet
    when (val state = historySheet) {
        HistorySheetState.Closed -> {}
        HistorySheetState.List -> {
            ModalBottomSheet(onDismissRequest = { historySheet = HistorySheetState.Closed }) {
                HistoryList(
                    hits = historyHits,
                    query = historyQuery,
                    onQueryChange = { historyQuery = it },
                    searching = historySearching,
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
                        if (buttonMode == "SINGLE") singleAction = SingleAction.RUN
                    }
                )
            }
        }
    }

    // Prompt Badge Popup
    if (promptSheetOpen) {
        ModalBottomSheet(onDismissRequest = { promptSheetOpen = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Working Directory", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(currentWorkDir, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(currentWorkDir))
                        toast(context, "Path copied")
                    }) { Text("Copy Path") }
                    OutlinedButton(onClick = {
                        val home = prefs.termuxHome
                        prefs.prevWorkDir = currentWorkDir
                        currentWorkDir = home
                        prefs.addRecentDir(home)
                        currentBranch = ""
                        promptSheetOpen = false
                    }) { Text("~") }
                    OutlinedButton(onClick = {
                        val old = currentWorkDir
                        prefs.prevWorkDir = old
                        currentWorkDir = "/sdcard"
                        prefs.addRecentDir("/sdcard")
                        promptSheetOpen = false
                    }) { Text("/sdcard") }
                }
                Spacer(Modifier.height(10.dp))
                Text("Recent directories", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                prefs.recentDirs.forEach { dir ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Text(
                            dir,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            val old = currentWorkDir
                            prefs.prevWorkDir = old
                            currentWorkDir = dir
                            promptSheetOpen = false
                        }) {
                            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Go")
                        }
                    }
                }
            }
        }
    }

    // Settings Sheet
    if (settingsOpen) {
        var repoField by remember { mutableStateOf(prefs.ghRepo) }
        var workflowField by remember { mutableStateOf(prefs.ghWorkflow) }
        var autoWatchState by remember { mutableStateOf(prefs.autoWatch) }
        var liveState by remember { mutableStateOf(liveRender) }
        var hintsState by remember { mutableStateOf(compatHints) }
        ModalBottomSheet(onDismissRequest = { settingsOpen = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Settings", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Live Render", modifier = Modifier.weight(1f))
                    Switch(checked = liveState, onCheckedChange = {
                        liveState = it
                        liveRender = it
                        prefs.liveRender = it
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Termux Compatibility Hints", modifier = Modifier.weight(1f))
                    Switch(checked = hintsState, onCheckedChange = {
                        hintsState = it
                        compatHints = it
                        prefs.compatHints = it
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating button over other apps")
                        if (!hasOverlayPerm) {
                            Text(
                                "Needs Display over other apps permission",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFB300)
                            )
                        }
                    }
                    Switch(checked = overlayEnabled, onCheckedChange = { checked ->
                        if (checked) {
                            prefs.overlayEnabled = true
                            overlayEnabled = true
                            if (!hasOverlayPerm) {
                                try {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:" + context.packageName)
                                    )
                                    context.startActivity(intent)
                                } catch (_: Exception) {}
                            }
                        } else {
                            prefs.overlayEnabled = false
                            overlayEnabled = false
                            OverlayButtonService.stop(context)
                        }
                    })
                }
                if (overlayEnabled && !hasOverlayPerm) {
                    OutlinedButton(onClick = {
                        try {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + context.packageName)
                            )
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }) { Text("Grant overlay permission") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-watch Actions after git push", modifier = Modifier.weight(1f))
                    Switch(checked = autoWatchState, onCheckedChange = {
                        autoWatchState = it
                        prefs.autoWatch = it
                    })
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = repoField,
                    onValueChange = { repoField = it; prefs.ghRepo = it },
                    label = { Text("Default GitHub repo (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = workflowField,
                    onValueChange = { workflowField = it; prefs.ghWorkflow = it },
                    label = { Text("Default workflow name/file") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cmd = "gh run watch --exit-status"
                        inputValue = TextFieldValue(cmd)
                        settingsOpen = false
                        submitCommand(cmd)
                    }) { Text("Watch Latest Run") }
                    OutlinedButton(onClick = {
                        val cmd = "gh run view --log-failed"
                        inputValue = TextFieldValue(cmd)
                        settingsOpen = false
                        submitCommand(cmd)
                    }) { Text("Failed Run Logs") }
                }
            }
        }
    }

    // Links contextual sheet
    if (linksSheetOpen) {
        val links = detectedLinksHolder[0]
        ModalBottomSheet(onDismissRequest = { linksSheetOpen = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Detected Links", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                links.forEach { lm ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Text(
                            lm.raw,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            LinkHandler.openLink(context, lm.raw, true)
                            linksSheetOpen = false
                        }) { Text("Open With") }
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(lm.raw))
                            toast(context, "Link copied")
                        }) { Text("Copy") }
                    }
                }
            }
        }
    }

    // Destructive confirmation
    destructiveConfirmCommand?.let { cmd ->
        AlertDialog(
            onDismissRequest = { destructiveConfirmCommand = null },
            title = { Text("Destructive command") },
            text = { Text("This command looks destructive:\n\n$cmd\n\nRun anyway?") },
            confirmButton = {
                TextButton(onClick = {
                    destructiveConfirmCommand = null
                    runRealCommand(cmd)
                }) { Text("Run Anyway", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { destructiveConfirmCommand = null }) { Text("Cancel") }
            }
        )
    }

    // Exit while running confirmation
    if (confirmExitRunning) {
        AlertDialog(
            onDismissRequest = { confirmExitRunning = false },
            title = { Text("Process running") },
            text = { Text("A command is still running. What do you want to do?") },
            confirmButton = {
                TextButton(onClick = {
                    currentExecId?.let { manager.cancel(it) }
                    confirmExitRunning = false
                    try { (context as? ComponentActivity)?.finishAndRemoveTask() } catch (_: Exception) {}
                }) { Text("Cancel & Exit", color = Color.Red) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirmExitRunning = false
                        try { (context as? ComponentActivity)?.moveTaskToBack(true) } catch (_: Exception) {}
                    }) { Text("Keep in Background") }
                    TextButton(onClick = { confirmExitRunning = false }) { Text("Stay") }
                }
            }
        )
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
                        historyHits = emptyList()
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
