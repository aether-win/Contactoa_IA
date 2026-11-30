package app.vinculo.feature.phone

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.slideInVertically
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.collectIsPressedAsState
import app.vinculo.core.model.CodePath
import app.vinculo.core.calls.CodeMethod
import app.vinculo.core.calls.CodeOutcome
import app.vinculo.core.model.CodeRouting
import app.vinculo.core.model.UssdRoute
import android.Manifest
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.vinculo.core.calls.CodeRunner
import app.vinculo.core.model.CodeKind
import app.vinculo.core.model.MmiClassifier
import kotlinx.coroutines.launch
import app.vinculo.core.calls.DialerRole
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.TextLayoutResult
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import app.vinculo.core.designsystem.component.NexoraGroupDivider
import app.vinculo.core.designsystem.component.nexoraGroupItem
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
import androidx.compose.foundation.layout.Spacer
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
    dialRequest: String? = null,
    onDialRequestHandled: () -> Unit = {},
    /** Abrir Ajustes → Códigos del operador. */
    onManageCodes: () -> Unit = {},
    /** Guardar el número de una SIM leído en la respuesta del operador (ranura, número). */
    onSaveSimNumber: (Int, String) -> Unit = { _, _ -> },
) {
    // Otra app pidió marcar un número: se escribe en el marcador (sin llamar todavía).
    LaunchedEffect(dialRequest) {
        dialRequest?.let { viewModel.set(it); onDialRequestHandled() }
    }
    val dialer by viewModel.dialer.collectAsStateWithLifecycle()
    val recents by viewModel.recents.collectAsStateWithLifecycle()
    val direct by viewModel.directCall.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(PhoneTab.Keypad) }
    var pendingCall by remember { mutableStateOf<String?>(null) }

    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingCall?.let { number ->
            if (granted && DialerRole.isHeld(context) && DialerRole.placeCall(context, number)) Unit
            else placeCall(context, number, direct = granted)
        }
        pendingCall = null
    }
    var hasLog by remember { mutableStateOf(granted(context, Manifest.permission.READ_CALL_LOG)) }
    val logPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasLog = it }
    LifecycleResumeEffect(Unit) {
        hasLog = granted(context, Manifest.permission.READ_CALL_LOG)
        onPauseOrDispose { }
    }

    // ¿Es Nexora la app de teléfono predeterminada? Se vuelve a mirar al volver a la pantalla.
    var isDialer by remember { mutableStateOf(DialerRole.isHeld(context)) }
    var roleCardDismissed by rememberSaveable { mutableStateOf(false) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDialer = DialerRole.isHeld(context)
    }
    LifecycleResumeEffect(Unit) {
        isDialer = DialerRole.isHeld(context)
        // Al ver Teléfono, las llamadas perdidas quedan vistas y su aviso desaparece.
        DialerRole.clearMissedCalls(context)
        onPauseOrDispose { }
    }

    // ------------------------------------------------------------ códigos MMI/USSD
    val codesPanel by viewModel.codesPanel.collectAsStateWithLifecycle()
    val codeSim by viewModel.codeSim.collectAsStateWithLifecycle()
    var codesOpen by rememberSaveable { mutableStateOf(false) }
    var panelSlot by rememberSaveable { mutableStateOf<Int?>(null) }
    var codeRun by remember { mutableStateOf<CodeRun?>(null) }
    var pendingCode by remember { mutableStateOf<Pair<String, SimCodes?>?>(null) }
    val scope = rememberCoroutineScope()

    /**
     * Envía un código. Los USSD de respuesta única de la biblioteca (p. ej. *594#) se piden con la
     * API y la respuesta se ve aquí; el resto (menús como *555#, códigos desconocidos) va por el
     * sistema, que es quien puede mostrar y continuar los menús del operador.
     */
    fun execute(code: String, sim: SimCodes?, systemDialog: Boolean = false) {
        val library = codesPanel.codesFor(sim) + codesPanel.codes
        val viaApp = viewModel.menusViaSystemApp.value && CodeRunner.hasSystemApp(context)
        val route = if (systemDialog) UssdRoute.System else CodeRouting.routeFor(code, library, viaApp)
        // Solo la consulta por la API tarda (espera la respuesta): ahí se ve «Enviando…».
        val waits = CodeRouting.pathFor(MmiClassifier.analyze(code).kind, route) == CodePath.UssdApi
        codeRun = if (waits) CodeRun.Running(code, sim) else null
        scope.launch {
            val outcome = CodeRunner.run(context, code, sim?.sim, route)
            if (outcome is CodeOutcome.HandedOff && outcome.method in setOf(CodeMethod.Telecom, CodeMethod.SystemApp, CodeMethod.SystemAppPrefilled)) {
                // El sistema (o la app de Teléfono del fabricante) muestra la respuesta o el menú
                // encima: aquí solo un aviso breve y honesto de lo que se hizo.
                codeRun = null
                val slot = (outcome.sim ?: sim?.sim)?.slot
                val app = CodeRunner.systemDialerLabel(context) ?: context.getString(R.string.cr_system_app)
                val text = when (outcome.method) {
                    CodeMethod.SystemApp -> context.getString(R.string.cr_handed_app, app)
                    CodeMethod.SystemAppPrefilled -> context.getString(R.string.cr_handed_app_prefilled, app)
                    else -> if (slot != null) context.getString(R.string.cr_handed_toast, slot + 1) else context.getString(R.string.cr_handed_toast_default)
                }
                Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            } else {
                codeRun = CodeRun.Done(code, sim, outcome)
            }
        }
    }
    val codePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingCode?.let { (code, sim) -> execute(code, sim) }
        pendingCode = null
    }
    fun runChecked(code: String, sim: SimCodes?) {
        if (!granted(context, Manifest.permission.CALL_PHONE)) {
            pendingCode = code to sim
            codePermission.launch(Manifest.permission.CALL_PHONE)
        } else {
            execute(code, sim)
        }
    }
    /** Código escrito: por la SIM de su biblioteca, la única, o se pregunta si hay dos. */
    fun sendCode(code: String) {
        val sims = codesPanel.sims
        val chosen = codeSim?.let { id -> sims.firstOrNull { it.sim.subscriptionId == id } } ?: sims.singleOrNull()
        if (chosen == null && sims.size > 1 && MmiClassifier.analyze(code).kind != CodeKind.Invalid) {
            codeRun = CodeRun.ChooseSim(code, sims)
        } else {
            runChecked(code, chosen)
        }
    }

    val call: (String) -> Unit = call@{ number ->
        if (MmiClassifier.isCode(number)) {
            sendCode(number)
            return@call
        }
        // Como app de teléfono, la llamada se hace con Telecom y vuelve a la pantalla de Nexora.
        if (number.isNotBlank() && isDialer) {
            if (!granted(context, Manifest.permission.CALL_PHONE)) {
                pendingCall = number
                callPermission.launch(Manifest.permission.CALL_PHONE)
            } else if (!DialerRole.placeCall(context, number)) {
                placeCall(context, number, direct = true)
            }
        } else if (number.isNotBlank()) {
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
            // Ofrecer ser la app de teléfono (pantalla de llamada propia). Se puede descartar.
            AnimatedVisibility(visible = !isDialer && !roleCardDismissed) {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
                        Text(stringResource(R.string.p_role_title), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.p_role_message), style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { roleCardDismissed = true }) { Text(stringResource(R.string.p_role_later)) }
                            TextButton(onClick = { runCatching { roleLauncher.launch(DialerRole.requestIntent(context)) } }) {
                                Text(stringResource(R.string.p_role_button))
                            }
                        }
                    }
                }
            }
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
                    codesOpen = codesOpen,
                    onToggleCodes = { codesOpen = !codesOpen },
                    codesPanel = {
                        CodesPanel(
                            state = codesPanel,
                            selectedSlot = panelSlot,
                            onSelectSlot = { panelSlot = it },
                            onPick = { code, sim ->
                                viewModel.pickCode(code, sim?.sim?.subscriptionId)
                                codesOpen = false
                            },
                            onManage = { codesOpen = false; onManageCodes() },
                            onClose = { codesOpen = false },
                            modifier = it,
                        )
                    },
                    onCloseCodes = { codesOpen = false },
                    onPress = viewModel::press,
                    onBackspace = viewModel::backspace,
                    onClear = viewModel::clear,
                    onCall = { call(viewModel.current) },
                    onPickMatch = { c -> c.primaryPhone?.let { viewModel.set(it) } },
                    onPaste = {
                        if (!viewModel.paste(readClipboardText(context))) {
                            Toast.makeText(context, R.string.p_paste_none, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onCreateContact = { createContact(context, viewModel.current) },
                    onAddToContact = { addToContact(context, viewModel.current) },
                    onMessage = { onMessage(viewModel.current) },
                    onOpenContact = onOpenContact,
                    onMoveCursor = viewModel::moveCursor,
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

    codeRun?.let { run ->
        CodeRunSheet(
            run = run,
            onChooseSim = { sim -> runChecked(run.code, sim) },
            onRetry = { runChecked(run.code, (run as? CodeRun.Done)?.sim) },
            onSystemDialog = { execute(run.code, (run as? CodeRun.Done)?.sim, systemDialog = true) },
            onOpenSystemDialer = {
                if (!CodeRunner.openInSystemDialer(context, run.code)) {
                    Toast.makeText(context, R.string.cr_no_system_dialer, Toast.LENGTH_SHORT).show()
                }
            },
            onSaveNumber = { sim, number ->
                onSaveSimNumber(sim.slot, number)
                Toast.makeText(context, context.getString(R.string.cr_number_saved, sim.slot + 1), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { codeRun = null },
        )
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

/** Texto del portapapeles (solo se lee cuando el usuario pulsa «Pegar»). */
private fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

/** Abre el editor de Nexora para crear un contacto con este número. */
private fun createContact(context: Context, number: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                .putExtra(ContactsContract.Intents.Insert.PHONE, number)
                .setPackage(context.packageName),
        )
    }
}

/** Abre el selector de Nexora para añadir el número a un contacto existente. */
private fun addToContact(context: Context, number: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_INSERT_OR_EDIT)
                .setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                .putExtra(ContactsContract.Intents.Insert.PHONE, number)
                .setPackage(context.packageName),
        )
    }
}

/**
 * true si hay texto en el portapapeles. Solo mira la descripción del contenido (no lo lee),
 * así Android no muestra el aviso de «pegado desde el portapapeles» sin que el usuario lo pida.
 */
@Composable
private fun rememberClipboardHasText(): Boolean {
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }
    var hasText by remember { mutableStateOf(false) }
    fun check() {
        hasText = runCatching {
            clipboard?.primaryClipDescription?.let { it.hasMimeType("text/*") } == true
        }.getOrDefault(false)
    }
    LifecycleResumeEffect(Unit) {
        check()
        onPauseOrDispose { }
    }
    DisposableEffect(clipboard) {
        val listener = ClipboardManager.OnPrimaryClipChangedListener { check() }
        clipboard?.addPrimaryClipChangedListener(listener)
        onDispose { clipboard?.removePrimaryClipChangedListener(listener) }
    }
    return hasText
}

