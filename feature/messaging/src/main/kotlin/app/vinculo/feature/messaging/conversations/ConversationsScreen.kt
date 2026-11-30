package app.vinculo.feature.messaging.conversations

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.vinculo.core.designsystem.component.NexoraGroupDivider
import app.vinculo.core.designsystem.component.NexoraGroupHeader
import app.vinculo.core.designsystem.component.NexoraScreen
import app.vinculo.core.designsystem.component.nexoraGroupItem
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.messaging.Messaging
import kotlinx.coroutines.launch
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.designsystem.component.VinculoSearchField
import app.vinculo.core.messaging.model.Conversation
import app.vinculo.core.messaging.model.MessageHit
import app.vinculo.feature.messaging.R
import app.vinculo.core.messaging.role.SmsRole
import app.vinculo.core.messaging.MarkAllReadResult
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.MoreVert
import app.vinculo.feature.messaging.common.formatListDate

@Composable
fun ConversationsRoute(
    viewModel: ConversationsViewModel,
    onOpenThread: (Long) -> Unit,
    onNewMessage: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    BackHandler(enabled = selection.isNotEmpty()) { viewModel.clearSelection() }

    // Aviso para activar las notificaciones: se muestra en contexto, en lugar de pedir el permiso al entrar.
    val messaging = remember { Messaging.get(context) }
    val appSettings by messaging.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    var notificationsOn by remember { mutableStateOf(notificationsEnabled(context)) }
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        notificationsOn = notificationsEnabled(context)
        onPauseOrDispose { }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsOn = notificationsEnabled(context)
    }
    val showNotificationPrompt = !notificationsOn && appSettings?.notificationPromptDismissed == false

    // Sin el rol de SMS no se puede marcar nada: se ofrece pedirlo y, si se concede, se reintenta.
    var askRole by remember { mutableStateOf(false) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (SmsRole.isHeld(context)) viewModel.markAllRead()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is ConversationEvent.AllRead && event.result == MarkAllReadResult.NeedsDefaultSmsApp) {
                askRole = true
                return@collect
            }
            val text = when (event) {
                is ConversationEvent.AllRead -> when (val r = event.result) {
                    is MarkAllReadResult.Done -> context.resources.getQuantityString(R.plurals.m_all_read_done, r.conversations, r.conversations)
                    MarkAllReadResult.NothingUnread -> context.getString(R.string.m_all_read_none)
                    is MarkAllReadResult.Failed -> context.getString(R.string.m_all_read_failed)
                    MarkAllReadResult.NeedsDefaultSmsApp -> ""
                }
                is ConversationEvent.Blocked -> context.getString(R.string.m_blocked_done, event.name)
                ConversationEvent.BlockFailed -> context.getString(R.string.m_block_failed)
                is ConversationEvent.Deleted -> context.getString(R.string.m_deleted_many, event.count)
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
    ConversationsScreen(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onFilterChange = viewModel::onFilterChange,
        onOpenThread = onOpenThread,
        onNewMessage = onNewMessage,
        onTogglePinned = { viewModel.togglePinned(it) },
        onToggleArchived = { viewModel.toggleArchived(it) },
        onMarkRead = { viewModel.markRead(it) },
        onBlock = { viewModel.block(it) },
        onDelete = { viewModel.delete(it) },
        onRetryPending = { viewModel.retryPendingMms() },
        onOpenSettings = onOpenSettings,
        onMarkAllRead = { viewModel.markAllRead() },
        showNotificationPrompt = showNotificationPrompt,
        onEnableNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications) {
                askedNotifications = true
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                // Denegado antes o Android < 13: se activan desde los ajustes del sistema.
                openNotificationSettings(context)
            }
        },
        onDismissNotificationPrompt = { scope.launch { messaging.settings.setNotificationPromptDismissed(true) } },
        selection = selection,
        onToggleSelection = viewModel::toggleSelection,
        onClearSelection = viewModel::clearSelection,
        onSelectAll = viewModel::selectAllVisible,
        onMarkReadSelected = { viewModel.markReadSelected() },
        onPinSelected = { viewModel.pinSelected() },
        onArchiveSelected = { viewModel.archiveSelected() },
        onDeleteSelected = { confirmDeleteSelected = true },
    )

    if (askRole) {
        AlertDialog(
            onDismissRequest = { askRole = false },
            icon = { Icon(Icons.Rounded.MarkChatRead, contentDescription = null) },
            title = { Text(stringResource(R.string.m_all_read_role_title)) },
            text = { Text(stringResource(R.string.m_all_read_role_text)) },
            confirmButton = {
                TextButton(onClick = { askRole = false; roleLauncher.launch(SmsRole.requestIntent(context)) }) {
                    Text(stringResource(R.string.m_all_read_role_yes))
                }
            },
            dismissButton = { TextButton(onClick = { askRole = false }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }

    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.m_delete_many_title, selection.size)) },
            text = { Text(stringResource(R.string.m_delete_many_message)) },
            confirmButton = {
                TextButton(onClick = { confirmDeleteSelected = false; viewModel.deleteSelected() }) {
                    Text(stringResource(R.string.m_delete))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }
}

