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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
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

    // ------------------------------------------------------------------ selección múltiple

    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    /** Hilos seleccionados (vacío = sin modo selección). */
    val selection: StateFlow<Set<Long>> = _selection.asStateFlow()

    fun toggleSelection(threadId: Long) = _selection.update { if (threadId in it) it - threadId else it + threadId }
    fun clearSelection() { _selection.value = emptySet() }
    fun selectAllVisible() { _selection.value = state.value.conversations.map { it.threadId }.toSet() }

    private fun selected(): List<Conversation> {
        val ids = _selection.value
        return state.value.conversations.filter { it.threadId in ids }
    }

    /** Borra todas las conversaciones seleccionadas con todos sus mensajes (la pantalla confirma antes). */
    fun deleteSelected() = viewModelScope.launch {
        val chosen = selected()
        clearSelection()
        chosen.forEach { repository.deleteConversation(it.threadId) }
        _events.emit(ConversationEvent.Deleted(chosen.size))
    }

    /** Archiva las seleccionadas (o las desarchiva si todas estaban archivadas). */
    fun archiveSelected() = viewModelScope.launch {
        val chosen = selected()
        val archive = chosen.any { !it.isArchived }
        clearSelection()
        chosen.forEach { repository.setArchived(it.threadId, archive) }
    }

    /** Menú ⋮ → «Marcar todos como leídos». */
    fun markAllRead() = viewModelScope.launch {
        _events.emit(ConversationEvent.AllRead(repository.markAllRead()))
    }

    fun markReadSelected() = viewModelScope.launch {
        val chosen = selected()
        clearSelection()
        chosen.forEach { repository.markRead(it.threadId) }
    }

    /** Fija las seleccionadas (o las desfija si todas estaban fijadas). */
    fun pinSelected() = viewModelScope.launch {
        val chosen = selected()
        val pin = chosen.any { !it.isPinned }
        clearSelection()
        chosen.forEach { repository.setPinned(it.threadId, pin) }
    }

    fun block(c: Conversation) = viewModelScope.launch {
        val ok = c.participants.all { repository.block(it.address) }
        _events.emit(if (ok) ConversationEvent.Blocked(c.title) else ConversationEvent.BlockFailed)
    }
}

sealed interface ConversationEvent {
    data class Blocked(val name: String) : ConversationEvent
    data object BlockFailed : ConversationEvent
    data class Deleted(val count: Int) : ConversationEvent
    data class AllRead(val result: app.vinculo.core.messaging.MarkAllReadResult) : ConversationEvent
}
