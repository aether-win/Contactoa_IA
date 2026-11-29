package app.vinculo.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.model.ContactDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data object Missing : DetailUiState
    data class Loaded(val contact: ContactDetail) : DetailUiState
}

class DetailViewModel(
    private val repository: ContactsRepository,
    contactId: Long,
) : ViewModel() {

    val state: StateFlow<DetailUiState> = repository.observeContact(contactId)
        .map { it?.let(DetailUiState::Loaded) ?: DetailUiState.Missing }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState.Loading)

    private val _deleted = MutableStateFlow(false)
    /** Pasa a `true` cuando el contacto se elimina; la pantalla debe cerrarse. */
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    fun toggleFavorite() {
        val contact = (state.value as? DetailUiState.Loaded)?.contact ?: return
        viewModelScope.launch { repository.setFavorite(contact.id, !contact.isFavorite) }
    }

    /** El contacto en formato vCard, para compartirlo. */
    suspend fun vcard(): String? {
        val contact = (state.value as? DetailUiState.Loaded)?.contact ?: return null
        val draft = repository.exportDrafts(listOf(contact.id)).firstOrNull() ?: return null
        return app.vinculo.core.vcard.VCardWriter.write(listOf(draft))
    }

    fun delete() {
        val contact = (state.value as? DetailUiState.Loaded)?.contact ?: return
        viewModelScope.launch {
            repository.deleteContact(contact.id, contact.lookupKey)
            _deleted.value = true
        }
    }
}
