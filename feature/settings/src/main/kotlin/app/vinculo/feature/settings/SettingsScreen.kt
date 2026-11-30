package app.vinculo.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import app.vinculo.core.designsystem.component.NexoraScreen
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.data.Palette
import app.vinculo.core.data.ThemeMode
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.designsystem.component.SectionCard
import app.vinculo.core.model.AccountRef
import java.time.LocalDate

private val swatches = mapOf(
    Palette.Nocturno to Color(0xFF2457D6),
    Palette.Turquesa to Color(0xFF00796B),
    Palette.Indigo to Color(0xFF4553B5),
    Palette.Coral to Color(0xFFB3412E),
)

@Composable
private fun messageText(m: SettingsMessage): String = when (m) {
    is SettingsMessage.Imported -> stringResource(R.string.st_imported, m.count)
    is SettingsMessage.Exported -> stringResource(R.string.st_exported, m.count)
    SettingsMessage.EmptyFile -> stringResource(R.string.st_no_contacts_in_file)
    SettingsMessage.Merged -> stringResource(R.string.st_merged)
    is SettingsMessage.Failed -> stringResource(R.string.st_failed, m.reason)
}

/** Pantalla de ajustes compartida por Contactos, Teléfono y Mensajes. */
@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    versionName: String,
    onOpenMessagingSettings: () -> Unit,
    onOpenGroups: () -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenCallSettings: () -> Unit = {},
    onOpenMessageTone: () -> Unit = {},
    onOpenMyNumbers: () -> Unit = {},
    onOpenServiceCodes: () -> Unit = {},
    /** .vcf recibido desde otra app, para importar directamente. */
    importUri: android.net.Uri? = null,
) {
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val pending by viewModel.pendingImport.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showLicenses by remember { mutableStateOf(false) }
    var lastMessage by remember { mutableStateOf<SettingsMessage?>(null) }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::readImport) }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri -> uri?.let(viewModel::export) }
    var pendingAccount by remember { mutableStateOf<AccountRef?>(null) }
    val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val account = pendingAccount
        if (ok && account != null) viewModel.confirmImport(account)
        else Toast.makeText(context, R.string.st_no_permission, Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(importUri) { importUri?.let(viewModel::readImport) }
    LaunchedEffect(viewModel) { viewModel.messages.collect { lastMessage = it } }
    lastMessage?.let { m ->
        val text = messageText(m)
        LaunchedEffect(m) { Toast.makeText(context, text, Toast.LENGTH_LONG).show(); lastMessage = null }
    }

    // Cabecera grande de Nexora (se pliega al desplazar).
    NexoraScreen(title = stringResource(R.string.st_title)) { screenPadding ->
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(screenPadding),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        progress?.let { done ->
            item {
                Column {
                    Text(stringResource(R.string.st_importing, done))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.st_appearance)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.st_theme), style = MaterialTheme.typography.labelLarge)
                    val modes = listOf(
                        ThemeMode.System to stringResource(R.string.st_system),
                        ThemeMode.Light to stringResource(R.string.st_light),
                        ThemeMode.Dark to stringResource(R.string.st_dark),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                    Text(stringResource(R.string.st_palette), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Palette.entries.forEach { p ->
                            val selected = settings.palette == p && !settings.dynamicColor
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(
                                    onClick = { viewModel.setPalette(p) },
                                    shape = CircleShape,
                                    color = swatches.getValue(p),
                                    border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    if (selected) Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, null, tint = Color.White) }
                                }
                                Text(
                                    stringResource(
                                        when (p) { Palette.Nocturno -> R.string.st_nocturno; Palette.Turquesa -> R.string.st_turquesa; Palette.Indigo -> R.string.st_indigo; Palette.Coral -> R.string.st_coral },
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Toggle(Icons.Rounded.Wallpaper, R.string.st_dynamic, R.string.st_dynamic_hint, settings.dynamicColor, viewModel::setDynamic)
                }
                Toggle(Icons.Rounded.Contrast, R.string.st_amoled, R.string.st_amoled_hint, settings.amoled, viewModel::setAmoled)
            }
        }
        item {
            SectionCard(stringResource(R.string.st_contacts)) {
                Action(Icons.Rounded.Download, R.string.st_import, R.string.st_import_hint) { importPicker.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "*/*")) }
                Action(Icons.Rounded.Upload, R.string.st_export, R.string.st_export_hint) { exportPicker.launch("contactos-${LocalDate.now()}.vcf") }
                Action(Icons.AutoMirrored.Rounded.MergeType, R.string.st_duplicates, R.string.st_duplicates_hint, onOpenDuplicates)
                Action(Icons.Rounded.Groups, R.string.st_groups, R.string.st_groups_hint, onOpenGroups)
            }
        }
        item {
            SectionCard(stringResource(R.string.st_messages)) {
                Action(Icons.AutoMirrored.Rounded.Chat, R.string.st_messages_settings, R.string.st_messages_hint, onOpenMessagingSettings)
                Action(Icons.Rounded.MusicNote, R.string.st_message_tone, null, onOpenMessageTone)
            }
        }
        item {
            SectionCard(stringResource(R.string.st_phone)) {
                Action(Icons.Rounded.PhoneInTalk, R.string.st_calls_settings, R.string.st_calls_settings_hint, onOpenCallSettings)
                Action(Icons.Rounded.SimCard, R.string.mn_title, R.string.mn_hint, onOpenMyNumbers)
                Action(Icons.Rounded.Dialpad, R.string.sc_title, R.string.sc_hint, onOpenServiceCodes)
                Toggle(Icons.Rounded.Call, R.string.st_direct_call, R.string.st_direct_call_hint, settings.directCall, viewModel::setDirectCall)
            }
        }
        item {
            SectionCard(stringResource(R.string.st_about)) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Rounded.Info, null) },
                    headlineContent = { Text("Nexora · " + stringResource(R.string.st_version, versionName)) },
                    supportingContent = { Text(stringResource(R.string.st_privacy)) },
                )
                Action(Icons.Rounded.Gavel, R.string.st_licenses, null) { showLicenses = true }
            }
        }
    }
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(stringResource(R.string.st_licenses)) },
            text = { Text(stringResource(R.string.st_licenses_text)) },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text(stringResource(R.string.st_close)) } },
        )
    }

    pending?.let { p ->
        AlertDialog(
            onDismissRequest = viewModel::cancelImport,
            title = { Text(stringResource(R.string.st_import_to, p.drafts.size)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.st_import_sim_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    p.accounts.forEach { a ->
                        ListItem(
                            modifier = Modifier.clickable {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (granted) viewModel.confirmImport(a) else {
                                    pendingAccount = a
                                    writePermission.launch(Manifest.permission.WRITE_CONTACTS)
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = {
                                Text(
                                    when {
                                        a.isLocal -> stringResource(R.string.st_account_local)
                                        a.type == "com.google" -> "Google · ${a.name}"
                                        else -> listOfNotNull(a.name, a.type?.substringAfterLast('.')).joinToString(" · ")
                                    },
                                )
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = viewModel::cancelImport) { Text(stringResource(R.string.st_cancel)) } },
        )
    }
}

@Composable
private fun Toggle(icon: ImageVector, title: Int, hint: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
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
private fun Action(icon: ImageVector, title: Int, hint: Int?, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = if (hint != null) { { Text(stringResource(hint)) } } else null,
    )
}

/** Lista de posibles duplicados con botón para unirlos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesRoute(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val groups by viewModel.duplicates.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.findDuplicates() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.st_duplicates)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.st_back)) } },
            )
        },
    ) { padding ->
        val list = groups
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Check,
                title = stringResource(R.string.st_dup_empty_title),
                message = stringResource(R.string.st_dup_empty_message),
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "explicacion") {
                    Text(
                        stringResource(R.string.st_dup_explain),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(list, key = { g -> g.joinToString { it.id.toString() } }) { group ->
                    SectionCard(stringResource(R.string.st_dup_reason)) {
                        group.forEach { c ->
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { Icon(Icons.Rounded.ContentCopy, null) },
                                headlineContent = { Text(c.name) },
                                supportingContent = { Text((c.phones + c.emails).take(3).joinToString(" · ")) },
                            )
                        }
                        Row(Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { viewModel.merge(group) }) { Text(stringResource(R.string.st_merge)) }
                        }
                    }
                }
            }
        }
    }
}
