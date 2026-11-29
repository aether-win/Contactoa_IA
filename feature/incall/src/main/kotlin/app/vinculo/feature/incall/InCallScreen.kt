package app.vinculo.feature.incall

import android.content.Intent
import android.net.Uri
import android.telecom.CallAudioState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vinculo.core.calls.AudioInfo
import app.vinculo.core.calls.CallInfo
import app.vinculo.core.calls.CallManager
import app.vinculo.core.calls.CallPhase
import app.vinculo.core.calls.DialerRole
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.designsystem.component.ContactAvatar
import app.vinculo.core.model.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal val Accept = Color(0xFF2EB872)
internal val Decline = Color(0xFFE5484D)
internal val NightTop = Color(0xFF141C4F)
internal val NightBottom = Color(0xFF05060F)

/** Pantallas bajas: foto, espacios y botones más pequeños para que todo quepa sin cortarse. */
private val LocalCompact = staticCompositionLocalOf { false }

/** Nombre y foto del contacto que llama (o el número si no está guardado). */
internal data class Caller(val name: String?, val photo: String?)

/** Busca el contacto del número en segundo plano. */
@Composable
internal fun rememberCaller(number: String): Caller {
    val context = LocalContext.current
    val caller by produceState(Caller(null, null), number) {
        value = withContext(Dispatchers.IO) {
            if (number.isBlank()) Caller(null, null)
            else PhoneLookup.get(context).findBlocking(number)?.let { Caller(it.name, it.photoThumbUri) } ?: Caller(null, null)
        }
    }
    return caller
}

/** Número legible («+504 9964-3422»). */
internal fun prettyNumber(number: String): String = if (number.isBlank()) number else PhoneNumbers.display(number)

/** Cronómetro de la llamada activa en segundos. */
@Composable
internal fun rememberElapsed(call: CallInfo?, phase: CallPhase): Long {
    val elapsed by produceState(0L, call?.connectedAt, phase) {
        while (call != null && call.connectedAt > 0 && phase == CallPhase.Active) {
            value = (System.currentTimeMillis() - call.connectedAt) / 1000
            delay(1_000 - System.currentTimeMillis() % 1_000)
        }
    }
    return elapsed
}

internal fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** Opciones de la pantalla de llamada que vienen de los ajustes. */
data class InCallOptions(
    val animations: Boolean = true,
    val quickReplies: List<String> = emptyList(),
)

@Composable
fun InCallScreen(
    calls: List<CallInfo>,
    audio: AudioInfo,
    options: InCallOptions,
    onAddCall: () -> Unit,
    /** Minimizar (vuelve a la app anterior); null si no se puede. */
    onMinimize: (() -> Unit)?,
) {
    val main = CallManager.primary(calls)
    val other = calls.firstOrNull { it.id != main?.id && it.phase != CallPhase.Ended }
    // Recuerda la última llamada para mostrar «Llamada finalizada» cuando ya no hay ninguna.
    var last by remember { mutableStateOf<CallInfo?>(null) }
    if (main != null) last = main
    val shown = main ?: last
    val number = shown?.number.orEmpty()
    val caller = rememberCaller(number)
    val phase = main?.phase ?: CallPhase.Ended
    val title = when {
        shown?.isConference == true -> stringResource(R.string.i_conference)
        caller.name != null -> caller.name
        number.isNotBlank() -> prettyNumber(number)
        else -> stringResource(R.string.i_unknown)
    }
    val subtitle = when {
        shown?.isConference == true -> null
        caller.name != null && number.isNotBlank() -> prettyNumber(number)
        number.isNotBlank() -> stringResource(R.string.i_not_saved)
        else -> null
    }

    val primary = MaterialTheme.colorScheme.primary
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(NightTop, Color(0xFF070A1C), NightBottom)))) {
        val compact = maxHeight < 720.dp
        CompositionLocalProvider(LocalCompact provides compact) {
            // Halo suave detrás del avatar.
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height * 0.28f)
                drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = 0.22f), Color.Transparent), center = c, radius = size.width * 0.8f), radius = size.width * 0.8f, center = c)
            }
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // Barra superior: minimizar.
                Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onMinimize != null && main != null) {
                        IconButton(onClick = onMinimize) {
                            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.i_minimize), tint = Color.White.copy(alpha = 0.85f))
                        }
                    }
                }
                // Identidad de la llamada, centrada en el espacio libre.
                // El tamaño de la foto se adapta al espacio libre: así el nombre, el número y el
                // cronómetro siempre caben (antes, en pantallas como la del Samsung, el
                // cronómetro se quedaba sin sitio y no se veía).
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                val orbit = (maxHeight - 210.dp).coerceIn(96.dp, if (compact) 156.dp else 216.dp)
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OrbitAvatar(name = title, photo = caller.photo, phase = phase, animate = options.animations, diameter = orbit)
                    Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    subtitle?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(10.dp))
                    StatusLine(shown, phase)
                    AnimatedVisibility(visible = other != null) {
                        other?.let { o ->
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.10f),
                                modifier = Modifier.padding(top = 16.dp).clip(CircleShape).clickable { CallManager.swap() },
                            ) {
                                Text(
                                    stringResource(R.string.i_other_on_hold, o.number.takeIf(String::isNotBlank)?.let(::prettyNumber) ?: stringResource(R.string.i_unknown)),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
                }
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 4 }) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 6 })
                    },
                    contentKey = { it == CallPhase.Incoming || it == CallPhase.SelectSim || it == CallPhase.Ended },
                    label = "controles",
                ) { p ->
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 12.dp else 24.dp)) {
                        when {
                            main == null -> Spacer(Modifier.height(140.dp))
                            p == CallPhase.Incoming -> IncomingControls(main, options.quickReplies)
                            p == CallPhase.SelectSim -> SimChooser(main)
                            else -> OngoingControls(main, other, audio, onAddCall)
                        }
                    }
                }
            }
        }
    }
}

