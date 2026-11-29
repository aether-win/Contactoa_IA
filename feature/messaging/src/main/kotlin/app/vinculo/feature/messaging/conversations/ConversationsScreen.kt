package app.vinculo.feature.messaging.conversations

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
import app.vinculo.feature.messaging.common.formatListDate

@Composable
fun ConversationsRoute(
    viewModel: ConversationsViewModel,
    onOpenThread: (Long) -> Unit,
    onNewMessage: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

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

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val text = when (event) {
                is ConversationEvent.Blocked -> context.getString(R.string.m_blocked_done, event.name)
                ConversationEvent.BlockFailed -> context.getString(R.string.m_block_failed)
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
    )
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
    showNotificationPrompt: Boolean = false,
    onEnableNotifications: () -> Unit = {},
    onDismissNotificationPrompt: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    var menuFor by remember { mutableStateOf<Conversation?>(null) }
    var confirmDelete by remember { mutableStateOf<Conversation?>(null) }
    val searching = state.query.isNotBlank()

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.m_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.m_settings)) }
                    }
                    if (state.pendingMms > 0) {
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.m_pending_mms, state.pendingMms), style = MaterialTheme.typography.labelLarge)
                                    Text(stringResource(R.string.m_pending_mms_hint), style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = onRetryPending) { Text(stringResource(R.string.m_download)) }
                            }
                        }
                    }
                    if (showNotificationPrompt) {
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.m_notif_prompt_title), style = MaterialTheme.typography.labelLarge)
                                    Text(stringResource(R.string.m_notif_prompt_message), style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = onDismissNotificationPrompt) { Text(stringResource(R.string.m_not_now)) }
                                TextButton(onClick = onEnableNotifications) { Text(stringResource(R.string.m_notif_prompt_enable)) }
                            }
                        }
                    }
                    VinculoSearchField(
                        query = state.query,
                        onQueryChange = onQueryChange,
                        placeholder = stringResource(R.string.m_search_hint),
                        clearDescription = stringResource(R.string.m_clear),
                    )
                    if (!searching) {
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
                                )
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewMessage,
                expanded = fabExpanded,
                icon = { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null) },
                text = { Text(stringResource(R.string.m_new)) },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.conversations.isEmpty() && state.messageHits.isEmpty() -> EmptyForState(state)
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp),
                ) {
                    if (searching && state.conversations.isNotEmpty()) {
                        item(key = "h-conv") { SectionTitle(stringResource(R.string.m_section_conversations)) }
                    }
                    items(state.conversations, key = { it.threadId }) { conversation ->
                        ConversationRow(
                            conversation = conversation,
                            onClick = { onOpenThread(conversation.threadId) },
                            onLongClick = { menuFor = conversation },
                            modifier = Modifier.animateItem(),
                        )
                    }
                    if (state.messageHits.isNotEmpty()) {
                        item(key = "h-msg") { SectionTitle(stringResource(R.string.m_section_messages)) }
                        items(state.messageHits, key = { "hit-" + it.message.key }) { hit ->
                            MessageHitRow(hit, onClick = { onOpenThread(hit.message.threadId) })
                        }
                    }
                }
            }
        }
    }

    menuFor?.let { c ->
        ModalBottomSheet(onDismissRequest = { menuFor = null }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(
                    c.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                SheetAction(Icons.Rounded.PushPin, stringResource(if (c.isPinned) R.string.m_unpin else R.string.m_pin)) {
                    onTogglePinned(c); menuFor = null
                }
                SheetAction(
                    if (c.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                    stringResource(if (c.isArchived) R.string.m_unarchive else R.string.m_archive),
                ) { onToggleArchived(c); menuFor = null }
                if (c.unreadCount > 0) {
                    SheetAction(Icons.Rounded.MarkChatRead, stringResource(R.string.m_mark_read)) {
                        onMarkRead(c); menuFor = null
                    }
                }
                SheetAction(Icons.Rounded.Block, stringResource(R.string.m_block)) { onBlock(c); menuFor = null }
                SheetAction(Icons.Rounded.Delete, stringResource(R.string.m_delete_conversation)) {
                    confirmDelete = c; menuFor = null
                }
            }
        }
    }

    confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.m_delete_conversation_title)) },
            text = { Text(stringResource(R.string.m_delete_conversation_message, c.title)) },
            confirmButton = {
                TextButton(onClick = { onDelete(c); confirmDelete = null }) { Text(stringResource(R.string.m_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.m_cancel)) } },
        )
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
) {
    val unread = conversation.unreadCount > 0
    val first = conversation.participants.firstOrNull()
    val draft = conversation.draft
    ListItem(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        leadingContent = { ContactAvatar(conversation.title, if (conversation.isGroup) null else first?.photoUri, size = 52.dp) },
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
