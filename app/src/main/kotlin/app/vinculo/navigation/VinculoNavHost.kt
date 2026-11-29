package app.vinculo.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.vinculo.AppContainer
import app.vinculo.AppearanceDialog
import app.vinculo.core.data.AppSettings
import app.vinculo.feature.contacts.ContactsRoute
import app.vinculo.feature.contacts.ContactsViewModel
import app.vinculo.feature.detail.DetailRoute
import app.vinculo.feature.detail.DetailViewModel
import kotlinx.coroutines.launch

private object Routes {
    const val CONTACTS = "contactos"
    const val DETAIL = "contacto/{id}"
    fun detail(id: Long) = "contacto/$id"
}

@Composable
fun VinculoNavHost(container: AppContainer, settings: AppSettings) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAppearance by rememberSaveable { mutableStateOf(false) }

    NavHost(
        navController = nav,
        startDestination = Routes.CONTACTS,
        enterTransition = { fadeIn() + slideInHorizontally { it / 6 } },
        exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() },
        popExitTransition = { fadeOut() + slideOutHorizontally { it / 6 } },
    ) {
        composable(Routes.CONTACTS) {
            val vm: ContactsViewModel = viewModel(
                factory = viewModelFactory { initializer { ContactsViewModel(container.contactsRepository) } },
            )
            ContactsRoute(
                viewModel = vm,
                onOpenContact = { nav.navigate(Routes.detail(it)) },
                onCreateContact = {
                    // Provisional hasta la etapa 5 (editor propio): se usa el editor del sistema.
                    try {
                        context.startActivity(Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI))
                    } catch (_: ActivityNotFoundException) { /* sin editor en el sistema */ }
                },
                onOpenAppearance = { showAppearance = true },
            )
        }
        composable(
            Routes.DETAIL,
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            val vm: DetailViewModel = viewModel(
                factory = viewModelFactory { initializer { DetailViewModel(container.contactsRepository, id) } },
            )
            DetailRoute(viewModel = vm, onBack = { nav.popBackStack() })
        }
    }

    if (showAppearance) {
        val repo = container.settingsRepository
        AppearanceDialog(
            settings = settings,
            onThemeMode = { scope.launch { repo.setThemeMode(it) } },
            onPalette = { scope.launch { repo.setPalette(it) } },
            onDynamicColor = { scope.launch { repo.setDynamicColor(it) } },
            onDismiss = { showAppearance = false },
        )
    }
}