private fun notificationsEnabled(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(
    state: ConversationsUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (ConversationFilter) -> Unit,
    onOpenThread: (Long) -> Unit,
    onNewMessage: () -> Unit,
    onTogglePinned: (Conversation) -> Unit,
    onToggleArchived: (Conversation) -> Unit,
    onMarkRead: (Conversation) -> Unit,
    onBlock: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
    onRetryPending: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onMarkAllRead: () -> Unit = {},
    showNotificationPrompt: Boolean = false,
    onEnableNotifications: () -> Unit = {},
    onDismissNotificationPrompt: () -> Unit = {},
    selection: Set<Long> = emptySet(),
    onToggleSelection: (Long) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    onMarkReadSelected: () -> Unit = {},
    onPinSelected: () -> Unit = {},
    onArchiveSelected: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val searching = state.query.isNotBlank()
    val selecting = selection.isNotEmpty()

    NexoraScreen(
        title = stringResource(R.string.m_title),
        selectionTitle = if (selecting) stringResource(R.string.m_selected, selection.size) else null,
        navigationIcon = {
            AnimatedVisibility(visible = selecting, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                IconButton(onClick = onClearSelection) { Icon(Icons.Rounded.Close, stringResource(R.string.m_selection_close)) }
            }
        },
        actions = {
            AnimatedContent(
                targetState = selecting,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "acciones",
            ) { inSelection ->
                Row {
                    if (inSelection) {
                        IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.m_select_all)) }
                        IconButton(onClick = onMarkReadSelected) { Icon(Icons.Rounded.MarkChatRead, stringResource(R.string.m_mark_read)) }
                        IconButton(onClick = onPinSelected) { Icon(Icons.Rounded.PushPin, stringResource(R.string.m_pin)) }
                        IconButton(onClick = onArchiveSelected) { Icon(Icons.Rounded.Archive, stringResource(R.string.m_archive)) }
                        IconButton(onClick = onDeleteSelected) { Icon(Icons.Rounded.Delete, stringResource(R.string.m_delete)) }
                    } else {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.testTag("menu_mensajes")) {
                                Icon(Icons.Rounded.MoreVert, stringResource(R.string.m_more))
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.m_mark_all_read)) },
                                    leadingIcon = { Icon(Icons.Rounded.MarkChatRead, null) },
                                    onClick = { menu = false; onMarkAllRead() },
                                    modifier = Modifier.testTag("marcar_todos_leidos"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.m_settings)) },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                    onClick = { menu = false; onOpenSettings() },
                                    modifier = Modifier.testTag("ajustes_mensajes"),
                                )
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(visible = !selecting, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                ExtendedFloatingActionButton(
                    onClick = onNewMessage,
                    expanded = fabExpanded,
                    icon = { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null) },
                    text = { Text(stringResource(R.string.m_new)) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Búsqueda y filtros fijos bajo la cabecera (no cambian al seleccionar: nada salta).
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VinculoSearchField(
                    query = state.query,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(R.string.m_search_hint),
                    clearDescription = stringResource(R.string.m_clear),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ConversationFilter.All to R.string.m_filter_all,
                        ConversationFilter.Unread to R.string.m_filter_unread,
                        ConversationFilter.Archived to R.string.m_filter_archived,
                    ).forEach { (filter, label) ->
                        FilterChip(
                            selected = state.filter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(stringResource(label)) },
                            enabled = !searching,
                        )
                    }
                }
            }
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 8.dp, bottom = 104.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (showNotificationPrompt) {
                        item(key = "aviso-notificaciones") {
                            NoticeCard(
                                icon = Icons.Rounded.NotificationsActive,
                                title = stringResource(R.string.m_notif_prompt_title),
                                message = stringResource(R.string.m_notif_prompt_message),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.animateItem(),
                            ) {
                                TextButton(onClick = onDismissNotificationPrompt) { Text(stringResource(R.string.m_not_now)) }
                                TextButton(onClick = onEnableNotifications) { Text(stringResource(R.string.m_notif_prompt_enable)) }
                            }
                        }
                    }
                    if (state.pendingMms > 0) {
                        item(key = "mms-pendientes") {
                            NoticeCard(
                                icon = Icons.Rounded.Inventory2,
                                title = stringResource(R.string.m_pending_mms, state.pendingMms),
                                message = stringResource(R.string.m_pending_mms_hint),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.animateItem(),
                            ) {
                                TextButton(onClick = onRetryPending) { Text(stringResource(R.string.m_download)) }
                            }
                        }
                    }
                    if (!state.loading && state.conversations.isEmpty() && state.messageHits.isEmpty()) {
                        item(key = "vacio") { EmptyForState(state) }
                    }
                    if (searching && state.conversations.isNotEmpty()) {
                        item(key = "h-conv") { NexoraGroupHeader(stringResource(R.string.m_section_conversations)) }
                    }
                    itemsIndexed(state.conversations, key = { _, c -> c.threadId }) { index, conversation ->
                        ConversationRow(
                            conversation = conversation,
                            selected = conversation.threadId in selection,
                            onClick = {
                                if (selecting) onToggleSelection(conversation.threadId) else onOpenThread(conversation.threadId)
                            },
                            onLongClick = { onToggleSelection(conversation.threadId) },
                            index = index,
                            count = state.conversations.size,
                            modifier = Modifier.animateItem(),
                        )
                    }
                    if (state.messageHits.isNotEmpty()) {
                        item(key = "h-msg") { NexoraGroupHeader(stringResource(R.string.m_section_messages)) }
                        itemsIndexed(state.messageHits, key = { _, hit -> "hit-" + hit.message.key }) { index, hit ->
                            Column(Modifier.nexoraGroupItem(index, state.messageHits.size)) {
                                MessageHitRow(hit, onClick = { onOpenThread(hit.message.threadId) })
                                NexoraGroupDivider(index, state.messageHits.size)
                            }
                        }
                    }
                }
                if (state.loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
}

