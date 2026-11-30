package app.vinculo.feature.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.History
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.ServiceCodeStore
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.data.SimCards
import app.vinculo.core.data.SimLine
import app.vinculo.core.designsystem.component.CodeBadge
import app.vinculo.core.designsystem.component.NexoraScreen
import app.vinculo.core.designsystem.component.SectionCard
import app.vinculo.core.designsystem.component.color
import app.vinculo.core.designsystem.component.label
import app.vinculo.core.designsystem.component.vector
import app.vinculo.core.model.CodeCategory
import app.vinculo.core.model.CodeColor
import app.vinculo.core.model.CodeIcon
import app.vinculo.core.model.CodeKind
import app.vinculo.core.model.MmiClassifier
import app.vinculo.core.model.OperatorRegistry
import app.vinculo.core.model.ServiceCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Valor de «operador elegido a mano» para «ninguno» (sin biblioteca). */
private const val NO_OPERATOR = "ninguno"

class ServiceCodesViewModel(
    private val store: ServiceCodeStore,
    private val settings: SettingsRepository,
    sims: Flow<List<SimLine>>,
) : ViewModel() {
    val codes: StateFlow<List<ServiceCode>> = store.codes
    val appSettings: StateFlow<AppSettings> = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val sims: StateFlow<List<SimLine>> = sims.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(code: ServiceCode) = store.upsert(code)
    fun delete(id: String) = store.delete(id)
    fun favorite(c: ServiceCode) = store.setFavorite(c.id, !c.favorite)
    fun hide(c: ServiceCode) = store.setHidden(c.id, !c.hidden)
    fun move(c: ServiceCode, delta: Int) = store.move(c.id, delta)
    fun restore(library: String) = store.restoreDefaults(library)
    fun newId() = store.newId()
    fun setOperator(slot: Int, key: String) = viewModelScope.launch { settings.setSimOperator(slot, key) }
    fun setMenusViaSystemApp(on: Boolean) = viewModelScope.launch { settings.setUssdMenusViaSystemApp(on) }
}

