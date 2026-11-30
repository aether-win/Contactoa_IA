package app.vinculo.feature.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.calls.CodeError
import app.vinculo.core.calls.CodeOutcome
import app.vinculo.core.calls.CodeRunner
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.ServiceCodeStore
import app.vinculo.core.data.SimCards
import app.vinculo.core.data.SimLine
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.designsystem.component.NexoraScreen
import app.vinculo.core.model.CodeCategory
import app.vinculo.core.model.CodeKind
import app.vinculo.core.model.MmiClassifier
import app.vinculo.core.model.NumberInput
import app.vinculo.core.model.NumberOrigin
import app.vinculo.core.model.OperatorRegistry
import app.vinculo.core.model.PhoneNumbers
import app.vinculo.core.model.ServiceCode
import app.vinculo.core.model.ShownNumber
import app.vinculo.core.model.SimNumbers
import app.vinculo.core.model.UssdRoute
import app.vinculo.core.model.UssdText
import kotlinx.coroutines.launch

/**
 * «Mis números»: cada SIM (SIM 1, SIM 2) con su operador y su número.
 * Orden de prioridad (SimNumbers.resolve): lo que el usuario guardó (a mano o confirmado del
 * operador) y, si no hay nada, lo que Android lee de la SIM. Cada SIM se guarda por su ranura.
 */
@Composable
fun MyNumbersRoute(viewModel: SoundsViewModel, onBack: () -> Unit) {
    val s by viewModel.appSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var lines by remember { mutableStateOf(SimCards.lines(context)) }
    var hasPermission by remember { mutableStateOf(SimCards.hasPermissions(context)) }
    val refresh = {
        lines = SimCards.lines(context)
        hasPermission = SimCards.hasPermissions(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    val codes by remember { ServiceCodeStore.get(context) }.codes.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var detection by remember { mutableStateOf<Detection?>(null) }
    var pendingDetect by remember { mutableStateOf<Pair<SimLine, ServiceCode>?>(null) }

    fun detect(line: SimLine, code: ServiceCode, route: UssdRoute = UssdRoute.InApp) {
        detection = Detection.Running(line, code)
        scope.launch {
            val outcome = CodeRunner.run(context, code.code, line, route)
            val region = line.countryIso.uppercase().ifBlank { PhoneNumbers.DEFAULT_REGION }
            detection = when (outcome) {
                // Solo se propone un número si la respuesta real del operador lo contiene.
                is CodeOutcome.Response -> Detection.Answer(line, code, outcome.text, UssdText.phoneNumber(outcome.text, region))
                is CodeOutcome.HandedOff -> Detection.HandedOff(line, code)
                is CodeOutcome.Failed -> Detection.Failed(line, code, outcome.error)
            }
        }
    }
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = pendingDetect
        pendingDetect = null
        if (ok && p != null) detect(p.first, p.second)
    }
    // Código «Mi número» de respuesta única de la biblioteca del operador de la SIM.
    fun numberCodeFor(line: SimLine): ServiceCode? {
        val chosen = s.simOperators[line.slot]
        val op = if (chosen != null) OperatorRegistry.byKey(chosen) else line.operator
        val lib = op?.library ?: return null
        return codes.firstOrNull {
            it.library == lib && it.category == CodeCategory.Number && !it.hidden && it.inApp &&
                MmiClassifier.analyze(it.code).kind == CodeKind.Ussd
        }
    }
    fun startDetect(line: SimLine) {
        val code = numberCodeFor(line) ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            detect(line, code)
        } else {
            pendingDetect = line to code
            callPermission.launch(Manifest.permission.CALL_PHONE)
        }
    }

    MyNumbersScreen(
        lines = lines,
        hasPermission = hasPermission,
        settings = s,
        detectCodeFor = { numberCodeFor(it)?.code },
        onRequestPermission = { permissions.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS)) },
        onSave = { slot, number, origin -> viewModel.setSimNumber(slot, number, origin) },
        onDetect = ::startDetect,
        onBack = onBack,
    )

    detection?.let { d ->
        DetectionDialog(
            d,
            onSave = { number -> viewModel.setSimNumber(d.line.slot, number, NumberOrigin.Operator); detection = null },
            onSystemDialog = { detect(d.line, d.code, UssdRoute.System) },
            onDismiss = { detection = null },
        )
    }
}

