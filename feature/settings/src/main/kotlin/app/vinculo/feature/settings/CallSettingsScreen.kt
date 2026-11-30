package app.vinculo.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SensorOccupied
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.calls.CallDiagnostics
import app.vinculo.core.calls.CallUi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.BugReport
import app.vinculo.core.calls.DialerRole
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.data.ToneKind
import app.vinculo.core.designsystem.component.NexoraScreen
import app.vinculo.core.designsystem.component.SectionCard

private val AcceptDot = Color(0xFF2EB872)
private val DeclineDot = Color(0xFFE5484D)

/** Ajustes de llamadas: visualización de llamadas entrantes, tono, vibración y más. */
@Composable
fun CallSettingsRoute(
    viewModel: SoundsViewModel,
    onBack: () -> Unit,
    onOpenTone: (ToneKind) -> Unit,
    onOpenMyNumbers: () -> Unit,
    onOpenServiceCodes: () -> Unit = {},
) {
    val s by viewModel.appSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Se vuelven a comprobar al volver de Ajustes de Android.
    var canOverlay by remember { mutableStateOf(CallUi.canDrawOverlays(context)) }
    var isDialer by remember { mutableStateOf(DialerRole.isHeld(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canOverlay = CallUi.canDrawOverlays(context)
        isDialer = DialerRole.isHeld(context)
    }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDialer = DialerRole.isHeld(context) }
    var editReplies by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    val notificationManager = remember { context.getSystemService(android.app.NotificationManager::class.java) }
    var policyAccess by remember { mutableStateOf(notificationManager?.isNotificationPolicyAccessGranted == true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { policyAccess = notificationManager?.isNotificationPolicyAccessGranted == true }

    NexoraScreen(
        title = stringResource(R.string.cs_title),
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.st_back)) } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!isDialer) {
                item {
                    NoticeBox(
                        stringResource(R.string.cs_not_dialer),
                        stringResource(R.string.cs_make_dialer),
                    ) { runCatching { roleRequest.launch(DialerRole.requestIntent(context)) } }
                }
            }
            item {
                SectionCard(stringResource(R.string.cs_incoming_display)) {
                    Text(
                        stringResource(R.string.cs_incoming_display_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IncomingCallStyle.entries.forEach { style ->
                            StyleOption(style, selected = s.incomingCallStyle == style, modifier = Modifier.weight(1f)) { viewModel.setStyle(style) }
                        }
                    }
                    Text(
                        stringResource(
                            when (s.incomingCallStyle) {
                                IncomingCallStyle.FullScreen -> R.string.cs_full_desc
                                IncomingCallStyle.Popup -> R.string.cs_popup_desc
                                IncomingCallStyle.Mini -> R.string.cs_mini_desc
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                    )
                    if (s.incomingCallStyle != IncomingCallStyle.FullScreen && !canOverlay) {
                        NoticeBox(stringResource(R.string.cs_overlay_needed), stringResource(R.string.cs_overlay_allow), Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)),
                                )
                            }
                        }
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.cs_ring_section)) {
                    SettingRow(Icons.Rounded.MusicNote, stringResource(R.string.cs_ringtone), viewModel.toneTitle(ToneKind.Call, s) ?: stringResource(R.string.tn_default)) {
                        onOpenTone(ToneKind.Call)
                    }
                    SettingSwitch(Icons.AutoMirrored.Rounded.VolumeUp, R.string.cs_boost, R.string.cs_boost_hint, s.ringVolumeBoost, viewModel::setRingBoost)
                    if (s.ringVolumeBoost && !policyAccess) {
                        NoticeBox(stringResource(R.string.cs_boost_silent), stringResource(R.string.cs_overlay_allow), Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                        }
                    }
                    if (s.ringVolumeBoost) {
                        var level by remember(s.ringVolumeLevel) { mutableFloatStateOf(s.ringVolumeLevel.toFloat()) }
                        Column(Modifier.padding(start = 72.dp, end = 24.dp, bottom = 8.dp)) {
                            Text(stringResource(R.string.cs_boost_level, level.toInt()), style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = level,
                                onValueChange = { level = it },
                                onValueChangeFinished = { viewModel.setRingLevel(level.toInt()) },
                                valueRange = 10f..100f,
                                steps = 8,
                            )
                        }
                    }
                    SettingSwitch(Icons.Rounded.Vibration, R.string.cs_vibrate, R.string.cs_vibrate_hint, s.vibrateOnRing, viewModel::setVibrate)
                    if (s.vibrateOnRing) {
                        SettingSwitch(Icons.Rounded.Vibration, R.string.cs_strong_vibration, R.string.cs_strong_vibration_hint, s.strongVibration, viewModel::setStrongVibration)
                    }
                    SettingRow(Icons.Rounded.NotificationsActive, stringResource(R.string.cs_notifications), stringResource(R.string.cs_notifications_hint)) {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        } else {
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                        }
                        runCatching { context.startActivity(intent) }
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.cs_during)) {
                    SettingSwitch(Icons.Rounded.Layers, R.string.cs_ongoing_capsule, R.string.cs_ongoing_capsule_hint, s.ongoingCapsule, viewModel::setOngoingCapsule)
                    SettingSwitch(Icons.Rounded.SensorOccupied, R.string.cs_proximity, R.string.cs_proximity_hint, s.proximitySensor, viewModel::setProximity)
                    SettingSwitch(Icons.Rounded.Animation, R.string.cs_animations, R.string.cs_animations_hint, s.callAnimations, viewModel::setAnimations)
                    SettingRow(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.cs_replies), stringResource(R.string.cs_replies_hint)) { editReplies = true }
                    SettingRow(Icons.Rounded.BugReport, stringResource(R.string.cs_log), stringResource(R.string.cs_log_hint)) { showLog = true }
                }
            }
            item {
                SectionCard(stringResource(R.string.cs_phone)) {
                    SettingRow(Icons.Rounded.SimCard, stringResource(R.string.mn_title), stringResource(R.string.mn_hint), onOpenMyNumbers)
                    SettingRow(Icons.Rounded.Dialpad, stringResource(R.string.sc_title), stringResource(R.string.sc_hint), onOpenServiceCodes)
                    SettingRow(
                        Icons.Rounded.PhoneAndroid,
                        stringResource(R.string.cs_default_app),
                        stringResource(if (isDialer) R.string.cs_default_yes else R.string.cs_default_no),
                    ) {
                        if (isDialer) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                        } else {
                            runCatching { roleRequest.launch(DialerRole.requestIntent(context)) }
                        }
                    }
                    SettingRow(
                        Icons.Rounded.Layers,
                        stringResource(R.string.cs_overlay),
                        stringResource(if (canOverlay) R.string.cs_overlay_on else R.string.cs_overlay_off),
                    ) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))) }
                    }
                }
            }
        }
    }

    if (showLog) {
        val log = remember { CallDiagnostics.last(context).ifBlank { CallUi.traceText() } }
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text(stringResource(R.string.cs_log)) },
            text = {
                Text(
                    log.ifBlank { stringResource(R.string.cs_log_empty) }.replace(" | ", "\n"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log)
                    runCatching { context.startActivity(Intent.createChooser(send, null)) }
                }) { Text(stringResource(R.string.cs_log_share)) }
            },
            dismissButton = { TextButton(onClick = { showLog = false }) { Text(stringResource(R.string.st_close)) } },
        )
    }

    if (editReplies) {
        QuickRepliesDialog(
            initial = s.callQuickReplies.ifEmpty {
                listOf(
                    stringResource(R.string.cs_reply_1), stringResource(R.string.cs_reply_2),
                    stringResource(R.string.cs_reply_3), stringResource(R.string.cs_reply_4),
                )
            },
            onDismiss = { editReplies = false },
            onSave = { viewModel.setQuickReplies(it); editReplies = false },
        )
    }
}

