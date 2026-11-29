package app.vinculo

import android.content.Context
import app.vinculo.core.data.AndroidContactsRepository
import app.vinculo.core.data.ContactsRepository
import app.vinculo.core.data.PhotoLoader
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.messaging.Messaging

/** Contenedor de dependencias manual (ADR-0003): cada objeto se crea una sola vez. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val contactsRepository: ContactsRepository by lazy { AndroidContactsRepository(appContext.contentResolver) }
    val photoLoader: PhotoLoader by lazy { PhotoLoader(appContext.contentResolver) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }

    /** Mensajería: comparte instancias con los receptores del sistema (ver Messaging.get). */
    val messaging: Messaging by lazy { Messaging.get(appContext) }
}
