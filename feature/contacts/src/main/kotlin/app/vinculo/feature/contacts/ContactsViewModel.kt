package app.vinculo.feature.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.model.ContactSearch
import app.vinculo.core.model.ContactSummary
import app.vinculo.core.vcard.VCardWriter
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class ContactsTab { All, Favorites }

data class ContactSection(val letter: Char, val contacts: List<ContactSummary>)

data class ContactsUiState(
    val loading: Boolean = true,
    val query: String = "",
    val tab: ContactsTab = ContactsTab.All,
    val sections: List<ContactSection> = emptyList(),
    val favorites: List<ContactSummary> = emptyList(),
    val totalCount: Int = 0,
    val favoriteCount: Int = 0,
)

/** Resultado de una acción en lote, para avisar al usuario. */
sealed interface ContactsEvent {
    data class Deleted(val count: Int, val failed: Int) : ContactsEvent
    data class ShareVcard(val vcard: String, val count: Int) : ContactsEvent
}

class ContactsViewModel(private val repository: ContactsRepository) : ViewModel() {

    private val query = MutableStateFlow("")
    private val tab = MutableStateFlow(ContactsTab.All)

    val state: StateFlow<ContactsUiState> =
        combine(repository.observeContacts(), query, tab) { all, q, t ->
            val filtered = ContactSearch.filter(all, q)
            ContactsUiState(
                loading = false,
                query = q,
                tab = t,
                sections = filtered
                    .groupBy { it.sectionLetter }
                    .toSortedMap(compareBy { if (it == '#') '￿' else it }) // '#' al final
                    .map { (letter, items) -> ContactSection(letter, items) },
                favorites = filtered.filter { it.isFavorite },
                totalCount = all.size,
                favoriteCount = all.count { it.isFavorite },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContactsUiState())

    fun onQueryChange(value: String) { query.value = value }
    fun onTabChange(value: ContactsTab) { tab.value = value }

    // ------------------------------------------------------------------ selección múltiple

    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    /** Ids de los contactos seleccionados (vacío = sin modo selección). */
    val selection: StateFlow<Set<Long>> = _selection.asStateFlow()

    private val _events = MutableSharedFlow<ContactsEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<ContactsEvent> = _events

    fun toggleSelection(id: Long) = _selection.update { if (id in it) it - id else it + id }
    fun clearSelection() { _selection.value = emptySet() }

    /** Selecciona todos los contactos visibles (respeta la búsqueda actual). */
    fun selectAllVisible() {
        _selection.value = state.value.sections.flatMap { section -> section.contacts.map { it.id } }.toSet()
    }

    private fun selectedContacts(): List<ContactSummary> {
        val ids = _selection.value
        return state.value.sections.flatMap { it.contacts }.filter { it.id in ids }
    }

    /** Marca o desmarca como favoritos los seleccionados (si alguno no lo es, todos pasan a serlo). */
    fun toggleFavoriteSelected() = viewModelScope.launch {
        val chosen = selectedContacts()
        val makeFavorite = chosen.any { !it.isFavorite }
        chosen.forEach { repository.setFavorite(it.id, makeFavorite) }
        clearSelection()
    }

    /** Elimina los seleccionados (la pantalla pide confirmación y el permiso antes). */
    fun deleteSelected() = viewModelScope.launch {
        val chosen = selectedContacts()
        var failed = 0
        chosen.forEach { contact ->
            runCatching { repository.deleteContact(contact.id, contact.lookupKey) }.onFailure { failed++ }
        }
        clearSelection()
        _events.emit(ContactsEvent.Deleted(chosen.size - failed, failed))
    }

    /** Prepara una vCard con todos los seleccionados para compartirla. */
    fun shareSelected() = viewModelScope.launch {
        val drafts = repository.exportDrafts(_selection.value)
        if (drafts.isNotEmpty()) _events.emit(ContactsEvent.ShareVcard(VCardWriter.write(drafts), drafts.size))
        clearSelection()
    }
}