@Composable
internal fun NoticeBox(text: String, action: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            TextButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) { Text(action) }
        }
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
    )
}

@Composable
private fun SettingSwitch(icon: ImageVector, title: Int, hint: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(hint)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}

/** Tarjeta de un estilo con su dibujo, nombre y botón de selección. */
@Composable
private fun StyleOption(style: IncomingCallStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val border by animateColorAsState(if (selected) primary else MaterialTheme.colorScheme.outlineVariant, label = "borde")
    val width by animateDpAsState(if (selected) 2.dp else 1.dp, label = "grosor")
    val label = stringResource(
        when (style) {
            IncomingCallStyle.FullScreen -> R.string.cs_full
            IncomingCallStyle.Popup -> R.string.cs_popup
            IncomingCallStyle.Mini -> R.string.cs_mini
        },
    )
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent,
        border = BorderStroke(width, border),
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val surface = MaterialTheme.colorScheme.surfaceContainerHighest
            val outline = MaterialTheme.colorScheme.outline
            val ink = MaterialTheme.colorScheme.onSurfaceVariant
            Canvas(Modifier.fillMaxWidth(0.82f).aspectRatio(0.56f)) { drawPreview(style, surface, outline, ink, primary) }
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
            RadioButton(selected = selected, onClick = null)
        }
    }
}

