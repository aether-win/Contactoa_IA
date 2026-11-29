package app.vinculo.feature.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.model.ContactSearch
import app.vinculo.core.model.ContactSummary
import kotlinx.coroutines.flow.MutableStateFlow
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

class ContactsViewModel(repository: ContactsRepository) : ViewModel() {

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
}
