package com.neurasamu.build.samuline.data

import com.neurasamu.build.samuline.ui.SingleAction
import kotlinx.coroutines.flow.MutableStateFlow

object OverlayButtonState {
    val currentAction = MutableStateFlow(SingleAction.PASTE)
    val singleModeActive = MutableStateFlow(false)
    val overlayRunning = MutableStateFlow(false)
    @Volatile var onActionClick: (() -> Unit)? = null
}