/** Ilustración propia de cada estilo: un teléfono esquemático con la llamada. */
private fun DrawScope.drawPreview(style: IncomingCallStyle, surface: Color, outline: Color, ink: Color, primary: Color) {
    val r = size.width * 0.14f
    drawRoundRect(surface, cornerRadius = CornerRadius(r, r))
    drawRoundRect(outline.copy(alpha = 0.6f), cornerRadius = CornerRadius(r, r), style = Stroke(1.5.dp.toPx()))
    val w = size.width
    val h = size.height
    val dot = w * 0.07f
    fun lines(top: Float, count: Int) {
        repeat(count) { i ->
            drawRoundRect(ink.copy(alpha = 0.18f), Offset(w * 0.14f, top + i * h * 0.07f), Size(w * (0.72f - (i % 2) * 0.2f), h * 0.03f), CornerRadius(8f, 8f))
        }
    }
    when (style) {
        IncomingCallStyle.FullScreen -> {
            drawRoundRect(primary.copy(alpha = 0.18f), cornerRadius = CornerRadius(r, r))
            drawCircle(primary.copy(alpha = 0.55f), radius = w * 0.16f, center = Offset(w / 2, h * 0.36f))
            drawRoundRect(ink.copy(alpha = 0.35f), Offset(w * 0.28f, h * 0.18f), Size(w * 0.44f, h * 0.025f), CornerRadius(6f, 6f))
            drawCircle(AcceptDot, radius = dot * 1.3f, center = Offset(w * 0.28f, h * 0.84f))
            drawCircle(DeclineDot, radius = dot * 1.3f, center = Offset(w * 0.72f, h * 0.84f))
        }
        IncomingCallStyle.Popup -> {
            lines(h * 0.42f, 5)
            val top = h * 0.06f
            drawRoundRect(primary.copy(alpha = 0.22f), Offset(w * 0.07f, top), Size(w * 0.86f, h * 0.24f), CornerRadius(r * 0.7f, r * 0.7f))
            drawCircle(primary.copy(alpha = 0.6f), radius = w * 0.07f, center = Offset(w * 0.2f, top + h * 0.075f))
            drawRoundRect(ink.copy(alpha = 0.35f), Offset(w * 0.32f, top + h * 0.06f), Size(w * 0.45f, h * 0.025f), CornerRadius(6f, 6f))
            drawCircle(AcceptDot, radius = dot, center = Offset(w * 0.66f, top + h * 0.175f))
            drawCircle(DeclineDot, radius = dot, center = Offset(w * 0.82f, top + h * 0.175f))
        }
        IncomingCallStyle.Mini -> {
            lines(h * 0.22f, 8)
            val top = h * 0.05f
            drawRoundRect(primary.copy(alpha = 0.28f), Offset(w * 0.2f, top), Size(w * 0.6f, h * 0.075f), CornerRadius(h, h))
            drawCircle(primary.copy(alpha = 0.7f), radius = h * 0.025f, center = Offset(w * 0.29f, top + h * 0.0375f))
            drawCircle(AcceptDot, radius = h * 0.022f, center = Offset(w * 0.6f, top + h * 0.0375f))
            drawCircle(DeclineDot, radius = h * 0.022f, center = Offset(w * 0.71f, top + h * 0.0375f))
        }
    }
}

/** Editar las respuestas por SMS al rechazar una llamada. */
@Composable
private fun QuickRepliesDialog(initial: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val items = remember { mutableStateListOf(*Array(4) { initial.getOrElse(it) { "" } }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cs_replies)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEachIndexed { i, text ->
                    OutlinedTextField(
                        value = text,
                        onValueChange = { items[i] = it.take(160) },
                        label = { Text(stringResource(R.string.cs_reply_n, i + 1)) },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(items.filter(String::isNotBlank)) }) { Text(stringResource(R.string.tn_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) } },
    )
}
