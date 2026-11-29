package app.vinculo.feature.messaging.settings

import app.vinculo.core.designsystem.component.NexoraScreen
import androidx.compose.material3.ScaffoldDefaults
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Password
import app.vinculo.core.messaging.otp.OtpListenerStatus
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.AppSettingsAlt
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.vinculo.core.messaging.scheduling.ExactSchedule
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.designsystem.component.SectionCard
import app.vinculo.feature.messaging.R
import app.vinculo.feature.messaging.common.DeviceAuth
import java.time.LocalDate

private enum class PasswordFor { Export, Restore }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagingSettingsRoute(
    viewModel: MessagingSettingsViewModel,
    onBack: () -> Unit,
    onOpenTone: () -> Unit = {},
    /** Ajustes de Android de «Acceso a notificaciones» (códigos de otras apps). */
    onOpenOtpAccess: () -> Unit = {},
) {
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val replies by viewModel.quickReplies.collectAsStateWithLifecycle()
    val blocked by viewModel.blocked.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var newReply by remember { mutableStateOf("") }
    var newBlocked by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var passwordFor by remember { mutableStateOf<PasswordFor?>(null) }
    var editingNumber by remember { mutableStateOf(false) }
    // Estado del funcionamiento en segundo plano; se vuelve a leer al volver de los ajustes del sistema.
    var batteryFree by remember { mutableStateOf(ignoresBatteryOptimizations(context)) }
    var exactAlarms by remember { mutableStateOf(ExactSchedule.canUseExact(context)) }
    var listenerOn by remember { mutableStateOf(OtpListenerStatus.isEnabled(context)) }
    val toneName = remember(settings.messageTone, settings.customTones) {
        app.vinculo.core.data.Tones(context).titleOf(settings.messageTone, app.vinculo.core.data.ToneKind.Message, settings.customTones)
    }
    LifecycleResumeEffect(Unit) {
        listenerOn = OtpListenerStatus.isEnabled(context)
        batteryFree = ignoresBatteryOptimizations(context)
        exactAlarms = ExactSchedule.canUseExact(context)
        onPauseOrDispose { }
    }
    var numberDraft by remember { mutableStateOf("") }
    // «Leer de la SIM»: el permiso del número se pide solo aquí, cuando el usuario lo pide.
    val numberPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.detectOwnNumber()
    }
    LaunchedEffect(viewModel) {
        viewModel.detectedNumber.collect { found ->
            if (found != null) numberDraft = found
            else Toast.makeText(context, R.string.m_my_number_not_found, Toast.LENGTH_LONG).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) { pendingUri = uri; passwordFor = PasswordFor.Export }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pendingUri = uri; passwordFor = PasswordFor.Restore }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { e ->
            val text = when (e) {
                is SettingsEvent.Exported -> context.getString(R.string.s_exported, e.count) +
                    if (e.omittedAttachments > 0) "\n" + context.getString(R.string.s_exported_omitted, e.omittedAttachments) else ""
                is SettingsEvent.Restored -> context.getString(R.string.s_restored, e.count)
                SettingsEvent.WrongPassword -> context.getString(R.string.s_wrong_password)
                is SettingsEvent.Failed -> context.getString(R.string.s_failed, e.reason)
            }
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }

    // Cabecera de Nexora que se pliega al desplazar (barra de sistema incluida en el contenido).
    NexoraScreen(
        title = stringResource(R.string.s_title),
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.m_back)) } },
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            item {
                SectionCard(stringResource(R.string.s_section_general)) {
                    ToggleRow(Icons.Rounded.MarkEmailRead, R.string.s_delivery, R.string.s_delivery_hint, settings.deliveryReports, viewModel::setDeliveryReports)
                    ToggleRow(Icons.Rounded.Notifications, R.string.s_preview, R.string.s_preview_hint, settings.notificationPreview, viewModel::setPreview)
                    ToggleRow(Icons.Rounded.Fingerprint, R.string.s_lock, R.string.s_lock_hint, settings.lockMessaging) { on ->
                        if (on && !DeviceAuth.isAvailable(context)) {
                            Toast.makeText(context, R.string.m_lock_unavailable, Toast.LENGTH_LONG).show()
                        } else viewModel.setLock(on)
                    }
                    ListItem(
                        modifier = Modifier.clickable { numberDraft = settings.myNumber; editingNumber = true },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Rounded.Phone, null) },
                        headlineContent = { Text(stringResource(R.string.m_my_number)) },
                        supportingContent = {
                            Text(settings.myNumber.ifBlank { stringResource(R.string.m_my_number_empty) } + "\n" + stringResource(R.string.m_my_number_hint))
                        },
                    )
                }
            }
            item {
                SectionCard(stringResource(R.string.s_sound_codes)) {
                    ListItem(
                        modifier = Modifier.clickable(onClick = onOpenTone),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Rounded.MusicNote, null) },
                        headlineContent = { Text(stringResource(R.string.s_tone)) },
                        supportingContent = {
                            Text(
                                when {
                                    settings.messageTone == app.vinculo.core.data.AppSettings.SILENT_TONE -> stringResource(R.string.s_tone_silent)
                                    toneName != null -> toneName
                                    else -> stringResource(R.string.s_tone_default)
                                },
                            )
                        },
                    )
                    ToggleRow(Icons.Rounded.Password, R.string.s_otp, R.string.s_otp_hint, settings.otpDetection, viewModel::setOtpDetection)
                    ListItem(
                        modifier = Modifier.clickable(onClick = onOpenOtpAccess),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Rounded.Apps, null) },
                        headlineContent = { Text(stringResource(R.string.s_otp_others)) },
                        supportingContent = {
                            Text(stringResource(if (listenerOn) R.string.s_otp_others_on else R.string.s_otp_others_off) + "\n" + stringResource(R.string.s_otp_others_hint))
                        },
                        trailingContent = if (listenerOn) {
                            { Switch(checked = settings.otpOtherApps, onCheckedChange = viewModel::setOtpOtherApps) }
                        } else null,
                    )
                }
            }
            item {
                SectionCard(stringResource(R.string.s_background)) {
                    Text(
                        stringResource(R.string.s_background_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    StatusRow(
                        Icons.Rounded.BatteryChargingFull, R.string.s_battery,
                        if (batteryFree) R.string.s_status_on else R.string.s_battery_off,
                    ) { openBatterySettings(context, batteryFree) }
                    StatusRow(
                        Icons.Rounded.Alarm, R.string.s_exact,
                        if (exactAlarms) R.string.s_status_on else R.string.s_exact_off,
                    ) { openExactAlarmSettings(context) }
                    StatusRow(Icons.Rounded.AppSettingsAlt, R.string.s_app_settings, R.string.s_app_settings_hint) {
                        openAppSettings(context)
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.m_quick_replies)) {
                    replies.forEach { reply ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(reply.text) },
                            trailingContent = {
                                IconButton(onClick = { viewModel.deleteQuickReply(reply) }) { Icon(Icons.Rounded.Close, stringResource(R.string.m_remove)) }
                            },
                        )
                    }
                    AddRow(newReply, { newReply = it }, R.string.s_new_reply) { viewModel.addQuickReply(newReply); newReply = "" }
                }
            }
            item {
                SectionCard(stringResource(R.string.s_blocked)) {
                    if (blocked.isEmpty()) {
                        Text(
                            stringResource(R.string.s_blocked_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    blocked.forEach { number ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Rounded.Block, null) },
                            headlineContent = { Text(number) },
                            trailingContent = { TextButton(onClick = { viewModel.unblock(number) }) { Text(stringResource(R.string.m_unblock)) } },
                        )
                    }
                    AddRow(newBlocked, { newBlocked = it }, R.string.s_block_number, KeyboardType.Phone) {
                        viewModel.block(newBlocked); newBlocked = ""
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.s_backup)) {
                    Text(
                        stringResource(R.string.s_backup_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    ActionRow(Icons.Rounded.Backup, R.string.s_export) { exportLauncher.launch("nexora-sms-${LocalDate.now()}.vbk") }
                    ActionRow(Icons.Rounded.Restore, R.string.s_restore) { restoreLauncher.launch(arrayOf("*/*")) }
                }
            }
        }
    }

    if (editingNumber) {
        AlertDialog(
            onDismissRequest = { editingNumber = false },
            title = { Text(stringResource(R.string.m_my_number)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.m_my_number_hint), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = numberDraft, onValueChange = { numberDraft = it }, singleLine = true,
                        label = { Text(stringResource(R.string.m_my_number)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    )
                    TextButton(onClick = {
                        numberPermission.launch(arrayOf(Manifest.permission.READ_PHONE_NUMBERS, Manifest.permission.READ_PHONE_STATE))
                    }) { Text(stringResource(R.string.m_my_number_detect)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.setMyNumber(numberDraft); editingNumber = false }) { Text(stringResource(R.string.m_save)) }
            },
            dismissButton = { TextButton(onClick = { editingNumber = false }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }

    passwordFor?.let { mode ->
        var password by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        val needsConfirm = mode == PasswordFor.Export
        val valid = password.length >= 6 && (!needsConfirm || password == confirm)
        AlertDialog(
            onDismissRequest = { passwordFor = null },
            title = { Text(stringResource(if (needsConfirm) R.string.s_export else R.string.s_restore)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (needsConfirm) R.string.s_password_new else R.string.s_password_enter))
                    OutlinedTextField(
                        value = password, onValueChange = { password = it }, singleLine = true,
                        label = { Text(stringResource(R.string.s_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (needsConfirm) {
                        OutlinedTextField(
                            value = confirm, onValueChange = { confirm = it }, singleLine = true,
                            label = { Text(stringResource(R.string.s_password_repeat)) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    val uri = pendingUri
                    passwordFor = null
                    if (uri != null) {
                        if (mode == PasswordFor.Export) viewModel.export(uri, password.toCharArray())
                        else viewModel.restore(uri, password.toCharArray())
                    }
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { passwordFor = null }) { Text(stringResource(R.string.m_cancel)) } },
        )
    }
}

@Composable
private fun StatusRow(icon: ImageVector, title: Int, status: Int, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(status)) },
    )
}

private fun ignoresBatteryOptimizations(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

private fun startSafely(context: Context, intent: Intent): Boolean =
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

/** Pide quitar Nexora de la optimización de batería; si ya está, abre la lista general. */
private fun openBatterySettings(context: Context, alreadyFree: Boolean) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    if (alreadyFree || !startSafely(context, direct)) {
        if (!startSafely(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) openAppSettings(context)
    }
}

/** Android 12+: pantalla «Alarmas y recordatorios» de Nexora. Antes no hace falta permiso. */
private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        if (!startSafely(context, intent)) openAppSettings(context)
    }
}

/** Información de la app: batería del fabricante (Samsung «Sin restricciones»), permisos, etc. */
private fun openAppSettings(context: Context) {
    startSafely(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
}

@Composable
private fun ToggleRow(icon: ImageVector, title: Int, hint: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(hint)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}

@Composable
private fun ActionRow(icon: ImageVector, title: Int, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(stringResource(title)) },
    )
}

@Composable
private fun AddRow(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    keyboard: KeyboardType = KeyboardType.Text,
    onAdd: () -> Unit,
) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(stringResource(label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onAdd, enabled = value.isNotBlank()) { Icon(Icons.Rounded.Add, stringResource(R.string.m_add_recipient)) }
    }
}
