package app.vinculo.feature.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.data.Palette
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.data.ThemeMode
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DuplicateFinder
import app.vinculo.core.vcard.VCardParser
import app.vinculo.core.vcard.VCardWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SettingsMessage {
    data class Imported(val count: Int) : SettingsMessage
    data class Exported(val count: Int) : SettingsMessage
    data object EmptyFile : SettingsMessage
    data object Merged : SettingsMessage
    data class Failed(val reason: String) : SettingsMessage
}

/** Importación pendiente de elegir cuenta. */
data class PendingImport(val drafts: List<ContactDraft>, val accounts: List<AccountRef>)

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val contacts: ContactsRepository,
    private val resolver: ContentResolver,
) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _pendingImport = MutableStateFlow<PendingImport?>(null)
    val pendingImport: StateFlow<PendingImport?> = _pendingImport.asStateFlow()

    /** Progreso de importación (null = no se está importando). */
    private val _progress = MutableStateFlow<Int?>(null)
    val progress: StateFlow<Int?> = _progress.asStateFlow()

    private val _messages = MutableSharedFlow<SettingsMessage>(extraBufferCapacity = 2)
    val messages: SharedFlow<SettingsMessage> = _messages

    private val _duplicates = MutableStateFlow<List<List<DuplicateFinder.Candidate>>?>(null)
    val duplicates: StateFlow<List<List<DuplicateFinder.Candidate>>?> = _duplicates.asStateFlow()

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }
    fun setPalette(p: Palette) = viewModelScope.launch { settings.setPalette(p); settings.setDynamicColor(false) }
    fun setDynamic(v: Boolean) = viewModelScope.launch { settings.setDynamicColor(v) }
    fun setAmoled(v: Boolean) = viewModelScope.launch { settings.setAmoled(v) }
    fun setDirectCall(v: Boolean) = viewModelScope.launch { settings.setDirectCall(v) }

    /** Lee un .vcf y pide elegir cuenta. */
    fun readImport(uri: Uri) = viewModelScope.launch {
        runCatching {
            val text = withContext(Dispatchers.IO) { resolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.orEmpty()
            withContext(Dispatchers.Default) { VCardParser.parse(text) }
        }.onSuccess { drafts ->
            if (drafts.isEmpty()) _messages.tryEmit(SettingsMessage.EmptyFile)
            else _pendingImport.value = PendingImport(drafts, contacts.writableAccounts())
        }.onFailure { _messages.tryEmit(SettingsMessage.Failed(it.message ?: it.javaClass.simpleName)) }
    }

    fun cancelImport() { _pendingImport.value = null }

    fun confirmImport(account: AccountRef) {
        val pending = _pendingImport.value ?: return
        _pendingImport.value = null
        _progress.value = 0
        viewModelScope.launch {
            val count = contacts.import(pending.drafts, account) { _progress.value = it }
            _progress.value = null
            _messages.tryEmit(SettingsMessage.Imported(count))
        }
    }

    fun export(target: Uri) = viewModelScope.launch {
        runCatching {
            val drafts = contacts.exportDrafts(null)
            withContext(Dispatchers.IO) {
                resolver.openOutputStream(target)?.bufferedWriter()?.use { VCardWriter.write(drafts, it) }
            }
            drafts.size
        }.onSuccess { _messages.tryEmit(SettingsMessage.Exported(it)) }
            .onFailure { _messages.tryEmit(SettingsMessage.Failed(it.message ?: it.javaClass.simpleName)) }
    }

    fun findDuplicates() = viewModelScope.launch {
        _duplicates.value = null
        val candidates = contacts.duplicateCandidates()
        _duplicates.value = withContext(Dispatchers.Default) { DuplicateFinder.find(candidates) }
    }

    fun merge(group: List<DuplicateFinder.Candidate>) = viewModelScope.launch {
        runCatching { contacts.merge(group.map { it.id }) }
            .onSuccess { _messages.tryEmit(SettingsMessage.Merged); findDuplicates() }
            .onFailure { _messages.tryEmit(SettingsMessage.Failed(it.message ?: it.javaClass.simpleName)) }
    }
}
