package com.neurasamu.build.samuline.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.core.content.FileProvider
import java.io.File

data class DeviceAuthInfo(val url: String, val code: String)

data class LinkMatch(val raw: String, val start: Int, val end: Int, val isFile: Boolean)

object LinkHandler {

    private val urlRegex = Regex("""https?://[^\s<>"']+""")
    private val schemeRegex = Regex("""(?:market|mailto|tel|content)://?[^\s<>"']+""")
    private val fileRegex = Regex("""(?:(?:/sdcard|/storage/emulated/0|/data/data/com\.termux/files/home|~)/[^\s<>"']+|\b[\w./-]+\.(?:apk|log|md|json|txt|png|jpg|jpeg|pdf|sh|py|zip|html))\b""")

    fun detectDeviceAuth(text: String): DeviceAuthInfo? {
        val urlMatch = Regex("""https://github\.com/login/device""").find(text) ?: return null
        val codeMatch = Regex("""\b([A-Z0-9]{4}-[A-Z0-9]{4})\b""").find(text) ?: return null
        return DeviceAuthInfo(urlMatch.value, codeMatch.groupValues[1])
    }

    fun findLinks(text: String): List<LinkMatch> {
        val out = mutableListOf<LinkMatch>()
        urlRegex.findAll(text).forEach { m ->
            var raw = m.value.trimEnd('.', ',', ')', ']', ';', '\'', '"')
            if (raw.isNotEmpty()) {
                out.add(LinkMatch(raw, m.range.first, m.range.first + raw.length, false))
            }
        }
        schemeRegex.findAll(text).forEach { m ->
            var raw = m.value.trimEnd('.', ',', ')', ']', ';', '\'', '"')
            if (raw.isNotEmpty()) {
                out.add(LinkMatch(raw, m.range.first, m.range.first + raw.length, false))
            }
        }
        fileRegex.findAll(text).forEach { m ->
            val raw = m.value.trimEnd('.', ',', ')', ']', ';', '\'', '"')
            if (raw.isNotEmpty() && out.none { it.start == m.range.first }) {
                out.add(LinkMatch(raw, m.range.first, m.range.first + raw.length, true))
            }
        }
        return out.sortedBy { it.start }
    }

    fun addLinksToAnnotated(
        base: AnnotatedString,
        onClick: (LinkMatch) -> Unit
    ): AnnotatedString {
        val text = base.text
        val matches = findLinks(text)
        if (matches.isEmpty()) return base

        val builder = AnnotatedString.Builder()
        builder.append(base)
        matches.forEachIndexed { idx, lm ->
            val link = LinkAnnotation.Clickable(
                tag = "samuline_link_$idx",
                styles = TextLinkStyles(
                    SpanStyle(
                        color = Color(0xFF4DD0E1),
                        textDecoration = TextDecoration.Underline
                    )
                ),
                linkInteractionListener = { _ -> onClick(lm) }
            )
            builder.addLink(link, lm.start, lm.end)
        }
        return builder.toAnnotatedString()
    }

    fun annotateLinksFromText(
        text: String,
        onClick: (LinkMatch) -> Unit
    ): AnnotatedString {
        val base = AnnotatedString(text)
        return addLinksToAnnotated(base, onClick)
    }

    fun openLink(context: Context, raw: String, preferChooser: Boolean = false) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        try {
            if (trimmed.startsWith("http://0.0.0.0:") || trimmed.startsWith("https://0.0.0.0:")) {
                val rewritten = trimmed.replace("0.0.0.0", "127.0.0.1")
                openUri(context, Uri.parse(rewritten), preferChooser)
                return
            }
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://") ||
                trimmed.startsWith("market://") || trimmed.startsWith("mailto:") ||
                trimmed.startsWith("tel:") || trimmed.startsWith("content://")
            ) {
                openUri(context, Uri.parse(trimmed), preferChooser)
                return
            }
            // Local file path
            val file = resolveLocalFile(trimmed)
            if (file != null && file.exists()) {
                val uri = try {
                    FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                } catch (_: Exception) {
                    Uri.fromFile(file)
                }
                val mime = guessMime(file.name)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (preferChooser) {
                    context.startActivity(Intent.createChooser(intent, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    context.startActivity(intent)
                }
            } else {
                toast(context, "File not accessible: $trimmed")
            }
        } catch (_: ActivityNotFoundException) {
            toast(context, "No app found to open this link")
        } catch (_: SecurityException) {
            toast(context, "Permission denied opening this link")
        } catch (_: Exception) {
            toast(context, "Could not open link")
        }
    }

    private fun openUri(context: Context, uri: Uri, preferChooser: Boolean) {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (preferChooser) {
            context.startActivity(Intent.createChooser(intent, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            context.startActivity(intent)
        }
    }

    private fun resolveLocalFile(raw: String): File? {
        return when {
            raw.startsWith("/sdcard/") -> File("/storage/emulated/0/" + raw.removePrefix("/sdcard/"))
            raw.startsWith("/storage/emulated/0/") -> File(raw)
            raw.startsWith("~/") -> File("/data/data/com.termux/files/home/" + raw.removePrefix("~/"))
            else -> File(raw)
        }
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    private fun toast(context: Context, msg: String) {
        try {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {}
    }
}
