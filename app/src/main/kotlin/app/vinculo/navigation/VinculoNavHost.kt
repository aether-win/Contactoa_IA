package app.vinculo.navigation

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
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
import app.vinculo.BuildConfigInfo
import app.vinculo.R
import app.vinculo.core.data.AppSettings
import app.vinculo.feature.contacts.ContactPickerScreen
import app.vinculo.feature.contacts.ContactsRoute
import app.vinculo.feature.contacts.ContactsViewModel
import app.vinculo.feature.detail.DetailRoute
import app.vinculo.feature.detail.DetailViewModel
import app.vinculo.feature.editor.EditorRoute
import app.vinculo.feature.editor.EditorViewModel
import app.vinculo.feature.editor.Prefill
import app.vinculo.feature.groups.GroupDetailRoute
import app.vinculo.feature.groups.GroupDetailViewModel
import app.vinculo.feature.groups.GroupsRoute
import app.vinculo.feature.groups.GroupsViewModel
import app.vinculo.feature.messaging.MessagingGate
import app.vinculo.feature.messaging.chat.ChatEntry
import app.vinculo.feature.messaging.chat.ChatRoute
import app.vinculo.feature.messaging.chat.ChatViewModel
import app.vinculo.feature.messaging.conversations.ConversationsRoute
import app.vinculo.feature.messaging.conversations.ConversationsViewModel
import app.vinculo.feature.messaging.media.MediaViewerScreen
import app.vinculo.feature.messaging.newchat.NewChatRoute
import app.vinculo.feature.messaging.newchat.NewChatViewModel
import app.vinculo.feature.messaging.settings.MessagingSettingsRoute
import app.vinculo.feature.messaging.settings.MessagingSettingsViewModel
import app.vinculo.feature.phone.CallLogRepository
import app.vinculo.feature.phone.PhoneRoute
import app.vinculo.feature.phone.PhoneViewModel
import app.vinculo.feature.settings.CallSettingsRoute
import app.vinculo.feature.settings.DuplicatesRoute
import app.vinculo.feature.settings.MyNumbersRoute
import app.vinculo.feature.settings.ServiceCodesRoute
import app.vinculo.feature.settings.ServiceCodesViewModel
import app.vinculo.feature.settings.SoundsViewModel
import app.vinculo.feature.settings.TonePickerRoute
import app.vinculo.core.data.ToneKind
import android.content.Intent
import app.vinculo.feature.settings.SettingsRoute
import app.vinculo.feature.settings.SettingsViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private object Routes {
    const val PHONE = "telefono"
    const val CONTACTS = "contactos"
    const val MESSAGES = "mensajes"
    const val SETTINGS = "ajustes?importar={importar}"
    const val DETAIL = "contacto/{id}"
    const val EDITOR = "editor?id={id}&nombre={nombre}&tel={tel}&correo={correo}"
    const val ADD_TO = "agregar-a?tel={tel}&correo={correo}"
    const val GROUPS = "grupos"
    const val GROUP = "grupo/{id}"
    const val DUPLICATES = "duplicados"
    const val CHAT = "chat/{hilo}?texto={texto}"
    const val NEW_CHAT = "nuevo-mensaje?texto={texto}"
    const val MESSAGING_SETTINGS = "ajustes-mensajes"
    const val CALL_SETTINGS = "ajustes-llamadas"
    const val TONE = "tono/{tipo}"
    const val MY_NUMBERS = "mis-numeros"
    const val SERVICE_CODES = "codigos-operador"
    fun tone(kind: ToneKind) = "tono/" + kind.name
    const val MEDIA = "multimedia?uri={uri}&tipo={tipo}&nombre={nombre}"

    private fun q(name: String, value: String?) = value?.let { "$name=" + Uri.encode(it) }

    fun settings(importUri: String? = null) = "ajustes" + (importUri?.let { "?importar=" + Uri.encode(it) } ?: "")
    fun detail(id: Long) = "contacto/$id"
    private fun withQuery(base: String, params: List<String?>) =
        params.filterNotNull().let { if (it.isEmpty()) base else base + "?" + it.joinToString("&") }

    fun editor(id: Long? = null, name: String? = null, phone: String? = null, email: String? = null) =
        withQuery("editor", listOf(id?.let { "id=$it" }, q("nombre", name), q("tel", phone), q("correo", email)))
    fun addTo(phone: String?, email: String?) = withQuery("agregar-a", listOf(q("tel", phone), q("correo", email)))
    fun group(id: Long) = "grupo/$id"
    fun chat(threadId: Long, text: String? = null) = "chat/$threadId" + (q("texto", text)?.let { "?$it" } ?: "")
    fun newChat(text: String? = null) = "nuevo-mensaje" + (q("texto", text)?.let { "?$it" } ?: "")
    fun media(uri: String, type: String, name: String?) =
        withQuery("multimedia", listOf(q("uri", uri), q("tipo", type), q("nombre", name)))

    val topLevel = setOf(PHONE, CONTACTS, MESSAGES, SETTINGS)
}

