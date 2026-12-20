package com.neurasamu.build.samuline.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class SideKey(val id: String, val label: String? = null, val icon: ImageVector? = null)

private val sideKeys = listOf(
    SideKey("CTRL", "CTRL"),
    SideKey("ALT", "ALT"),
    SideKey("ESC", "ESC"),
    SideKey("TAB", "TAB"),
    SideKey("UP", icon = Icons.Filled.KeyboardArrowUp),
    SideKey("DOWN", icon = Icons.Filled.KeyboardArrowDown),
    SideKey("LEFT", icon = Icons.Filled.KeyboardArrowLeft),
    SideKey("RIGHT", icon = Icons.Filled.KeyboardArrowRight),
    SideKey("HOME", "HOME"),
    SideKey("END", "END"),
    SideKey("|", "|"),
    SideKey("/", "/"),
    SideKey("-", "-"),
    SideKey("~", "~"),
    SideKey("^C", "^C")
)

@Composable
fun ExtraKeysSideBar(
    expanded: Boolean,
    ctrlLatched: Boolean,
    altLatched: Boolean,
    onToggle: () -> Unit,
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxHeight()) {
        Surface(
            shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
            color = Color(0xFF161616),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(28.dp, 64.dp)
                .clickable { onToggle() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowLeft else Icons.Filled.KeyboardArrowRight,
                    contentDescription = if (expanded) "Hide extra keys" else "Show extra keys",
                    tint = Color(0xFFE0E0E0)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 28.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                color = Color(0xEE0A0A0A),
                modifier = Modifier
                    .size(48.dp, 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    sideKeys.forEach { key ->
                        val active = (key.id == "CTRL" && ctrlLatched) || (key.id == "ALT" && altLatched)
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (active) Color(0xFF1E88E5) else Color(0xFF1E1E1E),
                            modifier = Modifier
                                .size(40.dp, 30.dp)
                                .clickable { onKey(key.id) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (key.icon != null) {
                                    Icon(
                                        key.icon,
                                        contentDescription = key.id,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        key.label ?: key.id,
                                        color = Color.White,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
