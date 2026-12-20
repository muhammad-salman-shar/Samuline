package com.neurasamu.build.samuline.data

import kotlinx.coroutines.flow.MutableStateFlow

object PendingCommand {
    val command = MutableStateFlow<String?>(null)
    val executionId = MutableStateFlow<String?>(null)
}
