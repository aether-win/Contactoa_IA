package app.vinculo.feature.messaging.chat

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.LocalPhotoProvider
import app.vinculo.core.messaging.local.QuickReply
import app.vinculo.core.messaging.local.ScheduledMessage
import app.vinculo.core.messaging.model.DeliveryStatus
import app.vinculo.core.messaging.model.Message
import app.vinculo.core.messaging.model.MmsPart
import app.vinculo.core.messaging.send.Attachment
import app.vinculo.core.messaging.send.MmsSender
import app.vinculo.feature.messaging.R
import app.vinculo.feature.messaging.common.DeviceAuth
import app.vinculo.feature.messaging.common.SystemActions
import app.vinculo.feature.messaging.common.formatDayHeader
import app.vinculo.feature.messaging.common.formatListDate
import app.vinculo.feature.messaging.common.formatTime
import app.vinculo.feature.messaging.common.localDate
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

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
    onOpenMedia: (MmsPart) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val composer by viewModel.composer.collectAsStateWithLifecycle()
    val scheduled by viewModel.scheduled.collectAsStateWithLifecycle()
    val quickReplies by viewModel.quickReplies.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(viewModel) {
        viewModel.onVisible(true)
        onPauseOrDispose { viewModel.onVisible(false) }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val text = when (event) {
                is ChatEvent.SendFailed -> context.getString(R.string.m_send_error, event.reason)
                is ChatEvent.TooLarge -> context.getString(R.string.m_too_large, event.maxKb)
                is ChatEvent.Scheduled -> context.getString(R.string.m_scheduled_done, formatListDate(event.at) + " " + formatTime(event.at))
                ChatEvent.Deleted -> { onBack(); null }
            }
            text?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        }
    }
    LaunchedEffect(state.isArchived) { if (state.isArchived) onBack() }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        viewModel.addAttachments(uris.map { attachmentFor(context, it) })
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.addAttachments(uris.map { attachmentFor(context, it) })
    }
    // Permiso de SIM pedido solo cuando el usuario quiere elegir con qué SIM enviar.
    val simPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.reloadSims()
    }

    ChatScreen(
        state = state,
        composer = composer,
        scheduled = scheduled,
        quickReplies = quickReplies,
        onBack = onBack,
        onOpenContact = onOpenContact,
        onOpenMedia = onOpenMedia,
        onTextChange = viewModel::onTextChange,
        onSend = viewModel::send,
        onSchedule = viewModel::schedule,
        onSelectSim = viewModel::selectSim,
        onRequestSimPermission = { simPermission.launch(Manifest.permission.READ_PHONE_STATE) },
        onPickMedia = {
            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        },
        onPickFile = { filePicker.launch(arrayOf("*/*")) },
        onRemoveAttachment = viewModel::removeAttachment,
        onQuickReply = viewModel::insertQuickReply,
        onCancelScheduled = { viewModel.cancelScheduled(it) },
        onEditScheduled = { viewModel.editScheduled(it) },
        onRetry = { viewModel.retry(it) },
        onDeleteMessage = { viewModel.deleteMessage(it) },
        onToggleBlocked = { viewModel.toggleBlocked() },
        onToggleLocked = {
            if (!state.isLocked && !DeviceAuth.isAvailable(context)) {
                Toast.makeText(context, R.string.m_lock_unavailable, Toast.LENGTH_LONG).show()
            } else {
                viewModel.toggleLocked()
            }
        },
        onArchive = { viewModel.archive() },
        onDeleteConversation = { viewModel.deleteConversation() },
    )
}

