package com.neurasamu.build.samuline.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class SingleAction { PASTE, RUN, STOP, COPY, CLEAR_ALL }

@Composable
fun SingleActionFab(
    state: SingleAction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label: String
    val icon: ImageVector
    val bg: Color
    when (state) {
        SingleAction.PASTE -> { label = "PASTE"; icon = Icons.Filled.ContentPaste; bg = Color(0xFF1E88E5) }
        SingleAction.RUN -> { label = "RUN"; icon = Icons.Filled.PlayArrow; bg = Color(0xFF2E7D32) }
        SingleAction.STOP -> { label = "STOP"; icon = Icons.Filled.Stop; bg = Color(0xFFC62828) }
        SingleAction.COPY -> { label = "COPY"; icon = Icons.Filled.ContentCopy; bg = Color(0xFF00838F) }
        SingleAction.CLEAR_ALL -> { label = "CLEAR"; icon = Icons.Filled.DeleteSweep; bg = Color(0xFFEF6C00) }
    }
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = Color.White)
            Spacer(Modifier.width(6.dp))
            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}
