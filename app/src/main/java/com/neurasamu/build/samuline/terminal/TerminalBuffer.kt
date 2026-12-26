package com.neurasamu.build.samuline.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

class TerminalBuffer {
    private data class StyledChar(
        val ch: Char,
        val fg: Long = 0L,
        val bg: Long = 0L,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false
    )

    private val lines = mutableListOf<MutableList<StyledChar>>(mutableListOf())
    private var row = 0
    private var col = 0

    private var curFg = 0L
    private var curBg = 0L
    private var curBold = false
    private var curItalic = false
    private var curUnderline = false
    private var curInverse = false

    private var inAnsi = false
    private var ansiOsc = false
    private var oscEsc = false
    private var escPending = false
    private val ansiParams = StringBuilder()

    val lineCount: Int
        get() {
            if (lines.isEmpty()) return 0
            val effective = if (lines.size > 1 && lines.last().isEmpty()) lines.size - 1 else lines.size
            return effective
        }

    fun clear() {
        lines.clear()
        lines.add(mutableListOf())
        row = 0
        col = 0
        curFg = 0L
        curBg = 0L
        curBold = false
        curItalic = false
        curUnderline = false
        curInverse = false
        inAnsi = false
        ansiOsc = false
        oscEsc = false
        escPending = false
        ansiParams.clear()
    }

    fun setRaw(raw: String) {
        clear()
        feed(raw)
    }

    fun feed(chunk: String) {
        if (chunk.isEmpty()) return
        var i = 0
        if (escPending && chunk.isNotEmpty()) {
            escPending = false
            val next = chunk[0]
            if (next == '[') {
                inAnsi = true
                ansiParams.clear()
                i = 1
            } else if (next == ']') {
                inAnsi = true
                ansiOsc = true
                i = 1
            } else {
                i = 1
            }
        }
        while (i < chunk.length) {
            if (inAnsi) {
                val c = chunk[i]
                i++
                if (ansiOsc) {
                    if (oscEsc) {
                        oscEsc = false
                        if (c == '\\') {
                            inAnsi = false
                            ansiOsc = false
                            ansiParams.clear()
                            continue
                        }
                    }
                    if (c == '\u0007') {
                        inAnsi = false
                        ansiOsc = false
                        ansiParams.clear()
                        continue
                    }
                    if (c == '\u001b') {
                        oscEsc = true
                    }
                    continue
                }
                ansiParams.append(c)
                if (c in '@'..'~') {
                    handleCsi(ansiParams.toString(), c)
                    ansiParams.clear()
                    inAnsi = false
                }
                continue
            }
            val c = chunk[i]
            if (c == '\u001b') {
                if (i + 1 < chunk.length) {
                    val next = chunk[i + 1]
                    if (next == '[') {
                        inAnsi = true
                        ansiParams.clear()
                        i += 2
                        continue
                    }
                    if (next == ']') {
                        inAnsi = true
                        ansiOsc = true
                        i += 2
                        continue
                    }
                    i += 2
                    continue
                } else {
                    escPending = true
                    i++
                    continue
                }
            }
            i++
            when (c) {
                '\r' -> col = 0
                '\n' -> handleNewline()
                '\b' -> if (col > 0) col--
                '\t' -> col = ((col / 8) + 1) * 8
                '\u0007' -> {}
                else -> if (c >= ' ' || c == '\u00A0') putChar(c)
            }
        }
    }

    private fun ensureLine(r: Int) {
        while (lines.size <= r) lines.add(mutableListOf())
    }

    private fun lineToString(line: List<StyledChar>): String {
        val sb = StringBuilder(line.size)
        for (sc in line) sb.append(sc.ch)
        return sb.toString()
    }

    private fun handleNewline() {
        val currentLine = lines.getOrNull(row)
        if (currentLine != null && lines.size > 1) {
            val text = lineToString(currentLine).trimStart()
            if (text.startsWith("Refreshing run status every")) {
                lines.clear()
                lines.add(currentLine)
                row = 0
                col = currentLine.size
            }
        }
        row++
        col = 0
        ensureLine(row)
    }

    private fun putChar(c: Char) {
        ensureLine(row)
        val line = lines[row]
        while (line.size < col) line.add(StyledChar(' '))
        var fg = curFg
        var bg = curBg
        if (curInverse) {
            val tmp = fg
            fg = if (bg != 0L) bg else 0xFFE5E5E5L
            bg = if (tmp != 0L) tmp else 0xFF000000L
        }
        val sc = StyledChar(c, fg, bg, curBold, curItalic, curUnderline)
        if (col < line.size) line[col] = sc else line.add(sc)
        col++
    }