/**
 * Pantalla sin estado de «Mis números» (también la usan las pruebas, con dos SIM simuladas).
 * [onSave] recibe ranura, número en E.164 (vacío = borrar) y origen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyNumbersScreen(
    lines: List<SimLine>,
    hasPermission: Boolean,
    settings: AppSettings,
    detectCodeFor: (SimLine) -> String?,
    onRequestPermission: () -> Unit,
    onSave: (Int, String, NumberOrigin) -> Unit,
    onDetect: (SimLine) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<SimLine?>(null) }
    NexoraScreen(
        title = stringResource(R.string.mn_title),
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.st_back)) } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!hasPermission) {
                item { NoticeBox(stringResource(R.string.mn_permission), stringResource(R.string.mn_allow), onClick = onRequestPermission) }
            }
            if (lines.isEmpty() && hasPermission) {
                item { EmptyState(icon = Icons.Rounded.SimCard, title = stringResource(R.string.mn_none_title), message = stringResource(R.string.mn_none_message)) }
            }
            items(lines, key = { it.subscriptionId }) { line ->
                val shown = SimNumbers.resolve(settings.simNumbers[line.slot], settings.simNumberOrigins[line.slot], line.detectedNumber)
                SimCardView(
                    line = line,
                    shown = shown,
                    detectCode = detectCodeFor(line),
                    onEdit = { editing = line },
                    onDetect = { onDetect(line) },
                    onCopy = {
                        val number = shown?.number ?: return@SimCardView
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.mn_title), PhoneNumbers.display(number)))
                        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.mn_copied, Toast.LENGTH_SHORT).show()
                    },
                    onShare = {
                        val number = shown?.number ?: return@SimCardView
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, PhoneNumbers.display(number))
                        runCatching { context.startActivity(Intent.createChooser(send, null)) }
                    },
                )
            }
            item {
                Text(
                    stringResource(R.string.mn_explain),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    editing?.let { line ->
        // Se edita siempre la SIM de esta ranura: el estado se reinicia al cambiar de SIM.
        val current = SimNumbers.resolve(settings.simNumbers[line.slot], settings.simNumberOrigins[line.slot], line.detectedNumber)
        NumberEditor(
            line = line,
            initial = current?.number.orEmpty(),
            hasSaved = !settings.simNumbers[line.slot].isNullOrBlank(),
            onSave = { e164 -> onSave(line.slot, e164, NumberOrigin.Manual); editing = null },
            onClear = { onSave(line.slot, "", NumberOrigin.Manual); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun SimCardView(
    line: SimLine,
    shown: ShownNumber?,
    detectCode: String?,
    onEdit: () -> Unit,
    onDetect: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tint = if (line.color != 0) Color(line.color).copy(alpha = 1f) else primary
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.testTag("tarjeta_sim_${line.slot}")) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.35f), tint.copy(alpha = 0.08f))))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tint), contentAlignment = Alignment.Center) {
                        Text("${line.slot + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mn_sim, line.slot + 1), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            listOf(line.carrier, line.name).filter(String::isNotBlank).distinct().joinToString(" · ").ifBlank { stringResource(R.string.mn_no_carrier) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)) {
                if (shown != null) {
                    Text(
                        PhoneNumbers.display(shown.number),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("numero_sim_${line.slot}"),
                    )
                    Spacer(Modifier.height(4.dp))
                    OriginBadge(shown.origin)
                    shown.simReports?.let { other ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.mn_sim_differs, PhoneNumbers.display(other)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    // Acciones en rejilla de anchos iguales: icono arriba y texto en una línea, así
                    // ninguna se comprime (antes «Cambiar» se partía letra a letra).
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardAction(Icons.Rounded.ContentCopy, stringResource(R.string.mn_copy), Modifier.weight(1f), onCopy)
                        CardAction(Icons.Rounded.Share, stringResource(R.string.mn_share), Modifier.weight(1f), onShare)
                        if (detectCode != null) {
                            CardAction(Icons.Rounded.Verified, stringResource(R.string.mn_verify), Modifier.weight(1f).testTag("comprobar_${line.slot}"), onDetect)
                        }
                        CardAction(Icons.Rounded.Edit, stringResource(R.string.mn_edit), Modifier.weight(1f).testTag("cambiar_${line.slot}"), onEdit, highlighted = true)
                    }
                } else {
                    Text(stringResource(R.string.mn_unknown), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onEdit, modifier = Modifier.fillMaxWidth().testTag("cambiar_${line.slot}")) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.mn_write))
                    }
                    if (detectCode != null) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = onDetect, modifier = Modifier.fillMaxWidth().testTag("detectar_numero_${line.slot}")) {
                            Icon(Icons.Rounded.TravelExplore, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.mn_detect, detectCode), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OriginBadge(origin: NumberOrigin) {
    val (icon, text) = when (origin) {
        NumberOrigin.Manual -> Icons.Rounded.Edit to R.string.mn_manual
        NumberOrigin.Operator -> Icons.Rounded.Verified to R.string.mn_from_operator
        NumberOrigin.Sim -> Icons.Rounded.SimCard to R.string.mn_from_sim
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(text), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Acción de la tarjeta: icono sobre el texto, ancho repartido, texto siempre en una línea. */
@Composable
private fun CardAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit, highlighted: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, label = "accion")
    val bg = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = fg)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** Editar el número de una SIM: validación en vivo y guardado en E.164. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NumberEditor(line: SimLine, initial: String, hasSaved: Boolean, onSave: (String) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    val region = line.countryIso.uppercase().ifBlank { PhoneNumbers.DEFAULT_REGION }
    var text by remember(line.slot) { mutableStateOf(if (initial.isBlank()) "" else PhoneNumbers.display(initial)) }
    val input = remember(text, region) { SimNumbers.parseInput(text, region) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp).imePadding().navigationBarsPadding().testTag("editor_numero_${line.slot}"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.mn_edit_title, line.slot + 1), style = MaterialTheme.typography.titleLarge)
            Text(
                listOf(line.carrier, line.name).filter(String::isNotBlank).distinct().joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() || c in "+ -()" }.take(24) },
                label = { Text(stringResource(R.string.mn_number)) },
                placeholder = { Text("+504 9964-3422") },
                singleLine = true,
                isError = input is NumberInput.Invalid || input is NumberInput.TooLong,
                supportingText = {
                    when (input) {
                        is NumberInput.Valid -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.mn_valid, PhoneNumbers.country(input.region)?.name ?: input.region, PhoneNumbers.display(input.e164)))
                        }
                        NumberInput.TooShort -> Text(stringResource(R.string.mn_too_short))
                        NumberInput.TooLong -> Text(stringResource(R.string.mn_too_long))
                        NumberInput.Invalid -> Text(stringResource(R.string.mn_invalid))
                        NumberInput.Empty -> Text(stringResource(R.string.mn_hint_prefix))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth().testTag("campo_numero"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasSaved) TextButton(onClick = onClear) { Text(stringResource(R.string.mn_clear)) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) }
                Button(
                    enabled = input is NumberInput.Valid,
                    onClick = { (input as? NumberInput.Valid)?.let { onSave(it.e164) } },
                    modifier = Modifier.testTag("guardar_numero"),
                ) { Text(stringResource(R.string.tn_save)) }
            }
        }
    }
}