private fun attachmentFor(context: android.content.Context, uri: Uri): Attachment = Attachment(
    uri = uri,
    mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream",
    name = MmsSender.displayName(context, uri),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    composer: ComposerState,
    scheduled: List<ScheduledMessage>,
    quickReplies: List<QuickReply>,
    onBack: () -> Unit,
    onOpenContact: (Long) -> Unit,
    onOpenMedia: (MmsPart) -> Unit,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onSchedule: (Long) -> Unit,
    onSelectSim: (Int) -> Unit,
    onRequestSimPermission: () -> Unit,
    onPickMedia: () -> Unit,
    onPickFile: () -> Unit,
    onRemoveAttachment: (Attachment) -> Unit,
    onQuickReply: (String) -> Unit,
    onCancelScheduled: (ScheduledMessage) -> Unit,
    onEditScheduled: (ScheduledMessage) -> Unit,
    onRetry: (Message) -> Unit,
    onDeleteMessage: (Message) -> Unit,
    onToggleBlocked: () -> Unit,
    onToggleLocked: () -> Unit,
    onArchive: () -> Unit,
    onDeleteConversation: () -> Unit,
) {
    val context = LocalContext.current
    val single = state.single
    var menuOpen by remember { mutableStateOf(false) }
    // Selección múltiple de mensajes (claves de Message); vacía = modo normal.
    var selectedKeys by remember { mutableStateOf(emptySet<String>()) }
    val selecting = selectedKeys.isNotEmpty()
    var confirmDeleteMessages by remember { mutableStateOf(false) }
    val toggleMessage: (Message) -> Unit = { m ->
        selectedKeys = if (m.key in selectedKeys) selectedKeys - m.key else selectedKeys + m.key
    }
    BackHandler(enabled = selecting) { selectedKeys = emptySet() }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }

    // El perfil se abre si el número está en la agenda; si no, se ofrece añadirlo.
    val openProfile: () -> Unit = {
        val id = single?.contactId
        if (id != null) onOpenContact(id) else single?.let { SystemActions.addContact(context, it.address) }
    }

    Scaffold(
        topBar = {
            if (selecting) {
                // Misma barra (misma altura): solo cambian título y acciones.
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { selectedKeys = emptySet() }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.m_selection_close))
                        }
                    },
                    title = { Text(stringResource(R.string.m_messages_selected, selectedKeys.size)) },
                    actions = {
                        IconButton(onClick = {
                            val text = state.messages.filter { it.key in selectedKeys }.joinToString("\n") { it.body }
                            SystemActions.copy(context, text)
                            Toast.makeText(context, R.string.m_copied, Toast.LENGTH_SHORT).show()
                            selectedKeys = emptySet()
                        }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.m_copy_selected)) }
                        IconButton(onClick = { confirmDeleteMessages = true }) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.m_delete))
                        }
                    },
                )
            } else TopAppBar(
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                if (state.isLocked) {
                                    Icon(Icons.Rounded.Lock, null, modifier = Modifier.padding(start = 4.dp).size(14.dp))
                                }
                            }
                            val subtitle = when {
                                state.isGroup -> stringResource(R.string.m_group_count, state.participants.size)
                                single?.name != null -> single.address
                                else -> null
                            }
                            if (subtitle != null) {
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                text = { Text(stringResource(if (state.isLocked) R.string.m_unlock_conversation else R.string.m_lock_conversation)) },
                                leadingIcon = { Icon(if (state.isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null) },
                                onClick = { menuOpen = false; onToggleLocked() },
                            )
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
            Column {
                ScheduledList(scheduled, onEditScheduled, onCancelScheduled)
                Composer(
                    composer = composer,
                    state = state,
                    quickReplies = quickReplies,
                    onTextChange = onTextChange,
                    onSend = onSend,
                    onScheduleRequest = { if (composer.text.isNotBlank() && composer.attachments.isEmpty()) pickingDate = true },
                    onSelectSim = onSelectSim,
                    onRequestSimPermission = onRequestSimPermission,
                    onPickMedia = onPickMedia,
                    onPickFile = onPickFile,
                    onRemoveAttachment = onRemoveAttachment,
                    onQuickReply = onQuickReply,
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.isBlocked) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.m_blocked_banner), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onToggleBlocked) { Text(stringResource(R.string.m_unblock)) }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                if (state.loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    MessageList(
                        state,
                        onLongPress = toggleMessage,
                        onRetry = onRetry,
                        onOpenMedia = onOpenMedia,
                        selectedKeys = selectedKeys,
                        onToggle = toggleMessage,
                    )
                }
            }
        }
    }

    if (confirmDeleteMessages) {
        AlertDialog(
            onDismissRequest = { confirmDeleteMessages = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.m_delete_messages_title, selectedKeys.size)) },
            text = { Text(stringResource(R.string.m_delete_messages_message)) },
            confirmButton = {
                TextButton(onClick = {
                    state.messages.filter { it.key in selectedKeys }.forEach(onDeleteMessage)
                    selectedKeys = emptySet()
                    confirmDeleteMessages = false
                }) { Text(stringResource(R.string.m_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteMessages = false }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.m_delete_conversation_title)) },
            text = { Text(stringResource(R.string.m_delete_conversation_message, state.title)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDeleteConversation() }) { Text(stringResource(R.string.m_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }

    // Programar: primero la fecha, luego la hora.
    if (pickingDate) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingDate = false
                    pickedDate = dateState.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                }) { Text(stringResource(R.string.m_next)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.m_cancel)) } },
        ) { DatePicker(state = dateState) }
    }
    pickedDate?.let { date ->
        val now = LocalTime.now().plusMinutes(5)
        val timeState = rememberTimePickerState(initialHour = now.hour, initialMinute = now.minute)
        AlertDialog(
            onDismissRequest = { pickedDate = null },
            title = { Text(stringResource(R.string.m_schedule_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimePicker(state = timeState)
                    // Android puede retrasar unos minutos el envío con el ahorro de batería: se avisa.
                    Text(
                        stringResource(R.string.m_schedule_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val at = date.atTime(timeState.hour, timeState.minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    pickedDate = null
                    if (at <= System.currentTimeMillis()) {
                        Toast.makeText(context, R.string.m_schedule_past, Toast.LENGTH_SHORT).show()
                    } else {
                        onSchedule(at)
                    }
                }) { Text(stringResource(R.string.m_schedule)) }
            },
            dismissButton = { TextButton(onClick = { pickedDate = null }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }
}

@Composable
private fun MessageList(
    state: ChatUiState,
    onLongPress: (Message) -> Unit,
    onRetry: (Message) -> Unit,
    onOpenMedia: (MmsPart) -> Unit,
    selectedKeys: Set<String> = emptySet(),
    onToggle: (Message) -> Unit = {},
) {
    val selecting = selectedKeys.isNotEmpty()
    val haptics = LocalHapticFeedback.current
    val messages = state.messages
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
                is ChatItem.Bubble -> {
                    val isSelected = item.message.key in selectedKeys
                    val tint by animateColorAsState(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
                        label = "seleccion-mensaje",
                    )
                    Box(
                        Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .background(tint)
                            .then(
                                // En modo selección, tocar cualquier parte de la fila marca o desmarca.
                                if (selecting) Modifier.clickable { onToggle(item.message) } else Modifier,
                            ),
                    ) {
                        MessageBubble(
                            message = item.message,
                            group = item.group,
                            onLongPress = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPress(item.message)
                            },
                            onRetry = { if (selecting) onToggle(item.message) else onRetry(item.message) },
                            onOpenMedia = { part -> if (selecting) onToggle(item.message) else onOpenMedia(part) },
                            senderName = if (state.isGroup && item.message.isIncoming) state.nameOf(item.message.address) else null,
                        )
                    }
                }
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
private fun ScheduledList(
    items: List<ScheduledMessage>,
    onEdit: (ScheduledMessage) -> Unit,
    onCancel: (ScheduledMessage) -> Unit,
) {
    AnimatedVisibility(visible = items.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { item ->
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(18.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                stringResource(R.string.m_scheduled_for, formatListDate(item.sendAt) + " " + formatTime(item.sendAt)),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(item.body, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onEdit(item) }) { Icon(Icons.Rounded.Edit, stringResource(R.string.m_edit)) }
                        IconButton(onClick = { onCancel(item) }) { Icon(Icons.Rounded.Close, stringResource(R.string.m_cancel)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Composer(
    composer: ComposerState,
    state: ChatUiState,
    quickReplies: List<QuickReply>,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onScheduleRequest: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onRequestSimPermission: () -> Unit,
    onPickMedia: () -> Unit,
    onPickFile: () -> Unit,
    onRemoveAttachment: (Attachment) -> Unit,
    onQuickReply: (String) -> Unit,
) {
    var simMenu by remember { mutableStateOf(false) }
    var simExplain by remember { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    var showReplies by remember { mutableStateOf(false) }
    if (simExplain) {
        AlertDialog(
            onDismissRequest = { simExplain = false },
            icon = { Icon(Icons.Rounded.SimCard, contentDescription = null) },
            title = { Text(stringResource(R.string.m_sim_permission_title)) },
            text = { Text(stringResource(R.string.m_sim_permission_message)) },
            confirmButton = {
                TextButton(onClick = { simExplain = false; onRequestSimPermission() }) { Text(stringResource(R.string.m_allow)) }
            },
            dismissButton = { TextButton(onClick = { simExplain = false }) { Text(stringResource(R.string.m_not_now)) } },
        )
    }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            AnimatedVisibility(visible = showReplies && quickReplies.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    items(quickReplies, key = { it.id }) { reply ->
                        SuggestionChip(onClick = { onQuickReply(reply.text); showReplies = false }, label = { Text(reply.text) })
                    }
                }
            }
            if (composer.attachments.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    items(composer.attachments, key = { it.uri.toString() }) { AttachmentPreview(it, onRemove = { onRemoveAttachment(it) }) }
                }
            }
            if (composer.attachments.isEmpty() && (composer.segments > 1 || composer.text.length > 120)) {
                Text(
                    stringResource(R.string.m_counter, composer.remaining, composer.segments),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
                )
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box {
                    IconButton(onClick = { attachMenu = true }, modifier = Modifier.padding(bottom = 4.dp)) {
                        Icon(Icons.Rounded.AddCircle, stringResource(R.string.m_attach), tint = MaterialTheme.colorScheme.primary)
                    }
                    DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.m_attach_media)) },
                            leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null) },
                            onClick = { attachMenu = false; onPickMedia() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.m_attach_file)) },
                            leadingIcon = { Icon(Icons.Rounded.AttachFile, null) },
                            onClick = { attachMenu = false; onPickFile() },
                        )
                        if (quickReplies.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.m_quick_replies)) },
                                leadingIcon = { Icon(Icons.Rounded.Bolt, null) },
                                onClick = { attachMenu = false; showReplies = !showReplies },
                            )
                        }
                    }
                }
                TextField(
                    value = composer.text,
                    onValueChange = onTextChange,
                    placeholder = {
                        Text(stringResource(if (state.isGroup || composer.attachments.isNotEmpty()) R.string.m_composer_hint_mms else R.string.m_composer_hint))
                    },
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
                    } else if (state.simPermissionMissing) {
                        {
                            // Teléfono con dos SIM sin permiso para listarlas: se explica y se pide al tocar.
                            TextButton(onClick = { simExplain = true }) {
                                Icon(Icons.Rounded.SimCard, contentDescription = stringResource(R.string.m_choose_sim), modifier = Modifier.size(18.dp))
                                Text(" ?")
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
                AnimatedVisibility(visible = composer.canSend || composer.sending, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                    // Toque: enviar · Mantener pulsado: programar.
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .combinedClickable(enabled = composer.canSend, onClick = onSend, onLongClick = onScheduleRequest),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (composer.sending) {
                                CircularProgressIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.m_send))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentPreview(item: Attachment, onRemove: () -> Unit) {
    val provider = LocalPhotoProvider.current
    val px = with(LocalDensity.current) { 72.dp.roundToPx() }
    val isVisual = item.mimeType.startsWith("image/") || item.mimeType.startsWith("video/")
    val bitmap by produceState<ImageBitmap?>(null, item.uri) {
        if (isVisual) value = provider.load(item.uri.toString(), px)
    }
    Box {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(72.dp)) {
            val b = bitmap
            if (b != null) {
                Image(b, contentDescription = item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.AttachFile, null)
                    Text(item.name, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(60.dp))
                }
            }
        }
        FilledIconButton(onClick = onRemove, modifier = Modifier.size(24.dp).align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.Close, stringResource(R.string.m_remove), modifier = Modifier.size(14.dp))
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