    private fun handleCsi(paramsRaw: String, final: Char) {
        if (paramsRaw.isNotEmpty() && (paramsRaw[0] == '?' || paramsRaw[0] == '>' || paramsRaw[0] == '!')) {
            return
        }
        val params = paramsRaw.replace(':', ';').split(';').mapNotNull { it.toIntOrNull() }
        when (final) {
            'm' -> handleSgr(params)
            'K' -> {
                val n = params.firstOrNull() ?: 0
                val line = lines.getOrNull(row) ?: return
                when (n) {
                    0 -> while (line.size > col) line.removeAt(line.size - 1)
                    1 -> for (k in 0 until minOf(col, line.size)) line[k] = StyledChar(' ')
                    2 -> line.clear()
                }
            }
            'J' -> {
                val n = params.firstOrNull() ?: 0
                when (n) {
                    0 -> {
                        lines.getOrNull(row)?.let { line ->
                            while (line.size > col) line.removeAt(line.size - 1)
                        }
                        while (lines.size > row + 1) lines.removeAt(lines.size - 1)
                    }
                    1 -> {
                        for (r in 0 until row) lines.getOrNull(r)?.clear()
                        lines.getOrNull(row)?.let { line ->
                            for (k in 0 until minOf(col, line.size)) line[k] = StyledChar(' ')
                        }
                    }
                    2, 3 -> {
                        lines.clear()
                        lines.add(mutableListOf())
                        row = 0
                        col = 0
                    }
                }
            }
            'A' -> {
                val n = params.firstOrNull() ?: 1
                row = maxOf(0, row - n)
                col = minOf(col, lines.getOrNull(row)?.size ?: 0)
            }
            'B' -> {
                val n = params.firstOrNull() ?: 1
                row += n
                ensureLine(row)
                col = minOf(col, lines[row].size)
            }
            'C' -> {
                val n = params.firstOrNull() ?: 1
                col += n
            }
            'D' -> {
                val n = params.firstOrNull() ?: 1
                col = maxOf(0, col - n)
            }
            'G' -> {
                val c = (params.firstOrNull() ?: 1) - 1
                col = maxOf(0, c)
            }
            'd' -> {
                val r = (params.firstOrNull() ?: 1) - 1
                row = maxOf(0, r)
                ensureLine(row)
            }
            'H', 'f' -> {
                val r = (params.getOrNull(0) ?: 1) - 1
                val c = (params.getOrNull(1) ?: 1) - 1
                row = maxOf(0, r)
                col = maxOf(0, c)
                ensureLine(row)
            }
        }
    }

