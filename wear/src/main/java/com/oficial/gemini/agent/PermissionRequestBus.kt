package com.oficial.gemini.agent

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Connects a tool running in the agent engine with the foreground activity that can display
 * Android's runtime permission dialog.
 */
object PermissionRequestBus {
    private val _contactPermissionRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val contactPermissionRequests = _contactPermissionRequests.asSharedFlow()

    fun requestContactsPermission() {
        _contactPermissionRequests.tryEmit(Unit)
    }
}
