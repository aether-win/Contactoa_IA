package app.vinculo.feature.editor

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import app.vinculo.core.model.PhoneNumbers
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.BitmapFactory
import app.vinculo.core.designsystem.component.SectionCard
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.FieldLabel
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorRoute(viewModel: EditorViewModel, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDiscard by remember { mutableStateOf(false) }
    var moreName by remember { mutableStateOf(false) }
    var photoMenu by remember { mutableStateOf(false) }
    var datePickerFor by remember { mutableStateOf<Int?>(null) }
    var duplicate by remember { mutableStateOf<EditorEvent.Duplicate?>(null) }
    var moreInfo by remember { mutableStateOf<Boolean?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::setPhoto)
    }
    val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.save() else Toast.makeText(context, R.string.e_no_permission, Toast.LENGTH_SHORT).show()
    }
    val save: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.save() else writePermission.launch(Manifest.permission.WRITE_CONTACTS)
    }
    val close: () -> Unit = { if (state.dirty) { confirmDiscard = true } else { onClose() } }
    BackHandler(onBack = close)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { e ->
            when (e) {
                is EditorEvent.Saved -> onSaved(e.contactId)
                is EditorEvent.Failed -> Toast.makeText(context, context.getString(R.string.e_failed, e.reason), Toast.LENGTH_LONG).show()
                EditorEvent.Empty -> Toast.makeText(context, R.string.e_empty, Toast.LENGTH_SHORT).show()
                is EditorEvent.Duplicate -> duplicate = e
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.e_new else R.string.e_edit)) },
                navigationIcon = { IconButton(onClick = close) { Icon(Icons.Rounded.Close, stringResource(R.string.e_close)) } },
                actions = {
                    if (state.saving) {
                        CircularProgressIndicator(Modifier.size(24.dp).padding(end = 8.dp), strokeWidth = 2.dp)
                    } else {
                        Button(onClick = save, modifier = Modifier.padding(end = 8.dp).testTag("guardar_contacto")) { Text(stringResource(R.string.e_save)) }
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val d = state.draft
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val photo = d.effectivePhoto
                    val bitmap = remember(photo) { photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
                    val primary = MaterialTheme.colorScheme.primary
                    val tertiary = MaterialTheme.colorScheme.tertiary
                    Box {
                        // Anillo en degradado de Nexora alrededor de la foto.
                        Box(
                            Modifier.size(128.dp).clip(CircleShape)
                                .background(Brush.sweepGradient(listOf(primary, tertiary, primary)))
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable { photoMenu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (bitmap != null) {
                                Image(bitmap, stringResource(R.string.e_photo), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Icon(Icons.Rounded.AddAPhoto, stringResource(R.string.e_photo_pick), modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        DropdownMenu(expanded = photoMenu, onDismissRequest = { photoMenu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.e_photo_pick)) }, onClick = {
                                photoMenu = false
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                            if (d.effectivePhoto != null) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.e_photo_remove)) }, onClick = { photoMenu = false; viewModel.removePhoto() })
                            }
                        }
                    }
                    TextButton(onClick = { photoMenu = true }) {
                        Text(stringResource(if (d.effectivePhoto != null) R.string.e_photo_change else R.string.e_photo_add))
                    }
                }
            }
            if (state.isNew && state.accounts.size > 1) {
                item { AccountPicker(state.accounts, d.account, viewModel::setAccount) }
            }
            item {
                SectionCard(stringResource(R.string.e_name_section)) {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextInput(d.given, { viewModel.setName(given = it) }, R.string.e_given, capitalize = true)
                        TextInput(d.family, { viewModel.setName(family = it) }, R.string.e_family, capitalize = true)
                        TextButton(onClick = { moreName = !moreName }) {
                            Icon(if (moreName) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                            Text(stringResource(R.string.e_more_name))
                        }
                        AnimatedVisibility(moreName) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextInput(d.prefix, { viewModel.setName(prefix = it) }, R.string.e_prefix, capitalize = true)
                                TextInput(d.middle, { viewModel.setName(middle = it) }, R.string.e_middle, capitalize = true)
                                TextInput(d.suffix, { viewModel.setName(suffix = it) }, R.string.e_suffix)
                                TextInput(d.nickname, viewModel::setNickname, R.string.e_nickname, capitalize = true)
                            }
                        }
                    }
                }
            }
            item { PhoneSection(viewModel, d.phones) }
            item { FieldSection(viewModel, FieldKind.Email, d.emails, R.string.e_emails, R.string.e_email, R.string.e_add_email, KeyboardType.Email) }
            item {
                // «Más información»: abierta si el contacto ya tiene alguno de estos datos.
                val hasMore = d.company.isNotBlank() || d.title.isNotBlank() || d.addresses.isNotEmpty() ||
                    d.websites.isNotEmpty() || d.events.isNotEmpty() || d.note.isNotBlank()
                val open = moreInfo ?: hasMore
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { moreInfo = !open },
                ) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.e_more_info), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                }
            }
            if (moreInfo ?: (d.company.isNotBlank() || d.title.isNotBlank() || d.addresses.isNotEmpty() || d.websites.isNotEmpty() || d.events.isNotEmpty() || d.note.isNotBlank())) {
                item {
                    SectionCard(stringResource(R.string.e_work)) {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextInput(d.company, viewModel::setCompany, R.string.e_company, capitalize = true)
                            TextInput(d.title, viewModel::setTitle, R.string.e_title, capitalize = true)
                        }
                    }
                }
                item { FieldSection(viewModel, FieldKind.Address, d.addresses, R.string.e_addresses, R.string.e_address, R.string.e_add_address) }
                item { FieldSection(viewModel, FieldKind.Website, d.websites, R.string.e_websites, R.string.e_website, R.string.e_add_website, KeyboardType.Uri) }
                item {
                    FieldSection(
                        viewModel, FieldKind.Event, d.events, R.string.e_events, R.string.e_event, R.string.e_add_event,
                        onPickDate = { datePickerFor = it },
                    )
                }
                item {
                    SectionCard(stringResource(R.string.e_note)) {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            OutlinedTextField(
                                value = d.note, onValueChange = viewModel::setNote, modifier = Modifier.fillMaxWidth(),
                                minLines = 2, label = { Text(stringResource(R.string.e_note)) },
                            )
                        }
                    }
                }
            }
        }
    }

    duplicate?.let { dup ->
        AlertDialog(
            onDismissRequest = { duplicate = null },
            title = { Text(stringResource(R.string.e_dup_title)) },
            text = { Text(stringResource(R.string.e_dup_message, dup.name, PhoneNumbers.display(dup.number))) },
            confirmButton = {
                TextButton(onClick = { duplicate = null; viewModel.save(force = true) }) { Text(stringResource(R.string.e_dup_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { duplicate = null }) { Text(stringResource(R.string.e_cancel)) }
                    TextButton(onClick = { duplicate = null; onSaved(dup.contactId) }) { Text(stringResource(R.string.e_dup_open)) }
                }
            },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.e_discard_title)) },
            text = { Text(stringResource(R.string.e_discard_message)) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onClose() }) { Text(stringResource(R.string.e_discard)) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.e_keep_editing)) } },
        )
    }

    datePickerFor?.let { index ->
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { datePickerFor = null },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.updateField(FieldKind.Event, index, value = date.toString())
                    }
                    datePickerFor = null
                }) { Text(stringResource(R.string.e_ok)) }
            },
            dismissButton = { TextButton(onClick = { datePickerFor = null }) { Text(stringResource(R.string.e_cancel)) } },
        ) { DatePicker(state = dateState) }
    }
}

