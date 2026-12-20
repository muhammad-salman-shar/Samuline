package com.neurasamu.build.samuline.ui

import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange

fun applyTextFieldKey(v: TextFieldValue, key: String, alt: Boolean): TextFieldValue {
    val text = v.text
    val sel = v.selection
    val start = minOf(sel.start, sel.end)
    val end = maxOf(sel.start, sel.end)

    fun insert(s: String): TextFieldValue {
        val newText = text.substring(0, start) + s + text.substring(end)
        return v.copy(text = newText, selection = TextRange(start + s.length))
    }

    fun moveTo(pos: Int): TextFieldValue {
        val p = pos.coerceIn(0, text.length)
        return v.copy(selection = TextRange(p))
    }

    return when (key) {
        "TAB" -> insert("\t")
        "|", "/", "-", "~" -> insert(key)
        "LEFT" -> {
            if (!sel.collapsed) moveTo(start)
            else {
                val p = if (alt) wordLeft(text, start) else (start - 1).coerceAtLeast(0)
                moveTo(p)
            }
        }
        "RIGHT" -> {
            if (!sel.collapsed) moveTo(end)
            else {
                val p = if (alt) wordRight(text, end) else (end + 1).coerceAtMost(text.length)
                moveTo(p)
            }
        }
        "UP" -> moveVertical(text, start, -1, v)
        "DOWN" -> moveVertical(text, start, 1, v)
        "HOME" -> moveTo(lineStart(text, start))
        "END" -> moveTo(lineEnd(text, start))
        else -> v
    }
}

private fun lineStart(text: String, pos: Int): Int {
    val p = pos.coerceIn(0, text.length)
    if (p == 0) return 0
    val idx = text.lastIndexOf('\n', p - 1)
    return if (idx < 0) 0 else idx + 1
}

private fun lineEnd(text: String, pos: Int): Int {
    val p = pos.coerceIn(0, text.length)
    val idx = text.indexOf('\n', p)
    return if (idx < 0) text.length else idx
}

private fun moveVertical(text: String, pos: Int, dir: Int, v: TextFieldValue): TextFieldValue {
    val start = lineStart(text, pos)
    val col = pos - start
    return if (dir < 0) {
        if (start == 0) v.copy(selection = TextRange(0))
        else {
            val prevEnd = start - 1
            val prevStart = lineStart(text, prevEnd)
            val target = (prevStart + col).coerceAtMost(prevEnd)
            v.copy(selection = TextRange(target))
        }
    } else {
        val curEnd = lineEnd(text, pos)
        if (curEnd >= text.length) v.copy(selection = TextRange(text.length))
        else {
            val nextStart = curEnd + 1
            val nextEnd = lineEnd(text, nextStart)
            val target = (nextStart + col).coerceAtMost(nextEnd)
            v.copy(selection = TextRange(target))
        }
    }
}

private fun wordLeft(text: String, pos: Int): Int {
    var i = pos.coerceIn(0, text.length)
    while (i > 0 && !text[i - 1].isWhitespace()) i--
    while (i > 0 && text[i - 1].isWhitespace()) i--
    return i
}

private fun wordRight(text: String, pos: Int): Int {
    var i = pos.coerceIn(0, text.length)
    while (i < text.length && text[i].isWhitespace()) i++
    while (i < text.length && !text[i].isWhitespace()) i++
    return i
}
