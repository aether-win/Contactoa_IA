package app.vinculo.feature.messaging.conversations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.messaging.MessagingRepository
import app.vinculo.core.messaging.model.Conversation
import app.vinculo.core.messaging.model.MessageHit
import app.vinculo.core.model.TextNormalizer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ConversationFilter { All, Unread, Archived }

data class ConversationsUiState(
    val loading: Boolean = true,
    val query: String = "",
    val filter: ConversationFilter = ConversationFilter.All,
    val conversations: List<Conversation> = emptyList(),
    val messageHits: List<MessageHit> = emptyList(),
    /** MMS avisados que no se pudieron descargar todavía. */
    val pendingMms: Int = 0,
)

class ConversationsViewModel(private val repository: MessagingRepository) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(ConversationFilter.All)

    private val _events = MutableSharedFlow<ConversationEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ConversationEvent> = _events

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val hits = query.debounce(300).mapLatest { q ->
        if (q.trim().length < 2) emptyList() else repository.searchMessages(q)
    }

    private val pending = repository.observePendingMms()

    val state: StateFlow<ConversationsUiState> =
        combine(repository.observeConversations(), query, filter, hits, pending) { all, q, f, found, waiting ->
            val byFilter = when (f) {
                ConversationFilter.All -> all.filterNot { it.isArchived }
                ConversationFilter.Unread -> all.filter { it.unreadCount > 0 && !it.isArchived }
                ConversationFilter.Archived -> all.filter { it.isArchived }
            }
            val needle = TextNormalizer.normalize(q)
            val digits = q.filter(Char::isDigit)
            val visible = if (needle.isBlank()) byFilter else all.filter { c ->
                TextNormalizer.normalize(c.title).contains(needle) ||
                    (digits.length >= 3 && c.participants.any { it.address.filter(Char::isDigit).contains(digits) })
            }
            ConversationsUiState(
                loading = false,
                query = q,
                filter = f,
                conversations = visible,
                messageHits = if (needle.isBlank()) emptyList() else {
                    val locked = all.filter { it.isLocked }.map { it.threadId }.toSet()
                    found.filterNot { it.message.threadId in locked }
                },
                pendingMms = waiting.count { !it.downloading },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConversationsUiState())

    fun onQueryChange(value: String) { query.value = value }
    fun onFilterChange(value: ConversationFilter) { filter.value = value }

    fun togglePinned(c: Conversation) = viewModelScope.launch { repository.setPinned(c.threadId, !c.isPinned) }
    fun toggleArchived(c: Conversation) = viewModelScope.launch { repository.setArchived(c.threadId, !c.isArchived) }
    fun markRead(c: Conversation) = viewModelScope.launch { repository.markRead(c.threadId) }
    fun retryPendingMms() = viewModelScope.launch { repository.retryPendingMms() }
    fun delete(c: Conversation) = viewModelScope.launch { repository.deleteConversation(c.threadId) }

    fun block(c: Conversation) = viewModelScope.launch {
        val ok = c.participants.all { repository.block(it.address) }
        _events.emit(if (ok) ConversationEvent.Blocked(c.title) else ConversationEvent.BlockFailed)
    }
}

sealed interface ConversationEvent {
    data class Blocked(val name: String) : ConversationEvent
    data object BlockFailed : ConversationEvent
}