/** Línea de estado bajo el nombre: llamando, en espera, cronómetro o fin. */
@Composable
private fun StatusLine(call: CallInfo?, phase: CallPhase) {
    val elapsed = rememberElapsed(call, phase)
    val text = when (phase) {
        CallPhase.Incoming -> stringResource(R.string.i_incoming)
        CallPhase.Dialing -> stringResource(R.string.i_dialing)
        CallPhase.Connecting, CallPhase.SelectSim -> stringResource(R.string.i_connecting)
        CallPhase.Holding -> stringResource(R.string.i_on_hold)
        CallPhase.Disconnecting -> stringResource(R.string.i_ending)
        CallPhase.Ended -> call?.endReason ?: stringResource(R.string.i_ended)
        CallPhase.Active -> if (call != null && call.connectedAt > 0) formatElapsed(elapsed) else stringResource(R.string.i_in_call)
    }
    AnimatedContent(targetState = text, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) }, label = "estado") {
        Text(
            it,
            style = MaterialTheme.typography.titleMedium,
            color = if (phase == CallPhase.Ended) Decline.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.8f),
        )
    }
}

/**
 * Avatar con dos arcos en órbita, como el icono de Nexora: giran despacio durante la
 * llamada, y en una llamada entrante además «laten» ondas hacia fuera.
 */
@Composable
private fun OrbitAvatar(name: String, photo: String?, phase: CallPhase, animate: Boolean, diameter: Dp) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val ringing = phase == CallPhase.Incoming
    val dim = phase == CallPhase.Holding || phase == CallPhase.Ended
    val compact = LocalCompact.current
    var turn = 30f
    var pulse = 0.3f
    if (animate) {
        val motion = rememberInfiniteTransition(label = "orbita")
        turn = motion.animateFloat(0f, 360f, infiniteRepeatable(tween(if (ringing) 2_400 else 9_000, easing = LinearEasing)), label = "giro").value
        pulse = motion.animateFloat(0f, 1f, infiniteRepeatable(tween(1_600, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "pulso").value
    }
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (ringing && animate) {
                for (k in 0..1) {
                    val f = (pulse + k * 0.5f) % 1f
                    drawCircle(primary.copy(alpha = (1f - f) * 0.35f), radius = r * (0.55f + 0.45f * f), style = Stroke(2.dp.toPx()))
                }
            }
            val arc = Size(r * 1.6f, r * 1.6f)
            val topLeft = Offset(center.x - arc.width / 2, center.y - arc.height / 2)
            rotate(turn) {
                drawArc(tertiary.copy(alpha = if (dim) 0.25f else 0.75f), 200f, 70f, false, topLeft, arc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                drawArc(primary.copy(alpha = if (dim) 0.25f else 0.85f), 20f, 70f, false, topLeft, arc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        ContactAvatar(name, photo, size = diameter * 0.6f, modifier = Modifier.graphicsLayer { alpha = if (dim) 0.6f else 1f })
    }
}

// ---------------------------------------------------------------------- entrante

/** Respuestas por SMS: las de los ajustes o, si no hay, las de serie. */
@Composable
internal fun quickReplies(custom: List<String>): List<String> = custom.ifEmpty {
    listOf(
        stringResource(R.string.i_reply_1), stringResource(R.string.i_reply_2),
        stringResource(R.string.i_reply_3), stringResource(R.string.i_reply_4),
    )
}

@Composable
private fun IncomingControls(call: CallInfo, customReplies: List<String>) {
    var replying by remember { mutableStateOf(false) }
    val motion = rememberInfiniteTransition(label = "contestar")
    val bounce by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "rebote")
    val haptics = LocalHapticFeedback.current
    val replies = quickReplies(customReplies)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(replying, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            GlassPanel(Modifier.padding(bottom = 16.dp)) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    replies.forEach { text ->
                        Text(
                            text,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { replying = false; CallManager.reject(call.id, text) }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                        )
                    }
                }
            }
        }
        TextButton(onClick = { replying = !replying }) {
            Icon(Icons.AutoMirrored.Rounded.Message, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.i_reply), color = Color.White)
        }
        Spacer(Modifier.height(if (LocalCompact.current) 12.dp else 28.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            BigRoundButton(Icons.Rounded.CallEnd, stringResource(R.string.i_decline), Decline) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                CallManager.reject(call.id)
            }
            BigRoundButton(
                Icons.Rounded.Call, stringResource(R.string.i_answer), Accept,
                modifier = Modifier.graphicsLayer { translationY = -10.dp.toPx() * bounce },
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                CallManager.answer(call.id)
            }
        }
    }
}