/** Ajustes → Teléfono → Códigos del operador. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceCodesRoute(viewModel: ServiceCodesViewModel, onBack: () -> Unit) {
    val codes by viewModel.codes.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val sims by viewModel.sims.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var canRead by remember { mutableStateOf(SimCards.canReadSims(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canRead = SimCards.canReadSims(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canRead = it }

    // Primera pestaña: la biblioteca del operador de la SIM 1 (si se reconoce).
    val firstLibrary = sims.firstNotNullOfOrNull { line ->
        (settings.simOperators[line.slot]?.let(OperatorRegistry::byKey) ?: line.operator)?.library
    } ?: OperatorRegistry.TIGO_HN
    var library by rememberSaveable { mutableStateOf<String?>(null) }
    val current = library ?: firstLibrary
    var editing by remember { mutableStateOf<ServiceCode?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    val systemApp = remember { app.vinculo.core.calls.CodeRunner.systemDialerLabel(context) }
    val isSamsung = remember { android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true) }
    val viaApp = settings.ussdMenusViaSystemApp ?: isSamsung

    NexoraScreen(
        title = stringResource(R.string.sc_title),
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.st_back)) } },
        actions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.sc_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.sc_log)) },
                        leadingIcon = { Icon(Icons.Rounded.History, null) },
                        onClick = { menu = false; showLog = true },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.sc_restore)) },
                        leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                        onClick = { menu = false; confirmRestore = true },
                    )
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editing = ServiceCode(
                        id = "", library = current, category = CodeCategory.Custom, name = "", description = "", code = "",
                        icon = CodeIcon.Code, color = CodeColor.Indigo,
                    )
                },
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(stringResource(R.string.sc_add)) },
                modifier = Modifier.testTag("anadir_codigo"),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag("lista_gestion"),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(stringResource(R.string.sc_sims)) {
                    if (!canRead) {
                        NoticeBox(stringResource(R.string.sc_sims_permission), stringResource(R.string.mn_allow), Modifier.padding(horizontal = 12.dp)) {
                            permission.launch(Manifest.permission.READ_PHONE_STATE)
                        }
                    } else if (sims.isEmpty()) {
                        Text(stringResource(R.string.sc_no_sims), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    sims.forEach { line -> SimOperatorRow(line, settings.simOperators[line.slot]) { viewModel.setOperator(line.slot, it) } }
                }
            }
            if (systemApp != null) {
                item {
                    SectionCard(stringResource(R.string.sc_send)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { viewModel.setMenusViaSystemApp(!viaApp) }.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.sc_send_app, systemApp), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    stringResource(if (viaApp) R.string.sc_send_app_on else R.string.sc_send_app_off, systemApp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(checked = viaApp, onCheckedChange = { viewModel.setMenusViaSystemApp(it) }, modifier = Modifier.testTag("menus_app_sistema"))
                        }
                    }
                }
            }
            item {
                PrimaryScrollableTabRow(
                    selectedTabIndex = OperatorRegistry.libraries.indexOf(current).coerceAtLeast(0),
                    edgePadding = 0.dp,
                    containerColor = Color.Transparent,
                ) {
                    OperatorRegistry.libraries.forEach { lib ->
                        Tab(selected = lib == current, onClick = { library = lib }, text = { Text(OperatorRegistry.libraryName(lib)) })
                    }
                }
            }
            val inLibrary = codes.filter { it.library == current }
            if (inLibrary.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.sc_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(inLibrary, key = { it.id }) { c ->
                CodeManageRow(
                    code = c,
                    first = c == inLibrary.first(),
                    last = c == inLibrary.last(),
                    onEdit = { editing = c },
                    onFavorite = { viewModel.favorite(c) },
                    onHide = { viewModel.hide(c) },
                    onUp = { viewModel.move(c, -1) },
                    onDown = { viewModel.move(c, +1) },
                    modifier = Modifier.animateItem(),
                )
            }
            item {
                Text(
                    stringResource(R.string.sc_verified_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    editing?.let { c ->
        CodeEditor(
            initial = c,
            onSave = { edited -> viewModel.save(if (edited.id.isEmpty()) edited.copy(id = viewModel.newId()) else edited); editing = null },
            onDelete = if (c.id.isNotEmpty()) ({ viewModel.delete(c.id); editing = null }) else null,
            onDismiss = { editing = null },
        )
    }
    if (showLog) {
        var entries by remember { mutableStateOf(app.vinculo.core.calls.CodeLog.entries(context)) }
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text(stringResource(R.string.sc_log)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.sc_log_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (entries.isEmpty()) Text(stringResource(R.string.sc_log_empty))
                    entries.forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                    clip?.setPrimaryClip(android.content.ClipData.newPlainText("Registro de códigos", entries.joinToString("\n")))
                    showLog = false
                }) { Text(stringResource(R.string.sc_log_copy)) }
            },
            dismissButton = {
                TextButton(onClick = { app.vinculo.core.calls.CodeLog.clear(context); entries = emptyList() }) { Text(stringResource(R.string.sc_log_clear)) }
            },
        )
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(R.string.sc_restore)) },
            text = { Text(stringResource(R.string.sc_restore_text, OperatorRegistry.libraryName(current))) },
            confirmButton = { TextButton(onClick = { viewModel.restore(current); confirmRestore = false }) { Text(stringResource(R.string.sc_restore_yes)) } },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.st_cancel)) } },
        )
    }
}

@Composable
private fun SimOperatorRow(line: SimLine, override: String?, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val detected = line.operator
    val chosen = override?.let { if (it == NO_OPERATOR) null else OperatorRegistry.byKey(it) }
    val shown = if (override != null) chosen else detected
    Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.SimCard, null)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.sc_sim_title, line.slot + 1, shown?.name ?: stringResource(R.string.sc_unknown)), style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    override != null -> stringResource(R.string.sc_manual)
                    detected != null -> stringResource(R.string.sc_detected, "${line.mcc}-${line.mnc}".trim('-').ifBlank { line.carrier })
                    else -> stringResource(R.string.sc_not_detected, line.carrier.ifBlank { "?" })
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            Icon(Icons.Rounded.KeyboardArrowDown, null)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sc_auto, detected?.name ?: stringResource(R.string.sc_unknown))) },
                    trailingIcon = { if (override == null) Icon(Icons.Rounded.Check, null) },
                    onClick = { open = false; onChoose("") },
                )
                OperatorRegistry.operators.filter { it.library != null }.forEach { op ->
                    DropdownMenuItem(
                        text = { Text("${op.name} (${op.countryIso})") },
                        trailingIcon = { if (override == op.key) Icon(Icons.Rounded.Check, null) },
                        onClick = { open = false; onChoose(op.key) },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sc_none)) },
                    trailingIcon = { if (override == NO_OPERATOR) Icon(Icons.Rounded.Check, null) },
                    onClick = { open = false; onChoose(NO_OPERATOR) },
                )
            }
        }
    }
}

@Composable
private fun CodeManageRow(
    code: ServiceCode,
    first: Boolean,
    last: Boolean,
    onEdit: () -> Unit,
    onFavorite: () -> Unit,
    onHide: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.testTag("gestion_" + code.id)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                .alpha(if (code.hidden) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodeBadge(code.icon, code.color)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(code.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Text(
                    code.code + if (code.hidden) " · " + stringResource(R.string.sc_hidden) else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    if (code.favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    stringResource(if (code.favorite) R.string.sc_unfavorite else R.string.sc_favorite),
                    tint = if (code.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onHide) {
                Icon(if (code.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(if (code.hidden) R.string.sc_show else R.string.sc_hide))
            }
            Column {
                IconButton(onClick = onUp, enabled = !first, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.sc_up))
                }
                IconButton(onClick = onDown, enabled = !last, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.sc_down))
                }
            }
        }
    }
}

/** Crear o editar un código: nombre, código (validado), descripción, categoría, icono y color. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeEditor(initial: ServiceCode, onSave: (ServiceCode) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var code by remember { mutableStateOf(initial.code) }
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(initial.category) }
    var icon by remember { mutableStateOf(initial.icon) }
    var color by remember { mutableStateOf(initial.color) }
    var favorite by remember { mutableStateOf(initial.favorite) }
    var inApp by remember { mutableStateOf(initial.inApp) }
    val analysis = MmiClassifier.analyze(code)
    val validCode = analysis.kind in setOf(CodeKind.Ussd, CodeKind.Supplementary, CodeKind.ShortNumber, CodeKind.DialerSecret, CodeKind.DeviceInfo, CodeKind.PhoneNumber)
    val canSave = name.isNotBlank() && validCode
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CodeBadge(icon, color, size = 48.dp)
                Spacer(Modifier.width(14.dp))
                Text(
                    stringResource(if (initial.id.isEmpty()) R.string.sc_new else R.string.sc_edit),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, label = { Text(stringResource(R.string.sc_name)) },
                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("editor_nombre"),
            )
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter { ch -> ch.isDigit() || ch in "*#+" }.take(MmiClassifier.MAX_USSD) },
                label = { Text(stringResource(R.string.sc_code)) },
                singleLine = true,
                isError = code.isNotEmpty() && !validCode,
                supportingText = { Text(stringResource(kindLabel(analysis.kind, code.isEmpty()))) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth().testTag("editor_codigo"),
            )
            OutlinedTextField(
                value = description, onValueChange = { description = it.take(80) }, label = { Text(stringResource(R.string.sc_description)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.sc_category), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CodeCategory.entries.forEach { cat ->
                    FilterChip(selected = cat == category, onClick = { category = cat }, label = { Text(stringResource(cat.label())) })
                }
            }
            Text(stringResource(R.string.sc_icon), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CodeIcon.entries.forEach { ic ->
                    val selected = ic == icon
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { icon = ic },
                        contentAlignment = Alignment.Center,
                    ) { Icon(ic.vector(), null, tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            Text(stringResource(R.string.sc_color), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CodeColor.entries.forEach { col ->
                    val selected = col == color
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(col.color())
                            .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .clickable { color = col }
                            .animateContentSize(),
                        contentAlignment = Alignment.Center,
                    ) { if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sc_favorite), modifier = Modifier.weight(1f))
                Switch(checked = favorite, onCheckedChange = { favorite = it })
            }
            // Solo para USSD: pedir la respuesta con la API (un único mensaje) o usar el sistema.
            if (analysis.kind == CodeKind.Ussd) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.sc_in_app))
                        Text(
                            stringResource(if (inApp) R.string.sc_in_app_on else R.string.sc_in_app_off),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = inApp, onCheckedChange = { inApp = it }, modifier = Modifier.testTag("editor_en_app"))
                }
            }
            if (initial.builtIn && initial.source.isNotBlank()) {
                Text(stringResource(R.string.sc_source, initial.source), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    OutlinedButton(onClick = onDelete) { Text(stringResource(R.string.sc_delete)) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) }
                Button(
                    enabled = canSave,
                    onClick = {
                        onSave(
                            initial.copy(
                                name = name.trim(), code = analysis.code, description = description.trim(), category = category,
                                icon = icon, color = color, favorite = favorite,
                                inApp = inApp && analysis.kind == CodeKind.Ussd,
                            ),
                        )
                    },
                    modifier = Modifier.testTag("editor_guardar"),
                ) { Text(stringResource(R.string.tn_save)) }
            }
        }
    }
}

private fun kindLabel(kind: CodeKind, empty: Boolean): Int = when {
    empty -> R.string.sc_kind_empty
    kind == CodeKind.Ussd -> R.string.sc_kind_ussd
    kind == CodeKind.Supplementary -> R.string.sc_kind_mmi
    kind == CodeKind.ShortNumber || kind == CodeKind.PhoneNumber -> R.string.sc_kind_call
    kind == CodeKind.DialerSecret -> R.string.sc_kind_secret
    kind == CodeKind.DeviceInfo -> R.string.sc_kind_device
    else -> R.string.sc_kind_invalid
}
