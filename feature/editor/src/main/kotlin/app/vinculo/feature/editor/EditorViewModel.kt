package app.vinculo.feature.editor

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.data.PhotoEncoder
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DraftField
import app.vinculo.core.model.FieldLabel
import app.vinculo.core.model.PhoneNumbers
import app.vinculo.core.model.PhotoChange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Datos con los que llega el editor desde otras apps (p. ej. "añadir este número"). */
data class Prefill(val name: String? = null, val phone: String? = null, val email: String? = null)

/** Tipo de lista editable. */
enum class FieldKind { Phone, Email, Address, Website, Event }

data class EditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val draft: ContactDraft = ContactDraft(),
    val accounts: List<AccountRef> = emptyList(),
    val dirty: Boolean = false,
    val saving: Boolean = false,
)

sealed interface EditorEvent {
    data class Saved(val contactId: Long) : EditorEvent
    data class Failed(val reason: String) : EditorEvent
    data object Empty : EditorEvent
    /** Ya hay un contacto con ese número: se pregunta antes de crear un duplicado. */
    data class Duplicate(val name: String, val contactId: Long, val number: String) : EditorEvent
}

class EditorViewModel(
    private val repository: ContactsRepository,
    private val resolver: ContentResolver,
    private val contactId: Long?,
    prefill: Prefill,
    /** Contacto que ya tiene ese número (id y nombre), para evitar duplicados. */
    private val findByNumber: suspend (String) -> Pair<Long, String>? = { null },
) : ViewModel() {

    /** Números tal como estaban guardados: no se tocan si el usuario no los cambia. */
    private var originalPhones: Set<String> = emptySet()

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<EditorEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<EditorEvent> = _events

    init {
        viewModelScope.launch {
            val existing = contactId?.let { repository.loadDraft(it) }
            originalPhones = existing?.phones?.map { it.value }?.toSet().orEmpty()
            val accounts = if (existing == null) repository.writableAccounts() else emptyList()
            var draft = existing ?: ContactDraft(account = accounts.firstOrNull() ?: AccountRef.Local)
            // Lo que trae la otra app se añade sin pisar lo existente.
            prefill.name?.takeIf { existing == null && it.isNotBlank() }?.let { full ->
                val parts = full.trim().split(Regex("\\s+"), limit = 2)
                draft = draft.copy(given = parts[0], family = parts.getOrElse(1) { "" })
            }
            prefill.phone?.takeIf(String::isNotBlank)?.let { p ->
                if (draft.phones.none { it.value.filter(Char::isDigit) == p.filter(Char::isDigit) }) {
                    draft = draft.copy(phones = draft.phones + DraftField(p, FieldLabel.Mobile))
                }
            }
            prefill.email?.takeIf(String::isNotBlank)?.let { e -> draft = draft.copy(emails = draft.emails + DraftField(e, FieldLabel.Home)) }
            if (draft.phones.isEmpty()) draft = draft.copy(phones = listOf(DraftField(label = FieldLabel.Mobile)))
            _state.value = EditorUiState(
                loading = false, isNew = existing == null, draft = draft, accounts = accounts,
                dirty = prefill.phone != null && existing != null,
            )
        }
    }

    private fun edit(block: (ContactDraft) -> ContactDraft) = _state.update { it.copy(draft = block(it.draft), dirty = true) }

    fun setName(given: String? = null, family: String? = null, prefix: String? = null, middle: String? = null, suffix: String? = null) =
        edit { d ->
            d.copy(
                given = given ?: d.given, family = family ?: d.family, prefix = prefix ?: d.prefix,
                middle = middle ?: d.middle, suffix = suffix ?: d.suffix,
            )
        }

    fun setNickname(v: String) = edit { it.copy(nickname = v) }
    fun setCompany(v: String) = edit { it.copy(company = v) }
    fun setTitle(v: String) = edit { it.copy(title = v) }
    fun setNote(v: String) = edit { it.copy(note = v) }
    fun setAccount(a: AccountRef) = edit { it.copy(account = a) }

    fun fields(kind: FieldKind, d: ContactDraft = _state.value.draft): List<DraftField> = when (kind) {
        FieldKind.Phone -> d.phones
        FieldKind.Email -> d.emails
        FieldKind.Address -> d.addresses
        FieldKind.Website -> d.websites
        FieldKind.Event -> d.events
    }

    private fun withFields(d: ContactDraft, kind: FieldKind, list: List<DraftField>) = when (kind) {
        FieldKind.Phone -> d.copy(phones = list)
        FieldKind.Email -> d.copy(emails = list)
        FieldKind.Address -> d.copy(addresses = list)
        FieldKind.Website -> d.copy(websites = list)
        FieldKind.Event -> d.copy(events = list)
    }

    fun addField(kind: FieldKind) = edit { d ->
        val label = when (kind) {
            FieldKind.Phone -> FieldLabel.Mobile
            FieldKind.Email, FieldKind.Address -> FieldLabel.Home
            FieldKind.Website -> FieldLabel.Other
            FieldKind.Event -> FieldLabel.Birthday
        }
        withFields(d, kind, fields(kind, d) + DraftField(label = label))
    }

    fun updateField(kind: FieldKind, index: Int, value: String? = null, label: FieldLabel? = null) = edit { d ->
        val list = fields(kind, d).toMutableList()
        if (index !in list.indices) return@edit d
        list[index] = list[index].copy(value = value ?: list[index].value, label = label ?: list[index].label)
        withFields(d, kind, list)
    }

    fun removeField(kind: FieldKind, index: Int) = edit { d ->
        withFields(d, kind, fields(kind, d).filterIndexed { i, _ -> i != index })
    }

    fun setPhoto(uri: Uri) = viewModelScope.launch {
        val jpeg = withContext(Dispatchers.IO) { PhotoEncoder.encodeForContact(resolver, uri) } ?: return@launch
        edit { it.copy(photoChange = PhotoChange.Set(jpeg)) }
    }

    fun removePhoto() = edit { it.copy(photoChange = PhotoChange.Remove) }

    /**
     * Guarda. Los números nuevos o cambiados se guardan en E.164 (+50499643422) si son
     * válidos; los que el usuario no tocó se quedan como estaban. Con [force] = false se
     * comprueba antes que ningún otro contacto tenga ya ese número.
     */
    fun save(force: Boolean = false) {
        val current = _state.value.draft
        if (current.isEmpty) {
            _events.tryEmit(EditorEvent.Empty)
            return
        }
        val draft = current.copy(
            phones = current.phones.map { f ->
                if (f.value in originalPhones) f else f.copy(value = PhoneNumbers.toE164(f.value) ?: f.value.trim())
            },
        )
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            if (!force) {
                val duplicate = draft.phones.filter { it.value !in originalPhones }.firstNotNullOfOrNull { f ->
                    findByNumber(f.value)?.takeIf { it.first != contactId }?.let { EditorEvent.Duplicate(it.second, it.first, f.value) }
                }
                if (duplicate != null) {
                    _state.update { it.copy(saving = false) }
                    _events.tryEmit(duplicate)
                    return@launch
                }
            }
            val result = repository.save(draft)
            _state.update { it.copy(saving = false) }
            result.fold(
                onSuccess = { _state.update { s -> s.copy(dirty = false) }; _events.tryEmit(EditorEvent.Saved(it)) },
                onFailure = { _events.tryEmit(EditorEvent.Failed(it.message ?: it.javaClass.simpleName)) },
            )
        }
    }
}