@Composable
private fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    capitalize: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = keyboard != KeyboardType.Text || capitalize,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
        ),
    )
}

@Composable
private fun FieldSection(
    viewModel: EditorViewModel,
    kind: FieldKind,
    items: List<app.vinculo.core.model.DraftField>,
    title: Int,
    hint: Int,
    addLabel: Int,
    keyboard: KeyboardType = KeyboardType.Text,
    onPickDate: ((Int) -> Unit)? = null,
) {
    SectionCard(stringResource(title)) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { index, field ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = field.value,
                        onValueChange = { viewModel.updateField(kind, index, value = it) },
                        label = { Text(stringResource(hint)) },
                        singleLine = kind != FieldKind.Address,
                        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                        modifier = Modifier.weight(1f),
                        trailingIcon = if (onPickDate != null) {
                            { IconButton(onClick = { onPickDate(index) }) { Icon(Icons.Rounded.Event, stringResource(R.string.e_pick_date)) } }
                        } else null,
                    )
                    IconButton(onClick = { viewModel.removeField(kind, index) }) {
                        Icon(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.e_remove))
                    }
                }
                LabelChooser(kind, field.label) { viewModel.updateField(kind, index, label = it) }
            }
            TextButton(onClick = { viewModel.addField(kind) }) {
                Icon(Icons.Rounded.Add, null)
                Text(stringResource(addLabel))
            }
        }
    }
}