private data class Tab(val route: String, val target: String, val icon: ImageVector, val label: Int)

private val tabs = listOf(
    Tab(Routes.PHONE, Routes.PHONE, Icons.Rounded.Dialpad, R.string.nav_phone),
    Tab(Routes.CONTACTS, Routes.CONTACTS, Icons.Rounded.People, R.string.nav_contacts),
    Tab(Routes.MESSAGES, Routes.MESSAGES, Icons.Rounded.Forum, R.string.nav_messages),
    Tab(Routes.SETTINGS, Routes.settings(), Icons.Rounded.Settings, R.string.nav_settings),
)

private fun NavBackStackEntry.long(name: String): Long? =
    arguments?.let { if (it.containsKey(name)) it.getLong(name).takeIf { v -> v >= 0 } else null }

private fun NavBackStackEntry.string(name: String): String? = arguments?.getString(name)

private val optionalString = { name: String ->
    navArgument(name) { type = NavType.StringType; nullable = true; defaultValue = null }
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
    // Número pedido por otra app (DIAL / tel:) pendiente de escribir en el marcador.
    var dialRequest by remember { mutableStateOf<String?>(null) }
    val messaging = container.messaging.repository

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val unread by remember(messaging) {
        messaging.observeConversations().map { list -> list.filterNot { it.isArchived }.sumOf { it.unreadCount } }
    }.collectAsStateWithLifecycle(initialValue = 0)

    // Abre un chat (por número) desde cualquier parte: perfil, teléfono, enlaces sms:, grupos…
    fun openChatWith(addresses: Collection<String>, text: String? = null) = scope.launch {
        val set = addresses.filter(String::isNotBlank).toSet()
        if (set.isEmpty()) return@launch
        val thread = if (set.size == 1) messaging.threadIdFor(set.first()) else messaging.threadIdFor(set)
        nav.navigate(Routes.chat(thread, text))
    }

    LaunchedEffect(request) {
        when (request) {
            is ExternalRequest.OpenThread -> nav.navigate(Routes.chat(request.threadId))
            is ExternalRequest.Compose -> openChatWith(listOf(request.address), request.text)
            is ExternalRequest.Share -> nav.navigate(Routes.newChat(request.text))
            is ExternalRequest.ViewContact -> container.contactsRepository.resolveContactId(request.uri)?.let { nav.navigate(Routes.detail(it)) }
            is ExternalRequest.EditContact -> container.contactsRepository.resolveContactId(request.uri)?.let { nav.navigate(Routes.editor(id = it)) }
            is ExternalRequest.InsertContact -> nav.navigate(Routes.editor(name = request.name, phone = request.phone, email = request.email))
            is ExternalRequest.InsertOrEdit -> nav.navigate(Routes.addTo(request.phone, request.email))
            is ExternalRequest.ImportVcard -> nav.navigate(Routes.settings(request.uri.toString()))
            is ExternalRequest.Dial -> {
                dialRequest = request.number.orEmpty()
                nav.switchTo(Routes.PHONE)
            }
            null -> return@LaunchedEffect
        }
        onRequestHandled()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (currentRoute != null && currentRoute in Routes.topLevel) {
                // Barra inferior de Nexora: sin «píldora»; la pestaña elegida se resalta con
                // color y un leve aumento del icono.
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        val scale by animateFloatAsState(if (selected) 1.12f else 1f, label = "icono-pestaña")
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTo(tab.target) },
                            icon = {
                                Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                                    if (tab.route == Routes.MESSAGES && unread > 0) {
                                        BadgedBox(badge = { Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                                            Icon(tab.icon, contentDescription = null)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = null)
                                    }
                                }
                            },
                            label = {
                                Text(
                                    stringResource(tab.label),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = Color.Transparent,
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.PHONE, // Teléfono es la pantalla inicial
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // Transiciones suaves: entrada con leve escala y desvanecido; salida rápida.
            enterTransition = { fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.96f) },
            exitTransition = { fadeOut(tween(160)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f) },
        ) {
            // ------------------------------------------------------------ Teléfono
            composable(Routes.PHONE) {
                val vm: PhoneViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        PhoneViewModel(
                            container.contactsRepository,
                            CallLogRepository(context.contentResolver, container.messaging.lookup),
                            container.settingsRepository,
                            sims = app.vinculo.core.data.SimCards.observe(context),
                            codes = app.vinculo.core.data.ServiceCodeStore.get(context).codes,
                        )
                    }
                })
                PhoneRoute(
                    vm,
                    onOpenContact = { nav.navigate(Routes.detail(it)) },
                    onMessage = { openChatWith(listOf(it)) },
                    dialRequest = dialRequest,
                    onDialRequestHandled = { dialRequest = null },
                    onManageCodes = { nav.navigate(Routes.SERVICE_CODES) },
                    onSaveSimNumber = { slot, number -> scope.launch { container.settingsRepository.setSimNumber(slot, number, app.vinculo.core.model.NumberOrigin.Operator) } },
                )
            }

            // ------------------------------------------------------------ Contactos
            composable(Routes.CONTACTS) {
                val vm: ContactsViewModel = viewModel(factory = viewModelFactory { initializer { ContactsViewModel(container.contactsRepository) } })
                ContactsRoute(
                    viewModel = vm,
                    onOpenContact = { nav.navigate(Routes.detail(it)) },
                    onCreateContact = { nav.navigate(Routes.editor()) },
                    onOpenAppearance = { showAppearance = true },
                    onOpenGroups = { nav.navigate(Routes.GROUPS) },
                )
            }
            composable(Routes.DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.long("id") ?: return@composable
                val vm: DetailViewModel = viewModel(factory = viewModelFactory { initializer { DetailViewModel(container.contactsRepository, id) } })
                DetailRoute(
                    viewModel = vm,
                    onBack = { nav.popBackStack() },
                    onMessage = { openChatWith(listOf(it)) },
                    onEdit = { nav.navigate(Routes.editor(id = it)) },
                )
            }
            composable(
                Routes.EDITOR,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                    optionalString("nombre"), optionalString("tel"), optionalString("correo"),
                ),
            ) { entry ->
                val id = entry.long("id")
                val prefill = Prefill(entry.string("nombre"), entry.string("tel"), entry.string("correo"))
                val vm: EditorViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        EditorViewModel(container.contactsRepository, context.contentResolver, id, prefill) { number ->
                            app.vinculo.core.data.PhoneLookup.get(context).find(number)?.let { it.contactId to it.name }
                        }
                    }
                })
                EditorRoute(
                    viewModel = vm,
                    onClose = { if (!nav.popBackStack()) nav.switchTo(Routes.CONTACTS) },
                    onSaved = { saved ->
                        nav.navigate(Routes.detail(saved)) {
                            popUpTo(Routes.EDITOR) { inclusive = true }
                            if (id != null) popUpTo(Routes.DETAIL) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.ADD_TO, arguments = listOf(optionalString("tel"), optionalString("correo"))) { entry ->
                val phone = entry.string("tel")
                val email = entry.string("correo")
                val vm: ContactsViewModel = viewModel(factory = viewModelFactory { initializer { ContactsViewModel(container.contactsRepository) } })
                ContactPickerScreen(
                    viewModel = vm,
                    title = stringResource(R.string.pick_add_to),
                    onPick = { c -> nav.navigate(Routes.editor(id = c.id, phone = phone, email = email)) { popUpTo(Routes.ADD_TO) { inclusive = true } } },
                    onClose = { if (!nav.popBackStack()) nav.switchTo(Routes.CONTACTS) },
                    onCreateNew = { nav.navigate(Routes.editor(phone = phone, email = email)) { popUpTo(Routes.ADD_TO) { inclusive = true } } },
                )
            }
            composable(Routes.GROUPS) {
                val vm: GroupsViewModel = viewModel(factory = viewModelFactory {
                    initializer { GroupsViewModel(container.groupsRepository, container.contactsRepository) }
                })
                GroupsRoute(vm, onBack = { nav.popBackStack() }, onOpenGroup = { nav.navigate(Routes.group(it)) })
            }
            composable(Routes.GROUP, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.long("id") ?: return@composable
                val vm: GroupDetailViewModel = viewModel(factory = viewModelFactory {
                    initializer { GroupDetailViewModel(container.groupsRepository, container.contactsRepository, id) }
                })
                GroupDetailRoute(
                    viewModel = vm,
                    onBack = { nav.popBackStack() },
                    onOpenContact = { nav.navigate(Routes.detail(it)) },
                    onMessageAll = { openChatWith(it) },
                )
            }

            // ------------------------------------------------------------ Mensajes
            composable(Routes.MESSAGES) {
                MessagingGate {
                    val vm: ConversationsViewModel = viewModel(factory = viewModelFactory { initializer { ConversationsViewModel(messaging) } })
                    ConversationsRoute(
                        viewModel = vm,
                        onOpenThread = { nav.navigate(Routes.chat(it)) },
                        onNewMessage = { nav.navigate(Routes.newChat()) },
                        onOpenSettings = { nav.navigate(Routes.MESSAGING_SETTINGS) },
                    )
                }
            }
            composable(
                Routes.CHAT,
                arguments = listOf(navArgument("hilo") { type = NavType.LongType }, optionalString("texto")),
            ) { entry ->
                val threadId = entry.long("hilo") ?: return@composable
                val text = entry.string("texto")
                MessagingGate {
                    ChatEntry(messaging, threadId) {
                        val vm: ChatViewModel = viewModel(factory = viewModelFactory { initializer { ChatViewModel(messaging, threadId, text) } })
                        ChatRoute(
                            viewModel = vm,
                            onBack = { if (!nav.popBackStack()) nav.switchTo(Routes.MESSAGES) },
                            onOpenContact = { nav.navigate(Routes.detail(it)) },
                            onOpenMedia = { part -> nav.navigate(Routes.media(part.uri, part.contentType, part.name)) },
                        )
                    }
                }
            }
            composable(Routes.NEW_CHAT, arguments = listOf(optionalString("texto"))) { entry ->
                val text = entry.string("texto")
                MessagingGate {
                    val vm: NewChatViewModel = viewModel(factory = viewModelFactory {
                        initializer { NewChatViewModel(container.contactsRepository, messaging) }
                    })
                    NewChatRoute(
                        viewModel = vm,
                        onBack = { nav.popBackStack() },
                        onOpenThread = { thread -> nav.navigate(Routes.chat(thread, text)) { popUpTo(Routes.NEW_CHAT) { inclusive = true } } },
                    )
                }
            }
            composable(Routes.MEDIA, arguments = listOf(optionalString("uri"), optionalString("tipo"), optionalString("nombre"))) { entry ->
                val uri = entry.string("uri") ?: return@composable
                MediaViewerScreen(uri, entry.string("tipo") ?: "application/octet-stream", entry.string("nombre"), onBack = { nav.popBackStack() })
            }
            composable(Routes.MESSAGING_SETTINGS) {
                val vm: MessagingSettingsViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        MessagingSettingsViewModel(container.settingsRepository, messaging, container.messaging.backup, context.contentResolver)
                    }
                })
                MessagingSettingsRoute(
                    vm,
                    onBack = { nav.popBackStack() },
                    onOpenTone = { nav.navigate(Routes.tone(ToneKind.Message)) },
                    onOpenOtpAccess = {
                        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    },
                )
            }
            composable(Routes.CALL_SETTINGS) {
                val vm: SoundsViewModel = viewModel(factory = viewModelFactory { initializer { SoundsViewModel(container.settingsRepository, container.tones) } })
                CallSettingsRoute(
                    vm,
                    onBack = { nav.popBackStack() },
                    onOpenTone = { nav.navigate(Routes.tone(it)) },
                    onOpenMyNumbers = { nav.navigate(Routes.MY_NUMBERS) },
                    onOpenServiceCodes = { nav.navigate(Routes.SERVICE_CODES) },
                )
            }
            composable(Routes.TONE, arguments = listOf(navArgument("tipo") { type = NavType.StringType })) { entry ->
                val kind = entry.string("tipo")?.let { runCatching { ToneKind.valueOf(it) }.getOrNull() } ?: ToneKind.Call
                val vm: SoundsViewModel = viewModel(factory = viewModelFactory { initializer { SoundsViewModel(container.settingsRepository, container.tones) } })
                TonePickerRoute(vm, kind, onBack = { nav.popBackStack() })
            }
            composable(Routes.MY_NUMBERS) {
                val vm: SoundsViewModel = viewModel(factory = viewModelFactory { initializer { SoundsViewModel(container.settingsRepository, container.tones) } })
                MyNumbersRoute(vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.SERVICE_CODES) {
                val vm: ServiceCodesViewModel = viewModel(factory = viewModelFactory {
                    initializer { ServiceCodesViewModel(app.vinculo.core.data.ServiceCodeStore.get(context), container.settingsRepository, app.vinculo.core.data.SimCards.observe(context)) }
                })
                ServiceCodesRoute(vm, onBack = { nav.popBackStack() })
            }

            // ------------------------------------------------------------ Ajustes
            composable(Routes.SETTINGS, arguments = listOf(optionalString("importar"))) { entry ->
                val vm: SettingsViewModel = viewModel(factory = viewModelFactory {
                    initializer { SettingsViewModel(container.settingsRepository, container.contactsRepository, context.contentResolver) }
                })
                SettingsRoute(
                    viewModel = vm,
                    versionName = BuildConfigInfo.versionName(context),
                    onOpenMessagingSettings = { nav.navigate(Routes.MESSAGING_SETTINGS) },
                    onOpenGroups = { nav.navigate(Routes.GROUPS) },
                    onOpenDuplicates = { nav.navigate(Routes.DUPLICATES) },
                    onOpenCallSettings = { nav.navigate(Routes.CALL_SETTINGS) },
                    onOpenMessageTone = { nav.navigate(Routes.tone(ToneKind.Message)) },
                    onOpenMyNumbers = { nav.navigate(Routes.MY_NUMBERS) },
                    onOpenServiceCodes = { nav.navigate(Routes.SERVICE_CODES) },
                    importUri = entry.string("importar")?.let(Uri::parse),
                )
            }
            composable(Routes.DUPLICATES) {
                val vm: SettingsViewModel = viewModel(factory = viewModelFactory {
                    initializer { SettingsViewModel(container.settingsRepository, container.contactsRepository, context.contentResolver) }
                })
                DuplicatesRoute(vm, onBack = { nav.popBackStack() })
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
