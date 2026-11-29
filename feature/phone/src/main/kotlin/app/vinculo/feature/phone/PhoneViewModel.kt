package app.vinculo.feature.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.model.ContactSummary
import app.vinculo.core.model.DialInput
import app.vinculo.core.model.PhoneText
import app.vinculo.core.model.T9
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class DialerState(
    val number: String = "",
    /** Posición del cursor dentro de [number] (donde escriben y borran las teclas). */
    val cursor: Int = number.length,
    val matches: List<ContactSummary> = emptyList(),
    /** Contacto que ya tiene exactamente este número (null = número no guardado). */
    val savedAs: ContactSummary? = null,
) {
    /** Hay número suficiente para ofrecer guardarlo o escribirle. */
    val hasDialableNumber: Boolean get() = PhoneText.digits(number).length >= 3
}

class PhoneViewModel(
    contacts: ContactsRepository,
    callLog: CallLogRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val input = MutableStateFlow(DialInput())

    /** Coincidencias: solo se recalculan cuando cambia el número, no al mover el cursor. */
    private val found = combine(contacts.observeContacts(), input.map { it.text }.distinctUntilChanged()) { all, n ->
        val digits = n.filter(Char::isDigit)
        val saved = if (digits.length >= 3) all.firstOrNull { c -> c.primaryPhone?.let { PhoneText.sameNumber(it, n) } == true } else null
        val matches = if (digits.isEmpty()) emptyList() else all.filter { c ->
            c.phoneDigits.contains(digits) || T9.encode(c.displayName).contains(digits)
        }.filterNot { it.id == saved?.id }.take(20)
        Triple(n, matches, saved)
    }

    val dialer: StateFlow<DialerState> = combine(input, found) { i, (n, matches, saved) ->
        // El número de las coincidencias puede ir un paso por detrás: se usa siempre el actual.
        DialerState(number = i.text, cursor = i.cursor, matches = if (n == i.text) matches else emptyList(), savedAs = saved.takeIf { n == i.text })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DialerState())

    val recents: StateFlow<List<CallEntry>?> = callLog.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val directCall: StateFlow<Boolean> = settings.settings.map { it.directCall }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Escribe en la posición del cursor (no siempre al final). */
    fun press(key: Char) = input.update { it.insert(key) }
    /** Borra el carácter anterior al cursor. */
    fun backspace() = input.update { it.backspace() }
    fun clear() { input.value = DialInput() }
    fun set(value: String) { input.value = DialInput.of(value) }
    /** El usuario tocó el número: el cursor se coloca ahí. */
    fun moveCursor(position: Int) = input.update { it.moveCursor(position) }

    /** Pega un número copiado de otra app (WhatsApp, correo…). Devuelve false si no había número. */
    fun paste(text: String?): Boolean {
        val found = PhoneText.extractDialable(text) ?: return false
        input.value = DialInput.of(found)
        return true
    }

    val current: String get() = input.value.text
}
