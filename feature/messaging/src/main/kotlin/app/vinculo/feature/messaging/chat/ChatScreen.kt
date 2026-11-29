package app.vinculo.feature.messaging.chat

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.messaging.model.DeliveryStatus
import app.vinculo.core.messaging.model.Message
import app.vinculo.feature.messaging.R
import app.vinculo.feature.messaging.common.SystemActions
import app.vinculo.feature.messaging.common.formatDayHeader
import app.vinculo.feature.messaging.common.localDate
import java.time.LocalDate

/** Elemento de la lista del chat: separador de día o mensaje. */
private sealed interface ChatItem {
    val key: String
    data class Day(val date: LocalDate) : ChatItem { override val key = "d$date" }
    data class Bubble(val message: Message, val group: BubbleGroup) : ChatItem { override val key = message.key }
}

@Composable
fun ChatRoute(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onOpenContact: (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val composer by viewModel.composer.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(viewModel) {
        viewModel.onVisible(true)
        onPauseOrDispose { viewModel.onVisible(false) }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ChatEvent.SendFailed ->
                    Toast.makeText(context, context.getString(R.string.m_send_error, event.reason), Toast.LENGTH_LONG).show()
                ChatEvent.Deleted -> onBack()
            }
        }
    }
    LaunchedEffect(state.isArchived) { if (state.isArchived) onBack() }

    ChatScreen(
        state = state,
        composer = composer,
        onBack = onBack,
        onOpenContact = onOpenContact,
        onTextChange = viewModel::onTextChange,
        onSend = viewModel::send,
        onSelectSim = viewModel::selectSim,
        onRetry = { viewModel.retry(it) },
        onDeleteMessage = { viewModel.deleteMessage(it) },
        onToggleBlocked = { viewModel.toggleBlocked() },
        onArchive = { viewModel.archive() },
        onDeleteConversation = { viewModel.deleteConversation() },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    composer: ComposerState,
    onBack: () -> Unit,
    onOpenContact: (Long) -> Unit,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onRetry: (Message) -> Unit,
    onDeleteMessage: (Message) -> Unit,
    onToggleBlocked: () -> Unit,
    onArchive: () -> Unit,
    onDeleteConversation: () -> Unit,
) {
    val context = LocalContext.current
    val single = state.single
    var menuOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Message?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    // El perfil se abre si el número está en la agenda; si no, se ofrece añadirlo.
    val openProfile: () -> Unit = {
        val id = single?.contactId
        if (id != null) onOpenContact(id) else single?.let { SystemActions.addContact(context, it.address) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.m_back))
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.clickable(enabled = single != null, onClick = openProfile),
                    ) {
                        ContactAvatar(state.title, single?.photoUri, size = 40.dp)
                        Column {
                            Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            if (single?.name != null) {
                                Text(
                                    single.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (single != null) {
                        IconButton(onClick = { SystemActions.dial(context, single.address) }) {
                            Icon(Icons.Rounded.Call, stringResource(R.string.m_call))
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, stringResource(R.string.m_more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (single != null) {
                                val known = single.contactId != null
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (known) R.string.m_view_contact else R.string.m_add_contact)) },
                                    leadingIcon = { Icon(if (known) Icons.Rounded.Person else Icons.Rounded.PersonAdd, null) },
                                    onClick = { menuOpen = false; openProfile() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (state.isBlocked) R.string.m_unblock else R.string.m_block)) },
                                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    onClick = { menuOpen = false; onToggleBlocked() },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.m_archive)) },
                                leadingIcon = { Icon(Icons.Rounded.Archive, null) },
                                onClick = { menuOpen = false; onArchive() },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.m_delete_conversation)) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                onClick = { menuOpen = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Composer(
                composer = composer,
                state = state,
                onTextChange = onTextChange,
                onSend = onSend,
                onSelectSim = onSelectSim,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.isBlocked) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.m_blocked_banner),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onToggleBlocked) { Text(stringResource(R.string.m_unblock)) }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                if (state.loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    MessageList(state.messages, onLongPress = { selected = it }, onRetry = onRetry)
                }
            }
        }
    }

    selected?.let { message ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                if (message.body.isNotBlank()) {
                    SheetItem(Icons.Rounded.ContentCopy, stringResource(R.string.m_copy)) {
                        SystemActions.copy(context, message.body); selected = null
                    }
                }
                if (message.status == DeliveryStatus.Failed) {
                    SheetItem(Icons.Rounded.Refresh, stringResource(R.string.m_retry)) { onRetry(message); selected = null }
                }
                SheetItem(Icons.Rounded.Delete, stringResource(R.string.m_delete_message)) {
                    onDeleteMessage(message); selected = null
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.m_delete_conversation_title)) },
            text = { Text(stringResource(R.string.m_delete_conversation_message, state.title)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDeleteConversation() }) { Text(stringResource(R.string.m_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }
}

@Composable
private fun MessageList(messages: List<Message>, onLongPress: (Message) -> Unit, onRetry: (Message) -> Unit) {
    val chatItems = remember(messages) { buildItems(messages) }
    val listState = rememberLazyListState()
    // Lista invertida: el índice 0 es el mensaje más reciente y queda abajo, junto al redactor.
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }
    LazyColumn(
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(vertical = 8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(chatItems.asReversed(), key = { it.key }) { item ->
            when (item) {
                is ChatItem.Day -> DayHeader(item.date)
                is ChatItem.Bubble -> MessageBubble(
                    message = item.message,
                    group = item.group,
                    onLongPress = { onLongPress(item.message) },
                    onRetry = { onRetry(item.message) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

/** Inserta separadores de día y calcula qué mensajes van agrupados (mismo lado, < 3 minutos). */
private fun buildItems(messages: List<Message>): List<ChatItem> {
    val out = ArrayList<ChatItem>(messages.size + 8)
    var lastDay: LocalDate? = null
    messages.forEachIndexed { i, m ->
        val day = localDate(m.date)
        if (day != lastDay) {
            out += ChatItem.Day(day)
            lastDay = day
        }
        val prev = messages.getOrNull(i - 1)
        val next = messages.getOrNull(i + 1)
        fun together(a: Message?, b: Message?) =
            a != null && b != null && a.isIncoming == b.isIncoming && a.address == b.address &&
                kotlin.math.abs(a.date - b.date) < 3 * 60_000 && localDate(a.date) == localDate(b.date)
        out += ChatItem.Bubble(m, BubbleGroup(first = !together(prev, m), last = !together(m, next)))
    }
    return out
}

@Composable
private fun DayHeader(date: LocalDate) {
    val today = LocalDate.now()
    val text = when (date) {
        today -> stringResource(R.string.m_today)
        today.minusDays(1) -> stringResource(R.string.m_yesterday)
        else -> formatDayHeader(date)
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun Composer(
    composer: ComposerState,
    state: ChatUiState,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onSelectSim: (Int) -> Unit,
) {
    var simMenu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (composer.segments > 1 || (composer.text.length > 120)) {
                Text(
                    stringResource(R.string.m_counter, composer.remaining, composer.segments),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
                )
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    value = composer.text,
                    onValueChange = onTextChange,
                    placeholder = { Text(stringResource(R.string.m_composer_hint)) },
                    modifier = Modifier.weight(1f),
                    maxLines = 6,
                    shape = MaterialTheme.shapes.extraLarge,
                    leadingIcon = if (state.sims.size > 1) {
                        {
                            Box {
                                TextButton(onClick = { simMenu = true }) {
                                    Icon(Icons.Rounded.SimCard, contentDescription = stringResource(R.string.m_choose_sim), modifier = Modifier.size(18.dp))
                                    Text(" " + ((state.selectedSim?.slotIndex ?: 0) + 1))
                                }
                                DropdownMenu(expanded = simMenu, onDismissRequest = { simMenu = false }) {
                                    Text(
                                        stringResource(R.string.m_choose_sim),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                    state.sims.forEach { sim ->
                                        DropdownMenuItem(
                                            text = { Text("${sim.displayName} · ${sim.carrierName}") },
                                            leadingIcon = { Icon(Icons.Rounded.SimCard, null, tint = Color(sim.color)) },
                                            onClick = { simMenu = false; onSelectSim(sim.subscriptionId) },
                                        )
                                    }
                                }
                            }
                        }
                    } else null,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                AnimatedVisibility(
                    visible = composer.text.isNotBlank(),
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) {
                    FilledIconButton(onClick = onSend, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.m_send))
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(label) },
    )
}