/** Aviso dentro de la lista (notificaciones, MMS pendientes) con sus botones. */
@Composable
private fun NoticeCard(
    icon: ImageVector,
    title: String,
    message: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = color,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                Text(message, style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) { buttons() }
        }
    }
}

@Composable
private fun EmptyForState(state: ConversationsUiState) {
    when {
        state.query.isNotBlank() -> EmptyState(
            icon = Icons.Rounded.SearchOff,
            title = stringResource(R.string.m_empty_title),
            message = stringResource(R.string.m_no_results, state.query),
        )
        state.filter == ConversationFilter.Unread -> EmptyState(
            icon = Icons.Rounded.DoneAll,
            title = stringResource(R.string.m_filter_unread),
            message = stringResource(R.string.m_empty_unread),
        )
        state.filter == ConversationFilter.Archived -> EmptyState(
            icon = Icons.Rounded.Inventory2,
            title = stringResource(R.string.m_filter_archived),
            message = stringResource(R.string.m_empty_archived),
        )
        else -> EmptyState(
            icon = Icons.AutoMirrored.Rounded.Chat,
            title = stringResource(R.string.m_empty_title),
            message = stringResource(R.string.m_empty_message),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    index: Int = 0,
    count: Int = 1,
) {
    val unread = conversation.unreadCount > 0
    val first = conversation.participants.firstOrNull()
    val draft = conversation.draft
    val haptics = LocalHapticFeedback.current
    Column(
        modifier
            .nexoraGroupItem(index, count, selected)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
                onLongClickLabel = stringResource(R.string.m_select),
            )
            .semantics { this.selected = selected },
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            leadingContent = {
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = { (scaleIn(tween(180)) + fadeIn()) togetherWith (scaleOut(tween(120)) + fadeOut()) },
                    label = "seleccion",
                ) { isSelected ->
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.CheckCircle, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(52.dp),
                        )
                    } else {
                        ContactAvatar(conversation.title, if (conversation.isGroup) null else first?.photoUri, size = 52.dp)
                    }
                }
            },
            headlineContent = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (conversation.isLocked) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    if (conversation.isPinned) {
                        Icon(
                            Icons.Rounded.PushPin, contentDescription = stringResource(R.string.m_pin),
                            modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        conversation.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            },
            supportingContent = {
                Text(
                    when {
                        conversation.isLocked -> stringResource(R.string.m_locked_snippet)
                        draft != null -> stringResource(R.string.m_draft, draft)
                        else -> conversation.snippet
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = when {
                        draft != null -> MaterialTheme.colorScheme.tertiary
                        unread -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal,
                )
            },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        formatListDate(conversation.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (unread) {
                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                            Text(if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString())
                        }
                    }
                }
            },
        )
        NexoraGroupDivider(index, count, startIndent = 84.dp)
    }
}

@Composable
private fun MessageHitRow(hit: MessageHit, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clip(MaterialTheme.shapes.large).combinedClickableCompat(onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        leadingContent = { ContactAvatar(hit.participant.title, hit.participant.photoUri, size = 40.dp) },
        headlineContent = { Text(hit.participant.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(hit.message.body, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Text(formatListDate(hit.message.date), style = MaterialTheme.typography.labelSmall) },
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = combinedClickable(onClick = onClick)

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.combinedClickableCompat(onClick),
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(label) },
    )
}
