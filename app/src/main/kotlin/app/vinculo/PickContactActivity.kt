package app.vinculo

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.ThemeMode
import app.vinculo.core.designsystem.component.LocalPhotoProvider
import app.vinculo.core.designsystem.component.PhotoProvider
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.feature.contacts.ContactPickerScreen
import app.vinculo.feature.contacts.ContactsViewModel
import kotlinx.coroutines.launch

/**
 * Atiende ACTION_PICK de otras apps: devuelve la URI del contacto, del teléfono o del correo elegido,
 * con permiso de lectura puntual para esa URI.
 */
class PickContactActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as VinculoApp).container
        val type = intent.type.orEmpty()
        val wantsPhone = type.contains("phone")
        val wantsEmail = type.contains("email")

        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val dark = when (settings.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            val photos = remember { PhotoProvider { uri, size -> container.photoLoader.load(uri, size)?.asImageBitmap() } }
            val scope = rememberCoroutineScope()
            VinculoTheme(darkTheme = dark, palette = settings.palette.toDesign(), dynamicColor = settings.dynamicColor, amoled = settings.amoled) {
                CompositionLocalProvider(LocalPhotoProvider provides photos) {
                    PermissionGate {
                        val vm: ContactsViewModel = viewModel(factory = viewModelFactory { initializer { ContactsViewModel(container.contactsRepository) } })
                        ContactPickerScreen(
                            viewModel = vm,
                            title = stringResource(R.string.pick_title),
                            onlyWithPhone = wantsPhone,
                            onClose = { setResult(Activity.RESULT_CANCELED); finish() },
                            onPick = { contact ->
                                scope.launch {
                                    val uri: String? = when {
                                        wantsPhone -> container.contactsRepository.dataUriFor(
                                            contact.id, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                                        )
                                        wantsEmail -> container.contactsRepository.dataUriFor(
                                            contact.id, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                                        )
                                        else -> ContactsContract.Contacts.getLookupUri(contact.id, contact.lookupKey)?.toString()
                                    }
                                    if (uri == null) {
                                        setResult(Activity.RESULT_CANCELED)
                                    } else {
                                        setResult(
                                            Activity.RESULT_OK,
                                            Intent().setData(Uri.parse(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                        )
                                    }
                                    finish()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