/** Teléfonos con selector de país, formato automático y validación (libphonenumber). */
@Composable
private fun PhoneSection(viewModel: EditorViewModel, items: List<app.vinculo.core.model.DraftField>) {
    SectionCard(stringResource(R.string.e_phones)) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEachIndexed { index, field ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    InternationalPhoneField(
                        value = field.value,
                        onValueChange = { viewModel.updateField(FieldKind.Phone, index, value = it) },
                        label = stringResource(R.string.e_phone),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.removeField(FieldKind.Phone, index) }, modifier = Modifier.padding(top = 8.dp)) {
                        Icon(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.e_remove))
                    }
                }
                LabelChooser(FieldKind.Phone, field.label) { viewModel.updateField(FieldKind.Phone, index, label = it) }
            }
            TextButton(onClick = { viewModel.addField(FieldKind.Phone) }) {
                Icon(Icons.Rounded.Add, null)
                Text(stringResource(R.string.e_add_phone))
            }
        }
    }
}

@Composable
private fun LabelChooser(kind: FieldKind, current: FieldLabel, onChange: (FieldLabel) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val options = when (kind) {
        FieldKind.Phone -> listOf(FieldLabel.Mobile, FieldLabel.Home, FieldLabel.Work, FieldLabel.Main, FieldLabel.Fax, FieldLabel.Other)
        FieldKind.Email, FieldKind.Address -> listOf(FieldLabel.Home, FieldLabel.Work, FieldLabel.Other)
        FieldKind.Website -> listOf(FieldLabel.Home, FieldLabel.Work, FieldLabel.Other)
        FieldKind.Event -> listOf(FieldLabel.Birthday, FieldLabel.Anniversary, FieldLabel.Other)
    }
    Box {
        AssistChip(onClick = { open = true }, label = { Text(labelText(current)) }, trailingIcon = { Icon(Icons.Rounded.ExpandMore, null) })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(labelText(option)) }, onClick = { open = false; onChange(option) })
            }
        }
    }
}

@Composable
private fun AccountPicker(accounts: List<AccountRef>, current: AccountRef, onChange: (AccountRef) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SectionCard(stringResource(R.string.e_save_in)) {
        Box(Modifier.padding(horizontal = 16.dp)) {
            AssistChip(onClick = { open = true }, label = { Text(accountText(current)) }, trailingIcon = { Icon(Icons.Rounded.ExpandMore, null) })
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                accounts.forEach { a ->
                    DropdownMenuItem(text = { Text(accountText(a)) }, onClick = { open = false; onChange(a) })
                }
            }
        }
    }
}

@Composable
internal fun accountText(a: AccountRef): String = when {
    a.isLocal -> stringResource(R.string.e_account_local)
    a.type == "com.google" -> "Google · ${a.name}"
    else -> listOfNotNull(a.name, a.type?.substringAfterLast('.')).joinToString(" · ")
}

@Composable
internal fun labelText(label: FieldLabel): String = when (label) {
    FieldLabel.Mobile -> stringResource(R.string.label_mobile)
    FieldLabel.Home -> stringResource(R.string.label_home)
    FieldLabel.Work -> stringResource(R.string.label_work)
    FieldLabel.Main -> stringResource(R.string.label_main)
    FieldLabel.Fax -> stringResource(R.string.label_fax)
    FieldLabel.Birthday -> stringResource(R.string.label_birthday)
    FieldLabel.Anniversary -> stringResource(R.string.label_anniversary)
    FieldLabel.Other -> stringResource(R.string.label_other)
    is FieldLabel.Custom -> label.text
}