    private fun handleSgr(params: List<Int>) {
        if (params.isEmpty()) {
            curFg = 0L
            curBg = 0L
            curBold = false
            curItalic = false
            curUnderline = false
            curInverse = false
            return
        }
        var i = 0
        while (i < params.size) {
            val p = params[i]
            when {
                p == 0 -> {
                    curFg = 0L
                    curBg = 0L
                    curBold = false
                    curItalic = false
                    curUnderline = false
                    curInverse = false
                }
                p == 1 -> curBold = true
                p == 2 -> curBold = false
                p == 3 -> curItalic = true
                p == 4 -> curUnderline = true
                p == 7 -> curInverse = true
                p == 22 -> curBold = false
                p == 23 -> curItalic = false
                p == 24 -> curUnderline = false
                p == 27 -> curInverse = false
                p in 30..37 -> curFg = palette(p - 30)
                p in 90..97 -> curFg = palette(8 + (p - 90))
                p == 39 -> curFg = 0L
                p in 40..47 -> curBg = palette(p - 40)
                p in 100..107 -> curBg = palette(8 + (p - 100))
                p == 49 -> curBg = 0L
                p == 38 || p == 48 -> {
                    val mode = params.getOrNull(i + 1)
                    if (mode == 5 && i + 2 < params.size) {
                        val idx = params[i + 2]
                        val color = color256(idx)
                        if (p == 38) curFg = color else curBg = color
                        i += 2
                    } else if (mode == 2 && i + 4 < params.size) {
                        val r = params[i + 2].coerceIn(0, 255)
                        val g = params[i + 3].coerceIn(0, 255)
                        val b = params[i + 4].coerceIn(0, 255)
                        val color = (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
                        if (p == 38) curFg = color else curBg = color
                        i += 4
                    }
                }
            }
            i++
        }
    }

    private fun palette(i: Int): Long = when (i) {
        0 -> 0xFF1C1C1C
        1 -> 0xFFCD3131
        2 -> 0xFF0DBC79
        3 -> 0xFFE5E510
        4 -> 0xFF2472C8
        5 -> 0xFFBC3FBC
        6 -> 0xFF11A8CD
        7 -> 0xFFE5E5E5
        8 -> 0xFF666666
        9 -> 0xFFF14C4C
        10 -> 0xFF23D18B
        11 -> 0xFFF5F543
        12 -> 0xFF3B8EEA
        13 -> 0xFFD670D6
        14 -> 0xFF29B8DB
        15 -> 0xFFFFFFFF
        else -> 0xFFE5E5E5
    }

    private fun color256(idx: Int): Long {
        val n = idx.coerceIn(0, 255)
        if (n < 16) return palette(n)
        if (n < 232) {
            val v = n - 16
            val r = (v / 36) * 51
            val g = ((v % 36) / 6) * 51
            val b = (v % 6) * 51
            return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
        }
        val gray = 8 + (n - 232) * 10
        return (0xFFL shl 24) or (gray.toLong() shl 16) or (gray.toLong() shl 8) or gray.toLong()
    }

    fun toPlainText(): String {
        val effective = if (lines.size > 1 && lines.last().isEmpty()) lines.size - 1 else lines.size
        if (effective <= 0) return ""
        val sb = StringBuilder()
        for (i in 0 until effective) {
            if (i > 0) sb.append('\n')
            sb.append(lineToString(lines[i]).trimEnd())
        }
        return sb.toString().trimEnd()
    }

    fun toAnnotatedString(): AnnotatedString {
        val annLines = toAnnotatedLines(-1)
        val b = AnnotatedString.Builder()
        annLines.forEachIndexed { idx, line ->
            if (idx > 0) b.append("\n")
            b.append(line)
        }
        return b.toAnnotatedString()
    }

    fun toAnnotatedLines(limit: Int = -1): List<AnnotatedString> {
        val effective = if (lines.size > 1 && lines.last().isEmpty()) lines.size - 1 else lines.size
        if (effective <= 0) return emptyList()
        val start = if (limit > 0 && effective > limit) effective - limit else 0
        val out = ArrayList<AnnotatedString>(effective - start)
        var stderrSection = false
        val errorRegex = Regex("(?i)(\\berror\\b|\\bfatal\\b|\\bfailed\\b|exception|not found|permission denied|traceback|panic)")
        for (r in start until effective) {
            val line = lines[r]
            val text = lineToString(line)
            val trimmed = text.trimStart()
            if (trimmed.startsWith("[STDERR]")) stderrSection = true
            val errorLine = stderrSection || errorRegex.containsMatchIn(text)
            if (text.isEmpty()) {
                out.add(AnnotatedString(""))
                continue
            }
            val builder = AnnotatedString.Builder()
            var i = 0
            while (i < line.size) {
                val first = line[i]
                var j = i + 1
                while (j < line.size) {
                    val nxt = line[j]
                    if (nxt.fg != first.fg || nxt.bg != first.bg || nxt.bold != first.bold ||
                        nxt.italic != first.italic || nxt.underline != first.underline
                    ) break
                    j++
                }
                val chunk = StringBuilder(j - i)
                for (k in i until j) chunk.append(line[k].ch)
                val startIdx = builder.length
                builder.append(chunk.toString())
                var fg = first.fg
                if (fg == 0L && errorLine) fg = 0xFFFF5252L
                if (fg != 0L || first.bg != 0L || first.bold || first.italic || first.underline) {
                    builder.addStyle(
                        SpanStyle(
                            color = if (fg != 0L) Color(fg) else Color.Unspecified,
                            background = if (first.bg != 0L) Color(first.bg) else Color.Unspecified,
                            fontWeight = if (first.bold) FontWeight.Bold else null,
                            fontStyle = if (first.italic) FontStyle.Italic else null,
                            textDecoration = if (first.underline) TextDecoration.Underline else null
                        ),
                        startIdx,
                        builder.length
                    )
                }
                i = j
            }
            out.add(builder.toAnnotatedString())
        }
        return out
    }
}
