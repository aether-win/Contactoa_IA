package app.vinculo.feature.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.model.ContactSummary
import app.vinculo.core.model.TextNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class DialerState(val number: String = "", val matches: List<ContactSummary> = emptyList())

class PhoneViewModel(
    contacts: ContactsRepository,
    callLog: CallLogRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val number = MutableStateFlow("")

    val dialer: StateFlow<DialerState> = combine(contacts.observeContacts(), number) { all, n ->
        val digits = n.filter(Char::isDigit)
        DialerState(
            number = n,
            matches = if (digits.isEmpty()) emptyList() else all.filter { c ->
                c.phoneDigits.contains(digits) || T9.encode(c.displayName).contains(digits)
            }.take(20),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DialerState())

    val recents: StateFlow<List<CallEntry>?> = callLog.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val directCall: StateFlow<Boolean> = settings.settings.map { it.directCall }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun press(key: Char) { if (number.value.length < 32) number.value += key }
    fun backspace() { number.value = number.value.dropLast(1) }
    fun clear() { number.value = "" }
    fun set(value: String) { number.value = value }

    val current: String get() = number.value
}

/** Teclado telefónico: letras → dígitos (2 = abc, 3 = def…). */
object T9 {
    private val map: Map<Char, Char> = buildMap {
        listOf("abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz").forEachIndexed { i, letters ->
            letters.forEach { put(it, '2' + i) }
        }
    }

    fun encode(name: String): String =
        TextNormalizer.normalize(name).mapNotNull { ch -> if (ch.isDigit()) ch else map[ch] }.joinToString("")
}
