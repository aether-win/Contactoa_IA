package app.vinculo.feature.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.data.GroupsRepository
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactGroup
import app.vinculo.core.model.ContactSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GroupsViewModel(
    private val groups: GroupsRepository,
    private val contacts: ContactsRepository,
) : ViewModel() {

    val state: StateFlow<List<ContactGroup>?> = groups.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun create(title: String) = viewModelScope.launch {
        // El grupo se crea en la cuenta sugerida (Google si existe) para que se sincronice.
        val account = contacts.writableAccounts().firstOrNull() ?: AccountRef.Local
        groups.create(title, account)
    }

    fun rename(group: ContactGroup, title: String) = viewModelScope.launch { groups.rename(group.id, title) }
    fun delete(group: ContactGroup) = viewModelScope.launch { groups.delete(group.id) }
}

data class GroupDetailState(
    val group: ContactGroup? = null,
    val members: List<ContactSummary> = emptyList(),
    val allContacts: List<ContactSummary> = emptyList(),
)

class GroupDetailViewModel(
    private val groups: GroupsRepository,
    private val contacts: ContactsRepository,
    private val groupId: Long,
) : ViewModel() {

    val state: StateFlow<GroupDetailState> = combine(
        groups.observeGroups().map { list -> list.firstOrNull { it.id == groupId } },
        groups.observeMemberIds(groupId),
        contacts.observeContacts(),
    ) { group, ids, all ->
        GroupDetailState(group = group, members = all.filter { it.id in ids }, allContacts = all)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupDetailState())

    fun add(ids: Collection<Long>) = viewModelScope.launch {
        state.value.group?.let { groups.addMembers(it, ids) }
    }

    /** Correos de todos los miembros (para escribirles a la vez). */
    suspend fun memberEmails(): List<String> {
        val ids = state.value.members.map { it.id }
        if (ids.isEmpty()) return emptyList() // una lista vacía exportaría toda la agenda
        return contacts.exportDrafts(ids).flatMap { d -> d.emails.map { it.value } }.distinct()
    }

    fun remove(id: Long) = viewModelScope.launch { groups.removeMembers(groupId, listOf(id)) }

    fun rename(title: String) = viewModelScope.launch { groups.rename(groupId, title) }
    fun delete() = viewModelScope.launch { groups.delete(groupId) }
}
