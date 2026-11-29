package app.vinculo.feature.messaging.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.messaging.MessagingRepository
import app.vinculo.core.messaging.backup.MessageBackup
import app.vinculo.core.messaging.local.QuickReply
import app.vinculo.core.model.BackupCrypto
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SettingsEvent {
    data class Exported(val count: Int, val omittedAttachments: Int = 0) : SettingsEvent
    data class Restored(val count: Int) : SettingsEvent
    data object WrongPassword : SettingsEvent
    data class Failed(val reason: String) : SettingsEvent
}

class MessagingSettingsViewModel(
    private val settings: SettingsRepository,
    private val messaging: MessagingRepository,
    private val backup: MessageBackup,
    private val resolver: android.content.ContentResolver,
) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val quickReplies: StateFlow<List<QuickReply>> = messaging.observeQuickReplies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _blocked = MutableStateFlow<List<String>>(emptyList())
    val blocked: StateFlow<List<String>> = _blocked.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<SettingsEvent> = _events

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init { refreshBlocked() }

    private fun refreshBlocked() = viewModelScope.launch { _blocked.value = messaging.blockedNumbers() }

    fun setDeliveryReports(v: Boolean) = viewModelScope.launch { settings.setDeliveryReports(v) }
    fun setPreview(v: Boolean) = viewModelScope.launch { settings.setNotificationPreview(v) }
    fun setLock(v: Boolean) = viewModelScope.launch { settings.setLockMessaging(v) }
    fun setMyNumber(v: String) = viewModelScope.launch { settings.setMyNumber(v) }
    fun setOtpDetection(v: Boolean) = viewModelScope.launch { settings.setOtpDetection(v) }
    fun setOtpOtherApps(v: Boolean) = viewModelScope.launch { settings.setOtpOtherApps(v) }

    private val _detectedNumber = MutableSharedFlow<String?>(extraBufferCapacity = 1)
    /** Resultado de «Leer de la SIM»: el número, o null si la SIM no lo tiene guardado. */
    val detectedNumber: SharedFlow<String?> = _detectedNumber

    fun detectOwnNumber() = viewModelScope.launch { _detectedNumber.emit(messaging.ownNumbers().firstOrNull()) }

    fun addQuickReply(text: String) = viewModelScope.launch { if (text.isNotBlank()) messaging.addQuickReply(text) }
    fun deleteQuickReply(item: QuickReply) = viewModelScope.launch { messaging.deleteQuickReply(item.id) }

    fun block(number: String) = viewModelScope.launch {
        if (number.isNotBlank()) messaging.block(number.trim())
        refreshBlocked()
    }

    fun unblock(number: String) = viewModelScope.launch {
        messaging.unblock(number)
        refreshBlocked()
    }

    fun export(target: Uri, password: CharArray) = launchTask {
        _busy.value = true
        try {
            val result = resolver.openOutputStream(target)?.use { backup.export(it, password) }
            _events.emit(SettingsEvent.Exported(result?.messages ?: 0, result?.omittedAttachments ?: 0))
        } catch (e: Exception) {
            _events.emit(SettingsEvent.Failed(e.message ?: e.javaClass.simpleName))
        } finally {
            password.fill(' ')
            _busy.value = false
        }
    }

    fun restore(source: Uri, password: CharArray) = launchTask {
        _busy.value = true
        try {
            val count = resolver.openInputStream(source)?.use { backup.restore(it, password) } ?: 0
            _events.emit(SettingsEvent.Restored(count))
        } catch (_: BackupCrypto.WrongPasswordException) {
            _events.emit(SettingsEvent.WrongPassword)
        } catch (e: Exception) {
            _events.emit(SettingsEvent.Failed(e.message ?: e.javaClass.simpleName))
        } finally {
            password.fill(' ')
            _busy.value = false
        }
    }

    private fun launchTask(block: suspend () -> Unit) = viewModelScope.launch { block() }
}
