package app.vinculo.feature.messaging.chat

import android.telephony.SmsMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.MessagingRepository
import app.vinculo.core.messaging.local.QuickReply
import app.vinculo.core.messaging.local.ScheduledMessage
import app.vinculo.core.messaging.model.Message
import app.vinculo.core.messaging.model.Participant
import app.vinculo.core.messaging.model.SimCard
import app.vinculo.core.messaging.send.Attachment
import app.vinculo.core.messaging.send.MmsTooLargeException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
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
    val isLocked: Boolean = false,
    /** Hay dos o más ranuras SIM pero falta el permiso para listarlas (se pide al tocar el botón). */
    val simPermissionMissing: Boolean = false,
) {
    val title: String get() = participants.joinToString(", ") { it.title }
    val single: Participant? get() = participants.singleOrNull()
    val isGroup: Boolean get() = participants.size > 1
    val selectedSim: SimCard? get() = sims.firstOrNull { it.subscriptionId == selectedSubscriptionId }

    /** Nombre visible de quien envió un mensaje recibido (para chats de grupo). */
    fun nameOf(address: String): String {
        val digits = address.filter(Char::isDigit).takeLast(8)
        return participants.firstOrNull {
            it.address == address || (digits.isNotEmpty() && it.address.filter(Char::isDigit).endsWith(digits))
        }?.title ?: address
    }
}

/** Texto del redactor, adjuntos y cuántos SMS ocupará el texto. */
data class ComposerState(
    val text: String = "",
    val segments: Int = 0,
    val remaining: Int = 0,
    val attachments: List<Attachment> = emptyList(),
    val sending: Boolean = false,
) {
    val canSend: Boolean get() = !sending && (text.isNotBlank() || attachments.isNotEmpty())
}

sealed interface ChatEvent {
    data class SendFailed(val reason: String) : ChatEvent
    data class TooLarge(val maxKb: Int) : ChatEvent
    data class Scheduled(val at: Long) : ChatEvent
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

    val scheduled: StateFlow<List<ScheduledMessage>> = repository.observeScheduled(threadId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val quickReplies: StateFlow<List<QuickReply>> = repository.observeQuickReplies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** La pantalla está visible: los mensajes nuevos se marcan como leídos al llegar. */
    private var visible = false

    init {
        viewModelScope.launch {
            val participants = repository.participants(threadId)
            loadSims()
            val blocked = participants.singleOrNull()?.let { repository.isBlocked(it.address) } ?: false
            val locked = repository.isLocked(threadId)
            _state.update {
                it.copy(
                    participants = participants,
                    isBlocked = blocked, isLocked = locked,
                )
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

    /** Vuelve a leer las SIM (por ejemplo, después de conceder READ_PHONE_STATE). */
    fun reloadSims() {
        viewModelScope.launch { loadSims() }
    }

    private suspend fun loadSims() {
        val sims = repository.sims()
        val default = repository.defaultSubscriptionId()
        val selected = sims.firstOrNull { it.subscriptionId == default }?.subscriptionId
            ?: sims.firstOrNull()?.subscriptionId ?: -1
        val missing = sims.isEmpty() && repository.simPermissionNeeded()
        _state.update { it.copy(sims = sims, selectedSubscriptionId = selected, simPermissionMissing = missing) }
    }

    fun onVisible(isVisible: Boolean) {
        visible = isVisible
        Messaging.visibleThreadId = if (isVisible) threadId else null
        if (isVisible) viewModelScope.launch { repository.markRead(threadId) }
    }

    fun onTextChange(text: String) {
        val info = if (text.isEmpty()) null else runCatching { SmsMessage.calculateLength(text, false) }.getOrNull()
        _composer.update { it.copy(text = text, segments = info?.get(0) ?: 0, remaining = info?.get(2) ?: 0) }
    }

    fun insertQuickReply(text: String) {
        val current = _composer.value.text
        onTextChange(if (current.isBlank()) text else "$current $text")
    }

    fun addAttachments(items: List<Attachment>) =
        _composer.update { c -> c.copy(attachments = (c.attachments + items).distinctBy { it.uri }.take(MAX_ATTACHMENTS)) }

    fun removeAttachment(item: Attachment) = _composer.update { it.copy(attachments = it.attachments - item) }

    fun selectSim(subscriptionId: Int) = _state.update { it.copy(selectedSubscriptionId = subscriptionId) }

    fun send() {
        val snapshot = _composer.value
        if (!snapshot.canSend) return
        val body = snapshot.text.trim()
        _composer.update { it.copy(sending = true) }
        viewModelScope.launch {
            val result = repository.send(threadId, body, _state.value.selectedSubscriptionId, snapshot.attachments)
            val error = result.exceptionOrNull()
            if (error == null) {
                _composer.value = ComposerState()
            } else {
                _composer.update { it.copy(sending = false) } // se conservan texto y adjuntos
                _events.emit(
                    if (error is MmsTooLargeException) ChatEvent.TooLarge(error.maxBytes / 1024)
                    else ChatEvent.SendFailed(error.message ?: error.javaClass.simpleName),
                )
            }
        }
    }

    /** Programa el texto actual para [at] (milisegundos). */
    fun schedule(at: Long) {
        val body = _composer.value.text.trim()
        if (body.isEmpty()) return
        viewModelScope.launch {
            repository.schedule(threadId, body, at, _state.value.selectedSubscriptionId)
            _composer.value = ComposerState()
            _events.emit(ChatEvent.Scheduled(at))
        }
    }

    fun cancelScheduled(item: ScheduledMessage) = viewModelScope.launch { repository.cancelScheduled(item.id) }

    /** Devuelve al redactor un programado para editarlo. */
    fun editScheduled(item: ScheduledMessage) = viewModelScope.launch {
        repository.cancelScheduled(item.id)
        onTextChange(item.body)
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

    fun toggleLocked() = viewModelScope.launch {
        val locked = !_state.value.isLocked
        repository.setLocked(threadId, locked)
        _state.update { it.copy(isLocked = locked) }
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

    private companion object {
        const val MAX_ATTACHMENTS = 10
    }
}
