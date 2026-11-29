package app.vinculo.feature.phone

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.designsystem.component.EmptyState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class PhoneTab { Keypad, Recents }

@Composable
fun PhoneRoute(
    viewModel: PhoneViewModel,
    onOpenContact: (Long) -> Unit,
    onMessage: (String) -> Unit,
) {
    val dialer by viewModel.dialer.collectAsStateWithLifecycle()
    val recents by viewModel.recents.collectAsStateWithLifecycle()
    val direct by viewModel.directCall.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(PhoneTab.Keypad) }
    var pendingCall by remember { mutableStateOf<String?>(null) }

    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingCall?.let { placeCall(context, it, direct = granted) }
        pendingCall = null
    }
    var hasLog by remember { mutableStateOf(granted(context, Manifest.permission.READ_CALL_LOG)) }
    val logPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasLog = it }
    LifecycleResumeEffect(Unit) {
        hasLog = granted(context, Manifest.permission.READ_CALL_LOG)
        onPauseOrDispose { }
    }

    val call: (String) -> Unit = { number ->
        if (number.isNotBlank()) {
            if (direct && !granted(context, Manifest.permission.CALL_PHONE)) {
                pendingCall = number
                callPermission.launch(Manifest.permission.CALL_PHONE)
            } else {
                placeCall(context, number, direct)
            }
        }
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.p_title), style = MaterialTheme.typography.headlineMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val tabs = listOf(PhoneTab.Keypad to R.string.p_keypad, PhoneTab.Recents to R.string.p_recents)
                tabs.forEachIndexed { i, (t, label) ->
                    SegmentedButton(
                        selected = tab == t,
                        onClick = { tab = t },
                        shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                    ) { Text(stringResource(label)) }
                }
            }
        }
        AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "telefono") { t ->
            when (t) {
                PhoneTab.Keypad -> Keypad(
                    state = dialer,
                    onPress = viewModel::press,
                    onBackspace = viewModel::backspace,
                    onClear = viewModel::clear,
                    onCall = { call(viewModel.current) },
                    onPickMatch = { c -> c.primaryPhone?.let { viewModel.set(it) } },
                )
                PhoneTab.Recents -> if (!hasLog) {
                    EmptyState(
                        icon = Icons.Rounded.History,
                        title = stringResource(R.string.p_permission_title),
                        message = stringResource(R.string.p_permission_message),
                        actionLabel = stringResource(R.string.p_permission_button),
                        onAction = { logPermission.launch(Manifest.permission.READ_CALL_LOG) },
                    )
                } else {
                    Recents(recents.orEmpty(), onCall = call, onMessage = onMessage, onOpenContact = onOpenContact)
                }
            }
        }
    }
}

private fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** Llama directamente (ACTION_CALL) o abre el marcador del sistema (ACTION_DIAL). */
private fun placeCall(context: Context, number: String, direct: Boolean) {
    val uri = Uri.fromParts("tel", number, null)
    val canDirect = direct && granted(context, Manifest.permission.CALL_PHONE)
    try {
        context.startActivity(Intent(if (canDirect) Intent.ACTION_CALL else Intent.ACTION_DIAL, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.p_no_app, Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        context.startActivity(Intent(Intent.ACTION_DIAL, uri))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Keypad(
    state: DialerState,
    onPress: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: () -> Unit,
    onPickMatch: (app.vinculo.core.model.ContactSummary) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(state.matches, key = { it.id }) { c ->
                ListItem(
                    modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { onPickMatch(c) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    leadingContent = { ContactAvatar(c.displayName, c.photoThumbUri, size = 40.dp) },
                    headlineContent = { Text(c.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(c.primaryPhone.orEmpty()) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.number,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state.number.isNotEmpty()) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).combinedClickable(onClick = onBackspace, onLongClick = onClear),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.p_delete)) }
            }
        }
        val keys = listOf(
            '1' to "", '2' to "ABC", '3' to "DEF",
            '4' to "GHI", '5' to "JKL", '6' to "MNO",
            '7' to "PQRS", '8' to "TUV", '9' to "WXYZ",
            '*' to "", '0' to "+", '#' to "",
        )
        Column(Modifier.padding(horizontal = 32.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { (digit, letters) ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.6f)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = { onPress(digit) },
                                    onLongClick = { if (digit == '0') onPress('+') else onPress(digit) },
                                ),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(digit.toString(), fontSize = 26.sp, fontWeight = FontWeight.Medium)
                                if (letters.isNotEmpty()) {
                                    Text(letters, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 16.dp, top = 4.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(72.dp).clip(CircleShape).clickable(enabled = state.number.isNotBlank(), onClick = onCall),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Call, stringResource(R.string.p_call), modifier = Modifier.size(32.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Recents(
    entries: List<CallEntry>,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit,
    onOpenContact: (Long) -> Unit,
) {
    val context = LocalContext.current
    if (entries.isEmpty()) {
        EmptyState(icon = Icons.Rounded.History, title = stringResource(R.string.p_recents), message = stringResource(R.string.p_empty))
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp)) {
        items(entries, key = { it.id }) { e ->
            val (icon, label) = typeInfo(e.type)
            val title = e.name ?: e.number.ifBlank { stringResource(R.string.p_unknown) }
            ListItem(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.large)
                    .combinedClickable(
                        onClick = { onCall(e.number) },
                        onLongClick = {
                            val id = e.contactId
                            if (id != null) onOpenContact(id)
                            else if (e.number.isNotBlank()) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                                            .putExtra(ContactsContract.Intents.Insert.PHONE, e.number),
                                    )
                                }
                            }
                        },
                    )
                    .animateItem(),
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                leadingContent = { ContactAvatar(title, e.photoUri, size = 44.dp) },
                headlineContent = {
                    Text(
                        title + if (e.count > 1) " (${e.count})" else "",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (e.type == CallType.Missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                },
                supportingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(icon, stringResource(label), modifier = Modifier.size(14.dp))
                        Text(whenText(e.date) + if (e.durationSeconds > 0) " · " + stringResource(R.string.p_duration, e.durationSeconds / 60, e.durationSeconds % 60) else "")
                    }
                },
                trailingContent = {
                    if (e.number.isNotBlank()) {
                        IconButton(onClick = { onMessage(e.number) }) { Icon(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.p_message)) }
                    }
                },
            )
        }
    }
}

private fun typeInfo(type: CallType): Pair<ImageVector, Int> = when (type) {
    CallType.Incoming -> Icons.AutoMirrored.Rounded.CallReceived to R.string.p_incoming
    CallType.Outgoing -> Icons.AutoMirrored.Rounded.CallMade to R.string.p_outgoing
    CallType.Missed -> Icons.AutoMirrored.Rounded.CallMissed to R.string.p_missed
    CallType.Rejected -> Icons.Rounded.CallEnd to R.string.p_rejected
    CallType.Blocked -> Icons.Rounded.Block to R.string.p_blocked
    CallType.Voicemail -> Icons.Rounded.Voicemail to R.string.p_voicemail
}

private fun whenText(millis: Long): String {
    val zoned = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(zoned)
    return if (zoned.toLocalDate() == LocalDate.now()) time
    else DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).format(zoned) + " " + time
}