/** Estado de «Comprobar / Detectar con el código del operador». */
private sealed interface Detection {
    val line: SimLine
    val code: ServiceCode
    data class Running(override val line: SimLine, override val code: ServiceCode) : Detection
    /** Respuesta real del operador; [number] = número válido encontrado en ella (o null). */
    data class Answer(override val line: SimLine, override val code: ServiceCode, val text: String, val number: String?) : Detection
    data class HandedOff(override val line: SimLine, override val code: ServiceCode) : Detection
    data class Failed(override val line: SimLine, override val code: ServiceCode, val error: CodeError) : Detection
}

/** Nunca se guarda solo: el usuario ve la respuesta del operador y confirma el número. */
@Composable
private fun DetectionDialog(d: Detection, onSave: (String) -> Unit, onSystemDialog: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                when (d) {
                    is Detection.Answer -> if (d.number != null) Icons.Rounded.Verified else Icons.Rounded.Info
                    is Detection.Failed -> Icons.Rounded.ErrorOutline
                    else -> Icons.Rounded.SimCard
                },
                null,
            )
        },
        title = {
            Text(
                stringResource(
                    when (d) {
                        is Detection.Running -> R.string.mn_detect_running
                        is Detection.Answer -> if (d.number != null) R.string.mn_detect_found else R.string.mn_detect_not_found
                        is Detection.HandedOff -> R.string.mn_detect_handed
                        is Detection.Failed -> R.string.mn_detect_failed
                    },
                    d.line.slot + 1,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (d) {
                    is Detection.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.mn_detect_wait, d.code.code))
                    }
                    is Detection.Answer -> {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Text(d.text, Modifier.padding(12.dp).testTag("respuesta_numero"), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (d.number != null) {
                            Text(stringResource(R.string.mn_detect_confirm, PhoneNumbers.display(d.number)))
                        } else {
                            Text(stringResource(R.string.mn_detect_no_number))
                        }
                    }
                    is Detection.HandedOff -> Text(stringResource(R.string.mn_detect_handed_text))
                    is Detection.Failed -> {
                        Text(stringResource(detectionError(d.error)))
                        AnimatedVisibility(visible = d.error in retryable) {
                            FilledTonalButton(onClick = onSystemDialog, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.mn_open_system))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (d is Detection.Answer && d.number != null) {
                TextButton(onClick = { onSave(d.number) }, modifier = Modifier.testTag("guardar_numero_detectado")) { Text(stringResource(R.string.tn_save)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(if (d is Detection.Running) R.string.st_cancel else R.string.mn_close)) } },
    )
}

private val retryable = setOf(CodeError.UssdFailed, CodeError.ServiceUnavailable, CodeError.NotConfirmed, CodeError.ExecutionFailed)

private fun detectionError(e: CodeError): Int = when (e) {
    CodeError.NoPermission -> R.string.mn_err_permission
    CodeError.NoSim, CodeError.SimNotReady -> R.string.mn_err_sim
    CodeError.RadioOff -> R.string.mn_err_radio
    CodeError.UssdFailed -> R.string.mn_err_rejected
    CodeError.ServiceUnavailable -> R.string.mn_err_unavailable
    CodeError.NotConfirmed -> R.string.mn_err_timeout
    CodeError.Busy -> R.string.mn_err_busy
    else -> R.string.mn_err_generic
}
