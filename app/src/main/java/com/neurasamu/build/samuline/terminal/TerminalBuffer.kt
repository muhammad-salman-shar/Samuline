package com.neurasamu.build.samuline.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight

class TerminalBuffer {
    private data class StyledChar(val ch: Char, val fg: Int = -1, val bold: Boolean = false)

    private val lines = mutableListOf<MutableList<StyledChar>>(mutableListOf())
    private var row = 0
    private var col = 0
    private var curFg = -1
    private var curBold = false

    fun clear() {
        lines.clear()
        lines.add(mutableListOf())
        row = 0
        col = 0
        curFg = -1
        curBold = false
    }

    fun setRaw(raw: String) {
        clear()
        if (raw.isEmpty()) return
        var text = raw
        val header = "Refreshing run status every"
        val indices = mutableListOf<Int>()
        var idx = text.indexOf(header)
        while (idx >= 0) {
            indices.add(idx)
            idx = text.indexOf(header, idx + 1)
        }
        if (indices.size >= 2) {
            text = text.substring(indices.last())
        }
        parse(text)
    }

    fun toPlainText(): String {
        return lines.joinToString("\n") { line ->
            buildString { line.forEach { append(it.ch) } }.trimEnd()
        }.trimEnd()
    }

    fun toAnnotatedString(): AnnotatedString {
        val sb = AnnotatedString.Builder()
        lines.forEachIndexed { lineIdx, line ->
            if (lineIdx > 0) sb.append("\n")
            var i = 0
            while (i < line.size) {
                val first = line[i]
                var j = i + 1
                while (j < line.size && line[j].fg == first.fg && line[j].bold == first.bold) j++
                val text = buildString { for (k in i until j) append(line[k].ch) }
                val start = sb.length
                sb.append(text)
                if (first.fg != -1 || first.bold) {
                    sb.addStyle(
                        SpanStyle(
                            color = sgrToColor(first.fg),
                            fontWeight = if (first.bold) FontWeight.Bold else null
                        ),
                        start,
                        sb.length
                    )
                }
                i = j
            }
        }
        return sb.toAnnotatedString()
    }

    private fun ensureLine(r: Int) {
        while (lines.size <= r) lines.add(mutableListOf())
    }

    private fun putChar(c: Char) {
        ensureLine(row)
        val line = lines[row]
        while (line.size < col) line.add(StyledChar(' '))
        val sc = StyledChar(c, curFg, curBold)
        if (col < line.size) line[col] = sc else line.add(sc)
        col++
    }

    private fun parse(text: String) {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '\u001b' && i + 1 < text.length && text[i + 1] == '[' -> {
                    var j = i + 2
                    while (j < text.length && text[j] !in '\u0040'..'\u007e') j++
                    if (j < text.length) {
                        val params = text.substring(i + 2, j)
                        val final = text[j]
                        handleCsi(params, final)
                        i = j + 1
                    } else {
                        i = text.length
                    }
                }
                c == '\r' -> { col = 0; i++ }
                c == '\n' -> { row++; col = 0; ensureLine(row); i++ }
                c == '\b' -> { if (col > 0) col--; i++ }
                c == '\t' -> { col = ((col / 8) + 1) * 8; i++ }
                c == '\u0007' -> i++
                c < ' ' -> i++
                else -> { putChar(c); i++ }
            }
        }
    }

    private fun handleCsi(paramsRaw: String, final: Char) {
        val params = paramsRaw.split(';').mapNotNull { it.toIntOrNull() }
        when (final) {
            'm' -> {
                if (params.isEmpty()) {
                    curFg = -1; curBold = false
                } else {
                    for (p in params) {
                        when (p) {
                            0 -> { curFg = -1; curBold = false }
                            1 -> curBold = true
                            22 -> curBold = false
                            in 30..37 -> curFg = p
                            in 90..97 -> curFg = p
                            39 -> curFg = -1
                        }
                    }
                }
            }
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
                    2, 3 -> { lines.clear(); lines.add(mutableListOf()); row = 0; col = 0 }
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
            'C' -> { val n = params.firstOrNull() ?: 1; col += n }
            'D' -> { val n = params.firstOrNull() ?: 1; col = maxOf(0, col - n) }
            'H', 'f' -> {
                val r = (params.getOrNull(0) ?: 1) - 1
                val c = (params.getOrNull(1) ?: 1) - 1
                row = maxOf(0, r)
                col = maxOf(0, c)
                ensureLine(row)
            }
        }
    }

    private fun sgrToColor(code: Int): Color = when (code) {
        30 -> Color(0xFF000000)
        31 -> Color(0xFFE53935)
        32 -> Color(0xFF43A047)
        33 -> Color(0xFFFB8C00)
        34 -> Color(0xFF1E88E5)
        35 -> Color(0xFF8E24AA)
        36 -> Color(0xFF00ACC1)
        37 -> Color(0xFFE0E0E0)
        90 -> Color(0xFF757575)
        91 -> Color(0xFFFF5252)
        92 -> Color(0xFF69F0AE)
        93 -> Color(0xFFFFD740)
        94 -> Color(0xFF448AFF)
        95 -> Color(0xFFE040FB)
        96 -> Color(0xFF18FFFF)
        97 -> Color(0xFFFFFFFF)
        else -> Color(0xFFE0E0E0)
    }
}
