package app.vinculo.feature.messaging.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.vinculo.core.messaging.MessagingRepository
import app.vinculo.feature.messaging.common.LockGate

/** Abre un chat pidiendo antes la huella si la conversación está protegida. */
@Composable
fun ChatEntry(repository: MessagingRepository, threadId: Long, content: @Composable () -> Unit) {
    val locked by produceState<Boolean?>(null, threadId) { value = repository.isLocked(threadId) }
    val isLocked = locked ?: return
    LockGate(locked = isLocked, threadId = threadId) { content() }
}