// ---------------------------------------------------------------------- SIM

@Composable
private fun SimChooser(call: CallInfo) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.i_choose_sim), color = Color.White, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            call.simChoices.forEach { handle ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { CallManager.selectSim(call.id, handle) },
                ) {
                    Column(Modifier.padding(horizontal = 28.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.SimCard, null, tint = Color.White)
                        Spacer(Modifier.height(6.dp))
                        Text(DialerRole.simLabel(context, handle), color = Color.White)
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
        BigRoundButton(Icons.Rounded.CallEnd, stringResource(R.string.i_hang_up), Decline) { CallManager.hangUp(call.id) }
    }
}

// ---------------------------------------------------------------------- en curso

/** Panel translúcido que agrupa los controles. */
@Composable
private fun GlassPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(32.dp)),
    ) { content() }
}

@Composable
private fun OngoingControls(call: CallInfo, other: CallInfo?, audio: AudioInfo, onAddCall: () -> Unit) {
    var keypad by remember { mutableStateOf(false) }
    var digits by remember { mutableStateOf("") }
    val compact = LocalCompact.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(
            targetState = keypad,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "teclado",
        ) { showKeypad ->
            if (showKeypad) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(digits, color = Color.White, fontSize = 28.sp, maxLines = 1, modifier = Modifier.height(40.dp))
                    DtmfKeypad(onDigit = { d -> digits = (digits + d).takeLast(24) }, callId = call.id)
                    TextButton(onClick = { keypad = false }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White)
                        Text(stringResource(R.string.i_hide_keypad), color = Color.White)
                    }
                }
            } else {
                GlassPanel {
                    ControlGrid(call, other, audio, onKeypad = { keypad = true }, onAddCall = onAddCall)
                }
            }
        }
        Spacer(Modifier.height(if (compact) 16.dp else 28.dp))
        BigRoundButton(Icons.Rounded.CallEnd, stringResource(R.string.i_hang_up), Decline) { CallManager.hangUp(call.id) }
    }
}

