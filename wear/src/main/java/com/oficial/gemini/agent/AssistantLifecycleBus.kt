package com.oficial.gemini.agent

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Foreground UI lifecycle request; never kills other apps or clears user data. */
internal object AssistantLifecycleBus {
    private val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val closeRequests = requests.asSharedFlow()
    fun requestClose(): Boolean = requests.subscriptionCount.value > 0 && requests.tryEmit(Unit)
    private val clearRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val clearConversationRequests = clearRequests.asSharedFlow()
    fun requestClearConversation(): Boolean = clearRequests.subscriptionCount.value > 0 && clearRequests.tryEmit(Unit)
}
