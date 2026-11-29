package app.vinculo.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.People
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.vinculo.AppContainer
import app.vinculo.AppearanceDialog
import app.vinculo.R
import app.vinculo.core.data.AppSettings
import app.vinculo.feature.contacts.ContactsRoute
import app.vinculo.feature.contacts.ContactsViewModel
import app.vinculo.feature.detail.DetailRoute
import app.vinculo.feature.detail.DetailViewModel
import app.vinculo.feature.messaging.MessagingGate
import app.vinculo.feature.messaging.chat.ChatRoute
import app.vinculo.feature.messaging.chat.ChatViewModel
import app.vinculo.feature.messaging.conversations.ConversationsRoute
import app.vinculo.feature.messaging.conversations.ConversationsViewModel
import app.vinculo.feature.messaging.newchat.NewChatRoute
import app.vinculo.feature.messaging.newchat.NewChatViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private object Routes {
    const val CONTACTS = "contactos"
    const val MESSAGES = "mensajes"
    const val DETAIL = "contacto/{id}"
    const val CHAT = "chat/{hilo}?texto={texto}"
    const val NEW_CHAT = "nuevo-mensaje?texto={texto}"

    fun detail(id: Long) = "contacto/$id"
    fun chat(threadId: Long, text: String? = null) =
        "chat/$threadId" + (text?.let { "?texto=" + Uri.encode(it) } ?: "")
    fun newChat(text: String? = null) = "nuevo-mensaje" + (text?.let { "?texto=" + Uri.encode(it) } ?: "")

    val topLevel = setOf(CONTACTS, MESSAGES)
}

@Composable
fun VinculoNavHost(
    container: AppContainer,
    settings: AppSettings,
    request: ExternalRequest?,
    onRequestHandled: () -> Unit,
) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    val messaging = container.messaging.repository

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val unread by remember(messaging) {
        messaging.observeConversations().map { list -> list.filterNot { it.isArchived }.sumOf { it.unreadCount } }
    }.collectAsStateWithLifecycle(initialValue = 0)

    // Abre un chat (por número) desde cualquier parte: perfil de contacto, enlaces sms:, etc.
    fun openChatWith(address: String, text: String? = null) = scope.launch {
        nav.navigate(Routes.chat(messaging.threadIdFor(address), text))
    }

    LaunchedEffect(request) {
        when (request) {
            is ExternalRequest.OpenThread -> nav.navigate(Routes.chat(request.threadId))
            is ExternalRequest.Compose -> openChatWith(request.address, request.text)
            is ExternalRequest.Share -> nav.navigate(Routes.newChat(request.text))
            null -> return@LaunchedEffect
        }
        onRequestHandled()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (currentRoute != null && currentRoute in Routes.topLevel) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.CONTACTS,
                        onClick = { nav.switchTo(Routes.CONTACTS) },
                        icon = { Icon(Icons.Rounded.People, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_contacts)) },
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.MESSAGES,
                        onClick = { nav.switchTo(Routes.MESSAGES) },
                        icon = {
                            BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                                Icon(Icons.Rounded.Forum, contentDescription = null)
                            }
                        },
                        label = { Text(stringResource(R.string.nav_messages)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.CONTACTS,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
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
                        // Provisional hasta el editor propio: se usa el editor del sistema.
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
                DetailRoute(viewModel = vm, onBack = { nav.popBackStack() }, onMessage = { openChatWith(it) })
            }

            composable(Routes.MESSAGES) {
                MessagingGate {
                    val vm: ConversationsViewModel = viewModel(
                        factory = viewModelFactory { initializer { ConversationsViewModel(messaging) } },
                    )
                    ConversationsRoute(
                        viewModel = vm,
                        onOpenThread = { nav.navigate(Routes.chat(it)) },
                        onNewMessage = { nav.navigate(Routes.newChat()) },
                    )
                }
            }
            composable(
                Routes.CHAT,
                arguments = listOf(
                    navArgument("hilo") { type = NavType.LongType },
                    navArgument("texto") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val threadId = entry.arguments?.getLong("hilo") ?: return@composable
                val text = entry.arguments?.getString("texto")
                MessagingGate {
                    val vm: ChatViewModel = viewModel(
                        factory = viewModelFactory { initializer { ChatViewModel(messaging, threadId, text) } },
                    )
                    ChatRoute(
                        viewModel = vm,
                        onBack = { if (!nav.popBackStack()) nav.switchTo(Routes.MESSAGES) },
                        onOpenContact = { nav.navigate(Routes.detail(it)) },
                    )
                }
            }
            composable(
                Routes.NEW_CHAT,
                arguments = listOf(navArgument("texto") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                val text = entry.arguments?.getString("texto")
                MessagingGate {
                    val vm: NewChatViewModel = viewModel(
                        factory = viewModelFactory { initializer { NewChatViewModel(container.contactsRepository, messaging) } },
                    )
                    NewChatRoute(
                        viewModel = vm,
                        onBack = { nav.popBackStack() },
                        onOpenThread = { thread ->
                            nav.navigate(Routes.chat(thread, text)) {
                                popUpTo(Routes.NEW_CHAT) { inclusive = true }
                            }
                        },
                    )
                }
            }
        }
    }

    if (showAppearance) {
        val repo = container.settingsRepository
        AppearanceDialog(
            settings = settings,
            onThemeMode = { scope.launch { repo.setThemeMode(it) } },
            onPalette = { scope.launch { repo.setPalette(it) } },
            onDynamicColor = { scope.launch { repo.setDynamicColor(it) } },
            onAmoled = { scope.launch { repo.setAmoled(it) } },
            onDismiss = { showAppearance = false },
        )
    }
}

/** Cambia de pestaña principal conservando el estado de cada una. */
private fun NavHostController.switchTo(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
