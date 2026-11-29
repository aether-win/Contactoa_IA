package app.vinculo.feature.messaging.newchat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.messaging.MessagingRepository
import app.vinculo.core.model.ContactSearch
import app.vinculo.core.model.ContactSummary
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NewChatUiState(
    val query: String = "",
    val contacts: List<ContactSummary> = emptyList(),
    /** Número escrito a mano, si parece un número. */
    val typedNumber: String? = null,
    /** Destinatarios elegidos para un grupo (mantener pulsado para añadir). */
    val selected: List<Recipient> = emptyList(),
)

data class Recipient(val address: String, val name: String)

/** Elegir destinatario: contactos de la agenda con teléfono, o un número escrito. */
class NewChatViewModel(
    contacts: ContactsRepository,
    private val messaging: MessagingRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow<List<Recipient>>(emptyList())
    private val _opened = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    /** Emite el hilo listo para abrir. */
    val opened: SharedFlow<Long> = _opened

    val state: StateFlow<NewChatUiState> = combine(contacts.observeContacts(), query, selected) { all, q, chosen ->
        val withPhone = all.filter { it.primaryPhone != null }
        val clean = q.trim()
        val digits = clean.filter { it.isDigit() || it == '+' }
        NewChatUiState(
            query = q,
            contacts = ContactSearch.filter(withPhone, clean),
            typedNumber = clean.takeIf { digits.count(Char::isDigit) >= 3 && clean.all { c -> c.isDigit() || c in "+-() " } },
            selected = chosen,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NewChatUiState())

    fun onQueryChange(value: String) { query.value = value }

    /** Toque: si hay grupo en curso alterna la selección; si no, abre el chat 1 a 1. */
    fun pick(address: String, name: String) {
        if (selected.value.isNotEmpty()) toggle(address, name)
        else viewModelScope.launch { _opened.emit(messaging.threadIdFor(address)) }
    }

    fun toggle(address: String, name: String) {
        selected.value = if (selected.value.any { it.address == address }) selected.value.filterNot { it.address == address }
        else selected.value + Recipient(address, name)
        query.value = ""
    }

    fun startGroup() = viewModelScope.launch {
        val addresses = selected.value.map { it.address }.toSet()
        if (addresses.isNotEmpty()) _opened.emit(messaging.threadIdFor(addresses))
    }
}
