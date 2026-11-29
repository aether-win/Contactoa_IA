package app.vinculo.feature.messaging.chat

import android.telephony.SmsMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.MessagingRepository
import app.vinculo.core.messaging.model.Message
import app.vinculo.core.messaging.model.Participant
import app.vinculo.core.messaging.model.SimCard
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val loading: Boolean = true,
    val participants: List<Participant> = emptyList(),
    val messages: List<Message> = emptyList(),
    val sims: List<SimCard> = emptyList(),
    val selectedSubscriptionId: Int = -1,
    val isBlocked: Boolean = false,
    val isArchived: Boolean = false,
) {
    val title: String get() = participants.joinToString(", ") { it.title }
    val single: Participant? get() = participants.singleOrNull()
    val selectedSim: SimCard? get() = sims.firstOrNull { it.subscriptionId == selectedSubscriptionId }
}

/** Texto del redactor y cuántos SMS ocupará. */
data class ComposerState(val text: String = "", val segments: Int = 0, val remaining: Int = 0)

sealed interface ChatEvent {
    data class SendFailed(val reason: String) : ChatEvent
    data object Deleted : ChatEvent
}

@OptIn(FlowPreview::class)
class ChatViewModel(
    private val repository: MessagingRepository,
    private val threadId: Long,
    initialText: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private val _composer = MutableStateFlow(ComposerState())
    val composer: StateFlow<ComposerState> = _composer.asStateFlow()

    private val _events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ChatEvent> = _events

    /** La pantalla está visible: los mensajes nuevos se marcan como leídos al llegar. */
    private var visible = false

    init {
        viewModelScope.launch {
            val participants = repository.participants(threadId)
            val sims = repository.sims()
            val default = repository.defaultSubscriptionId()
            val selected = sims.firstOrNull { it.subscriptionId == default }?.subscriptionId
                ?: sims.firstOrNull()?.subscriptionId ?: -1
            val blocked = participants.singleOrNull()?.let { repository.isBlocked(it.address) } ?: false
            _state.update {
                it.copy(participants = participants, sims = sims, selectedSubscriptionId = selected, isBlocked = blocked)
            }
            val text = initialText?.takeIf(String::isNotBlank) ?: repository.draft(threadId).orEmpty()
            onTextChange(text)
        }
        viewModelScope.launch {
            repository.observeMessages(threadId).collect { messages ->
                _state.update { it.copy(loading = false, messages = messages) }
                if (visible && messages.any { it.isIncoming && !it.isRead }) repository.markRead(threadId)
            }
        }
        // Guarda el borrador poco después de que el usuario deja de escribir.
        viewModelScope.launch {
            _composer.drop(1).debounce(700).collect { repository.saveDraft(threadId, it.text) }
        }
    }

    fun onVisible(isVisible: Boolean) {
        visible = isVisible
        Messaging.visibleThreadId = if (isVisible) threadId else null
        if (isVisible) viewModelScope.launch { repository.markRead(threadId) }
    }

    fun onTextChange(text: String) {
        val info = if (text.isEmpty()) null else runCatching { SmsMessage.calculateLength(text, false) }.getOrNull()
        _composer.value = ComposerState(text = text, segments = info?.get(0) ?: 0, remaining = info?.get(2) ?: 0)
    }

    fun selectSim(subscriptionId: Int) = _state.update { it.copy(selectedSubscriptionId = subscriptionId) }

    fun send() {
        val body = _composer.value.text.trim()
        if (body.isEmpty()) return
        onTextChange("")
        viewModelScope.launch {
            val result = repository.send(threadId, body, _state.value.selectedSubscriptionId)
            result.exceptionOrNull()?.let { error ->
                onTextChange(body) // devolver el texto para no perderlo
                _events.emit(ChatEvent.SendFailed(error.message ?: error.javaClass.simpleName))
            }
        }
    }

    fun retry(message: Message) = viewModelScope.launch {
        repository.retry(message, _state.value.selectedSubscriptionId).exceptionOrNull()?.let {
            _events.emit(ChatEvent.SendFailed(it.message ?: it.javaClass.simpleName))
        }
    }

    fun deleteMessage(message: Message) = viewModelScope.launch { repository.deleteMessage(message) }

    fun toggleBlocked() = viewModelScope.launch {
        val address = _state.value.single?.address ?: return@launch
        val nowBlocked = if (_state.value.isBlocked) !repository.unblock(address) else repository.block(address)
        _state.update { it.copy(isBlocked = nowBlocked) }
    }

    fun archive() = viewModelScope.launch {
        repository.setArchived(threadId, true)
        _state.update { it.copy(isArchived = true) }
    }

    fun deleteConversation() = viewModelScope.launch {
        repository.deleteConversation(threadId)
        _events.emit(ChatEvent.Deleted)
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCleared() {
        if (Messaging.visibleThreadId == threadId) Messaging.visibleThreadId = null
        // El borrador debe guardarse aunque la pantalla ya no exista.
        val text = _composer.value.text
        GlobalScope.launch { repository.saveDraft(threadId, text) }
    }
}