/**
 * Número del marcador con cursor: tocar coloca el cursor en ese punto (las teclas escriben y
 * borran ahí), mantener pulsado pega. No abre el teclado del sistema: se usa el del marcador.
 * El tamaño de letra se reduce si el número es largo, para que siempre quepa entero.
 */
@Composable
private fun EditableNumber(
    number: String,
    cursor: Int,
    onMoveCursor: (Int) -> Unit,
    onLongPress: () -> Unit,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cursorColor = MaterialTheme.colorScheme.primary
    val blink = rememberInfiniteTransition(label = "cursor")
    val cursorAlpha by blink.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(530, easing = Easing { if (it < 0.5f) 0f else 1f }), RepeatMode.Reverse),
        label = "parpadeo",
    )
    val size = when {
        number.length <= 12 -> 34.sp
        number.length <= 15 -> 30.sp
        number.length <= 19 -> 25.sp
        else -> 20.sp
    }
    val pasteLabel = stringResource(R.string.p_paste)
    Text(
        number,
        style = MaterialTheme.typography.headlineLarge.copy(fontSize = size, fontWeight = FontWeight.Medium),
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { layout = it },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { onLongClick(label = pasteLabel) { onLongPress(); true } }
            .pointerInput(number) {
                detectTapGestures(
                    onTap = { offset -> layout?.let { onMoveCursor(it.getOffsetForPosition(offset)) } },
                    onLongPress = { onLongPress() },
                )
            }
            .drawWithContent {
                drawContent()
                val l = layout ?: return@drawWithContent
                if (number.isNotEmpty()) {
                    val rect = l.getCursorRect(cursor.coerceIn(0, number.length))
                    drawLine(
                        color = cursorColor.copy(alpha = cursorAlpha),
                        start = Offset(rect.left, rect.top + 4f),
                        end = Offset(rect.left, rect.bottom - 4f),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            },
    )
}

/** Botón «Códigos»: píldora con texto si no hay número; solo el icono si lo hay. */
@Composable
private fun CodesButton(open: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "boton-codigos",
    )
    val fg by animateColorAsState(
        if (open) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "boton-codigos-icono",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "codigos-pulsado")
    val label = stringResource(R.string.cp_button)
    Column(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag("boton_codigos")
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = bg,
            contentColor = fg,
            modifier = Modifier.size(52.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = open,
                    transitionSpec = { (fadeIn(tween(140)) + scaleIn(initialScale = 0.7f)) togetherWith (fadeOut(tween(100)) + scaleOut(targetScale = 0.7f)) },
                    label = "icono-codigos",
                ) { isOpen ->
                    Icon(if (isOpen) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.Pin, null, Modifier.size(24.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Keypad(
    state: DialerState,
    codesOpen: Boolean,
    onToggleCodes: () -> Unit,
    codesPanel: @Composable (Modifier) -> Unit,
    onCloseCodes: () -> Unit,
    onPress: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: () -> Unit,
    onPickMatch: (app.vinculo.core.model.ContactSummary) -> Unit,
    onPaste: () -> Unit = {},
    onCreateContact: () -> Unit = {},
    onAddToContact: () -> Unit = {},
    onMessage: () -> Unit = {},
    onOpenContact: (Long) -> Unit = {},
    onMoveCursor: (Int) -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val clipboardHasText = rememberClipboardHasText()
    // El panel «Códigos» flota sobre el marcador: ocupa la zona de coincidencias y, si la pantalla
    // es pequeña y esa zona no basta, se extiende sobre el teclado (altura mínima garantizada).
    val density = LocalDensity.current
    var bottomPx by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val rootMax = maxHeight
    val rootWidth = maxWidth
    // Respaldo para pantallas muy bajas (o con avisos arriba): si ni con las teclas al mínimo
    // cabe el marcador, se desplaza y empieza mostrando la parte de abajo (teclado y llamar).
    val scrollable = rootMax < KEYPAD_FIXED_HEIGHT + MIN_KEYS_HEIGHT
    val scroll = rememberScrollState()
    LaunchedEffect(scrollable, scroll.maxValue) { if (scrollable) scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().then(if (scrollable) Modifier.verticalScroll(scroll) else Modifier)) {
        // Zona superior flexible: coincidencias. El teclado queda siempre anclado abajo.
        if (!scrollable) Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp)) {
            itemsIndexed(state.matches, key = { _, c -> c.id }) { index, c ->
                Column(
                    Modifier
                        .animateItem()
                        .nexoraGroupItem(index, state.matches.size)
                        .clickable { onPickMatch(c) },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { ContactAvatar(c.displayName, c.photoThumbUri, size = 40.dp) },
                        headlineContent = { Text(c.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(c.primaryPhone.orEmpty()) },
                    )
                    NexoraGroupDivider(index, state.matches.size)
                }
            }
        }
        }

        Column(Modifier.fillMaxWidth()) {
        // Número: mantener pulsado para pegar. Vacío y con algo copiado: botón «Pegar».
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Hueco simétrico al botón de borrar, para que el número quede centrado.
            Spacer(Modifier.width(48.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = state.number.isEmpty() && clipboardHasText,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "pegar",
                ) { showPaste ->
                    if (showPaste) {
                        AssistChip(
                            onClick = onPaste,
                            label = { Text(stringResource(R.string.p_paste)) },
                            leadingIcon = { Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp)) },
                        )
                    } else {
                        EditableNumber(
                            number = state.number,
                            cursor = state.cursor,
                            onMoveCursor = onMoveCursor,
                            onLongPress = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onPaste() },
                        )
                    }
                }
            }
            AnimatedVisibility(visible = state.number.isNotEmpty(), enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).combinedClickable(onClick = onBackspace, onLongClick = onClear),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.p_delete)) }
            }
        }

        // Acciones del número: altura fija para que el teclado nunca se mueva.
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = when {
                    !state.hasDialableNumber -> 0
                    state.savedAs != null -> 1
                    else -> 2
                },
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                label = "acciones-numero",
            ) { mode ->
                when (mode) {
                    1 -> state.savedAs?.let { saved ->
                        AssistChip(
                            onClick = { onOpenContact(saved.id) },
                            label = { Text(stringResource(R.string.p_saved_as, saved.displayName), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { ContactAvatar(saved.displayName, saved.photoThumbUri, size = 20.dp) },
                        )
                    }
                    2 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = onCreateContact,
                            label = { Text(stringResource(R.string.p_create_contact)) },
                            leadingIcon = { Icon(Icons.Rounded.PersonAdd, null, Modifier.size(18.dp)) },
                        )
                        AssistChip(
                            onClick = onAddToContact,
                            label = { Text(stringResource(R.string.p_add_existing)) },
                            leadingIcon = { Icon(Icons.Rounded.PersonAddAlt1, null, Modifier.size(18.dp)) },
                        )
                        IconButton(onClick = onMessage) {
                            Icon(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.p_message))
                        }
                    }
                    else -> Box(Modifier)
                }
            }
        }

        val keys = listOf(
            '1' to "", '2' to "ABC", '3' to "DEF",
            '4' to "GHI", '5' to "JKL", '6' to "MNO",
            '7' to "PQRS", '8' to "TUV", '9' to "WXYZ",
            '*' to "", '0' to "+", '#' to "",
        )
        // Altura de las teclas adaptable: la de siempre (ancho/1,7) si cabe; en pantallas bajas se
        // reduce para que la fila de «Códigos» y llamar nunca quede fuera de la pantalla.
        val keyWidth = (rootWidth - 56.dp - 28.dp) / 3
        val keyHeight = minOf(keyWidth / 1.7f, (rootMax - KEYPAD_FIXED_HEIGHT) / 4).coerceAtLeast(36.dp)
        Column(Modifier.padding(horizontal = 28.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { (digit, letters) ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .height(keyHeight)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (codesOpen) onCloseCodes()
                                        onPress(digit)
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (digit == '0') onPress('+') else onPress(digit)
                                    },
                                ),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(digit.toString(), fontSize = if (keyHeight < 50.dp) 22.sp else 28.sp, fontWeight = FontWeight.Medium)
                                // En teclas muy bajas se omiten las letras para que el número no se corte.
                                if (letters.isNotEmpty() && keyHeight >= 54.dp) {
                                    Text(letters, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        // Fila inferior con la misma rejilla de 3 columnas que el teclado: «Códigos» bajo la
        // columna izquierda y el botón de llamada en el centro, en su posición de siempre.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 16.dp)
                .onSizeChanged { bottomPx = it.height }
                .testTag("fila_llamar"),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                CodesButton(open = codesOpen, onClick = onToggleCodes)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val enabled = state.number.isNotBlank()
                val scale by animateFloatAsState(if (enabled) 1f else 0.9f, label = "boton-llamar")
                Surface(
                    shape = CircleShape,
                    color = if (enabled) Color(0xFF2EB872) else MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = Color.White,
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(CircleShape)
                        .clickable(enabled = enabled, onClick = onCall)
                        .testTag("boton_llamar"),
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Call, stringResource(R.string.p_call), modifier = Modifier.size(32.dp)) }
                }
            }
            Spacer(Modifier.weight(1f))
        }
        }
    }
    // El panel se despliega hacia arriba justo encima de la fila de «Códigos» y llamar.
    // En pantallas muy bajas, si encima de la fila no caben ni 200 dp, el panel puede cubrirla
    // (se cierra al tocar fuera o al elegir, y la fila vuelve a quedar libre).
    val rowHeight = with(density) { bottomPx.toDp() }
    val panelBottom = if (rootMax - rowHeight < 212.dp) 0.dp else rowHeight
    // Hasta el 62 % del marcador (o 240 dp en pantallas bajas), sin pasar del espacio libre.
    val panelMax = (rootMax - panelBottom - 12.dp).coerceAtMost(maxOf(rootMax * 0.62f, 240.dp)).coerceAtLeast(0.dp)
    // Tocar fuera del panel (también sobre el teclado) solo lo cierra, sin marcar ninguna tecla.
    if (codesOpen) {
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onCloseCodes,
            ).testTag("fuera_panel"),
        )
    }
        androidx.compose.animation.AnimatedVisibility(
            visible = codesOpen,
            modifier = Modifier.align(Alignment.BottomStart).padding(bottom = panelBottom),
            // Se despliega desde el botón «Códigos» (abajo a la izquierda).
            enter = fadeIn(tween(150)) + scaleIn(
                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                initialScale = 0.85f,
                transformOrigin = TransformOrigin(0.17f, 1f),
            ) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) { it / 10 },
            exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.9f, transformOrigin = TransformOrigin(0.17f, 1f)),
        ) {
            codesPanel(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(max = panelMax))
        }
    }
}

/** Alto fijo del marcador sin las teclas: número 64 + acciones 48 + márgenes 36 + fila de llamar 100. */
private val KEYPAD_FIXED_HEIGHT = 248.dp
/** Cuatro filas de teclas al mínimo (36 dp) con su separación. */
private val MIN_KEYS_HEIGHT = 36.dp * 4 + 24.dp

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
                                            .putExtra(ContactsContract.Intents.Insert.PHONE, e.number)
                                            .setPackage(context.packageName),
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