@Composable
private fun ControlGrid(call: CallInfo, other: CallInfo?, audio: AudioInfo, onKeypad: () -> Unit, onAddCall: () -> Unit) {
    val context = LocalContext.current
    var routeMenu by remember { mutableStateOf(false) }
    val hasExternalAudio = audio.supports(CallAudioState.ROUTE_BLUETOOTH) || audio.supports(CallAudioState.ROUTE_WIRED_HEADSET)
    val routeIcon = when (audio.route) {
        CallAudioState.ROUTE_BLUETOOTH -> Icons.Rounded.BluetoothAudio
        CallAudioState.ROUTE_WIRED_HEADSET -> Icons.Rounded.Headset
        CallAudioState.ROUTE_SPEAKER -> Icons.AutoMirrored.Rounded.VolumeUp
        else -> Icons.Rounded.PhoneInTalk
    }
    val compact = LocalCompact.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (compact) 16.dp else 26.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 26.dp),
    ) {
        ControlRow {
            ToggleButton(Icons.Rounded.MicOff, stringResource(R.string.i_mute), checked = audio.muted, modifier = Modifier.weight(1f)) { CallManager.setMuted(!audio.muted) }
            ToggleButton(Icons.Rounded.Dialpad, stringResource(R.string.i_keypad), checked = false, modifier = Modifier.weight(1f), onClick = onKeypad)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (hasExternalAudio) {
                    ToggleButton(routeIcon, stringResource(R.string.i_audio), checked = audio.route != CallAudioState.ROUTE_EARPIECE) { routeMenu = true }
                    DropdownMenu(expanded = routeMenu, onDismissRequest = { routeMenu = false }) {
                        listOf(
                            CallAudioState.ROUTE_EARPIECE to (R.string.i_route_earpiece to Icons.Rounded.PhoneInTalk),
                            CallAudioState.ROUTE_SPEAKER to (R.string.i_route_speaker to Icons.AutoMirrored.Rounded.VolumeUp),
                            CallAudioState.ROUTE_BLUETOOTH to (R.string.i_route_bluetooth to Icons.Rounded.BluetoothAudio),
                            CallAudioState.ROUTE_WIRED_HEADSET to (R.string.i_route_wired to Icons.Rounded.Headset),
                        ).filter { (route, _) -> audio.supports(route) }.forEach { (route, info) ->
                            DropdownMenuItem(
                                text = { Text(stringResource(info.first)) },
                                leadingIcon = { Icon(info.second, null) },
                                onClick = { routeMenu = false; CallManager.setRoute(route) },
                            )
                        }
                    }
                } else {
                    ToggleButton(
                        Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.i_speaker),
                        checked = audio.route == CallAudioState.ROUTE_SPEAKER,
                    ) { CallManager.toggleSpeaker() }
                }
            }
        }
        ControlRow {
            // Espera: bloqueada (más oscura) si la red no lo permite; al tocarla se explica por qué.
            val holdUnavailable = stringResource(if (call.holdRefused) R.string.i_hold_refused else R.string.i_hold_unavailable)
            ToggleButton(
                Icons.Rounded.Pause, stringResource(R.string.i_hold),
                checked = call.phase == CallPhase.Holding, enabled = call.canHold || call.phase == CallPhase.Holding, modifier = Modifier.weight(1f),
                onDisabledClick = { android.widget.Toast.makeText(context, holdUnavailable, android.widget.Toast.LENGTH_LONG).show() },
            ) { CallManager.setHold(call.id, call.phase != CallPhase.Holding) }
            if (other != null) {
                ToggleButton(Icons.Rounded.SwapCalls, stringResource(R.string.i_swap), checked = false, modifier = Modifier.weight(1f)) { CallManager.swap() }
                ToggleButton(Icons.Rounded.CallMerge, stringResource(R.string.i_merge), checked = false, enabled = call.canMerge, modifier = Modifier.weight(1f)) { CallManager.merge() }
            } else {
                ToggleButton(Icons.Rounded.AddIcCall, stringResource(R.string.i_add_call), checked = false, modifier = Modifier.weight(1f), onClick = onAddCall)
                // Escribir un SMS a quien está al teléfono sin colgar (se abre el chat de Nexora).
                ToggleButton(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.i_message), checked = false, enabled = call.number.isNotBlank(), modifier = Modifier.weight(1f)) {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", call.number, null))
                                .setPackage(context.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top, content = content)
}

@Composable
private fun DtmfKeypad(onDigit: (Char) -> Unit, callId: String) {
    val keys = listOf("123", "456", "789", "*0#")
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                row.forEach { digit ->
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .size(if (LocalCompact.current) 56.dp else 70.dp)
                            .clip(CircleShape)
                            .pointerInput(callId, digit) {
                                // El tono suena mientras se mantiene pulsada la tecla.
                                detectTapGestures(onPress = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    CallManager.dtmfDown(callId, digit)
                                    onDigit(digit)
                                    tryAwaitRelease()
                                    CallManager.dtmfUp(callId)
                                })
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(digit.toString(), color = Color.White, fontSize = 26.sp) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------- botones

@Composable
private fun ToggleButton(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onDisabledClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        if (checked) Color.White else Color.White.copy(alpha = if (enabled) 0.12f else 0.04f),
        label = "fondo",
    )
    val tint by animateColorAsState(
        if (checked) Color(0xFF0A0E1F) else Color.White.copy(alpha = if (enabled) 1f else 0.25f),
        label = "icono",
    )
    val size = if (LocalCompact.current) 56.dp else 64.dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(background)
                .clickable(enabled = enabled || onDisabledClick != null, onClick = { if (enabled) onClick() else onDisabledClick?.invoke() })
                .semantics {
                    role = Role.Switch
                    stateDescription = if (checked) "activado" else "desactivado"
                },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp)) }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White.copy(alpha = if (enabled) 0.85f else 0.35f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun BigRoundButton(
    icon: ImageVector,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = if (LocalCompact.current) 66.dp else 76.dp,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(34.dp)) }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
    }
}
