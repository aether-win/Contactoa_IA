package app.vinculo.feature.incall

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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Accept = Color(0xFF2EB872)
private val Decline = Color(0xFFE5484D)

/** Pantallas bajas: foto, espacios y botones más pequeños para que todo quepa sin cortarse. */
private val LocalCompact = staticCompositionLocalOf { false }

/** Nombre y foto del contacto que llama (o el número si no está guardado). */
private data class Caller(val name: String?, val photo: String?)

@Composable
fun InCallScreen(
    calls: List<CallInfo>,
    audio: AudioInfo,
    onAddCall: () -> Unit,
) {
    val main = CallManager.primary(calls)
    val other = calls.firstOrNull { it.id != main?.id && it.phase != CallPhase.Ended }
    val context = LocalContext.current
    // Recuerda la última llamada para mostrar «Llamada finalizada» cuando ya no hay ninguna.
    var last by remember { mutableStateOf<CallInfo?>(null) }
    if (main != null) last = main
    val shown = main ?: last
    val number = shown?.number.orEmpty()
    val caller by produceState(Caller(null, null), number) {
        value = withContext(Dispatchers.IO) {
            if (number.isBlank()) Caller(null, null)
            else PhoneLookup.get(context).findBlocking(number)?.let { Caller(it.name, it.photoThumbUri) } ?: Caller(null, null)
        }
    }
    val phase = main?.phase ?: CallPhase.Ended
    val title = when {
        shown?.isConference == true -> stringResource(R.string.i_conference)
        caller.name != null -> caller.name!!
        number.isNotBlank() -> number
        else -> stringResource(R.string.i_unknown)
    }

    val primary = MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF141C4F), Color(0xFF070A1C), Color(0xFF05060F)))),
    ) {
      val compact = maxHeight < 720.dp
      CompositionLocalProvider(LocalCompact provides compact) {
        // Halo suave detrás del avatar.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(primary.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 0.30f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width / 2, size.height * 0.30f),
            )
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(if (compact) 12.dp else 36.dp))
            OrbitAvatar(name = title, photo = caller.photo, phase = phase)
            Spacer(Modifier.height(if (compact) 8.dp else 24.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (caller.name != null && number.isNotBlank()) {
                Text(number, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.7f))
            }
            Spacer(Modifier.height(8.dp))
            StatusLine(shown, phase)
            AnimatedVisibility(visible = other != null) {
                other?.let { o ->
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier.padding(top = 16.dp).clip(CircleShape).clickable { CallManager.swap() },
                    ) {
                        Text(
                            stringResource(R.string.i_other_on_hold, o.number.ifBlank { stringResource(R.string.i_unknown) }),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 4 }) togetherWith
                        (fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 6 })
                },
                contentKey = { it == CallPhase.Incoming || it == CallPhase.SelectSim || it == CallPhase.Ended },
                label = "controles",
            ) { p ->
                when {
                    main == null -> Spacer(Modifier.height(120.dp))
                    p == CallPhase.Incoming -> IncomingControls(main)
                    p == CallPhase.SelectSim -> SimChooser(main)
                    else -> OngoingControls(main, other, audio, onAddCall)
                }
            }
            Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
        }
      }
    }
}

/** Línea de estado bajo el nombre: llamando, en espera, cronómetro o fin. */
@Composable
private fun StatusLine(call: CallInfo?, phase: CallPhase) {
    val elapsed by produceState(0L, call?.connectedAt, phase) {
        while (call != null && call.connectedAt > 0 && phase == CallPhase.Active) {
            value = (System.currentTimeMillis() - call.connectedAt) / 1000
            delay(1_000 - System.currentTimeMillis() % 1_000)
        }
    }
    val text = when (phase) {
        CallPhase.Incoming -> stringResource(R.string.i_incoming)
        CallPhase.Dialing -> stringResource(R.string.i_dialing)
        CallPhase.Connecting, CallPhase.SelectSim -> stringResource(R.string.i_connecting)
        CallPhase.Holding -> stringResource(R.string.i_on_hold)
        CallPhase.Disconnecting -> stringResource(R.string.i_ending)
        CallPhase.Ended -> call?.endReason ?: stringResource(R.string.i_ended)
        CallPhase.Active -> if (call != null && call.connectedAt > 0) formatElapsed(elapsed) else ""
    }
    AnimatedContent(targetState = text, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) }, label = "estado") {
        Text(
            it,
            style = MaterialTheme.typography.titleMedium,
            color = if (phase == CallPhase.Ended) Decline.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.8f),
        )
    }
}

private fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/**
 * Avatar con dos arcos en órbita, como el icono de Nexora: giran despacio durante la
 * llamada, y en una llamada entrante además «laten» ondas hacia fuera.
 */
@Composable
private fun OrbitAvatar(name: String, photo: String?, phase: CallPhase) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val motion = rememberInfiniteTransition(label = "orbita")
    val turn by motion.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(if (phase == CallPhase.Incoming) 2_400 else 9_000, easing = LinearEasing)),
        label = "giro",
    )
    val pulse by motion.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1_600, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulso",
    )
    val ringing = phase == CallPhase.Incoming
    val dim = phase == CallPhase.Holding || phase == CallPhase.Ended
    val compact = LocalCompact.current
    Box(Modifier.size(if (compact) 150.dp else 220.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (ringing) {
                for (k in 0..1) {
                    val f = (pulse + k * 0.5f) % 1f
                    drawCircle(primary.copy(alpha = (1f - f) * 0.35f), radius = r * (0.55f + 0.45f * f), style = Stroke(2.dp.toPx()))
                }
            }
            val arc = Size(r * 1.6f, r * 1.6f)
            val topLeft = Offset(center.x - arc.width / 2, center.y - arc.height / 2)
            rotate(turn) {
                drawArc(tertiary.copy(alpha = if (dim) 0.25f else 0.75f), 200f, 70f, false, topLeft, arc, style = Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawArc(primary.copy(alpha = if (dim) 0.25f else 0.85f), 20f, 70f, false, topLeft, arc, style = Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
        }
        ContactAvatar(name, photo, size = if (compact) 92.dp else 132.dp, modifier = Modifier.graphicsLayer { alpha = if (dim) 0.6f else 1f })
    }
}

// ---------------------------------------------------------------------- entrante

@Composable
private fun IncomingControls(call: CallInfo) {
    var replying by remember { mutableStateOf(false) }
    val motion = rememberInfiniteTransition(label = "contestar")
    val bounce by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "rebote")
    val haptics = LocalHapticFeedback.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = { replying = true }) {
            Icon(Icons.AutoMirrored.Rounded.Message, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.i_reply), color = Color.White)
        }
        Spacer(Modifier.height(if (LocalCompact.current) 8.dp else 20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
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
    if (replying) {
        val replies = listOf(
            stringResource(R.string.i_reply_1), stringResource(R.string.i_reply_2),
            stringResource(R.string.i_reply_3), stringResource(R.string.i_reply_4),
        )
        AlertDialog(
            onDismissRequest = { replying = false },
            title = { Text(stringResource(R.string.i_reply)) },
            text = {
                Column {
                    replies.forEach { text ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(text) },
                            modifier = Modifier.clickable { replying = false; CallManager.reject(call.id, text) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { replying = false }) { Text(stringResource(R.string.i_cancel)) } },
        )
    }
}

// ---------------------------------------------------------------------- SIM

@Composable
private fun SimChooser(call: CallInfo) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.i_choose_sim), color = Color.White, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            call.simChoices.forEach { handle ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { CallManager.selectSim(call.id, handle) },
                ) {
                    Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.SimCard, null, tint = Color.White)
                        Text(DialerRole.simLabel(context, handle), color = Color.White)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        BigRoundButton(Icons.Rounded.CallEnd, stringResource(R.string.i_hang_up), Decline) { CallManager.hangUp(call.id) }
    }
}

// ---------------------------------------------------------------------- en curso

@Composable
private fun OngoingControls(call: CallInfo, other: CallInfo?, audio: AudioInfo, onAddCall: () -> Unit) {
    var keypad by remember { mutableStateOf(false) }
    var digits by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(
            targetState = keypad,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "teclado",
        ) { showKeypad ->
            if (showKeypad) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        digits,
                        color = Color.White,
                        fontSize = 28.sp,
                        maxLines = 1,
                        modifier = Modifier.height(40.dp),
                    )
                    DtmfKeypad(onDigit = { d -> digits = (digits + d).takeLast(24) }, callId = call.id)
                    TextButton(onClick = { keypad = false }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White)
                        Text(stringResource(R.string.i_hide_keypad), color = Color.White)
                    }
                }
            } else {
                ControlGrid(call, other, audio, onKeypad = { keypad = true }, onAddCall = onAddCall)
            }
        }
        Spacer(Modifier.height(if (LocalCompact.current) 10.dp else 20.dp))
        BigRoundButton(Icons.Rounded.CallEnd, stringResource(R.string.i_hang_up), Decline) { CallManager.hangUp(call.id) }
    }
}

@Composable
private fun ControlGrid(call: CallInfo, other: CallInfo?, audio: AudioInfo, onKeypad: () -> Unit, onAddCall: () -> Unit) {
    var routeMenu by remember { mutableStateOf(false) }
    val hasExternalAudio = audio.supports(CallAudioState.ROUTE_BLUETOOTH) || audio.supports(CallAudioState.ROUTE_WIRED_HEADSET)
    val routeIcon = when (audio.route) {
        CallAudioState.ROUTE_BLUETOOTH -> Icons.Rounded.BluetoothAudio
        CallAudioState.ROUTE_WIRED_HEADSET -> Icons.Rounded.Headset
        CallAudioState.ROUTE_SPEAKER -> Icons.AutoMirrored.Rounded.VolumeUp
        else -> Icons.Rounded.PhoneInTalk
    }
    val gap = if (LocalCompact.current) 10.dp else 18.dp
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            ToggleButton(Icons.Rounded.MicOff, stringResource(R.string.i_mute), checked = audio.muted) { CallManager.setMuted(!audio.muted) }
            ToggleButton(Icons.Rounded.Dialpad, stringResource(R.string.i_keypad), checked = false, onClick = onKeypad)
            Box {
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
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            ToggleButton(
                Icons.Rounded.Pause, stringResource(R.string.i_hold),
                checked = call.phase == CallPhase.Holding, enabled = call.canHold,
            ) { CallManager.setHold(call.id, call.phase != CallPhase.Holding) }
            if (other != null) {
                ToggleButton(Icons.Rounded.SwapCalls, stringResource(R.string.i_swap), checked = false) { CallManager.swap() }
                ToggleButton(Icons.Rounded.CallMerge, stringResource(R.string.i_merge), checked = false, enabled = call.canMerge) { CallManager.merge() }
            } else {
                ToggleButton(Icons.Rounded.AddIcCall, stringResource(R.string.i_add_call), checked = false, onClick = onAddCall)
                Spacer(Modifier.width(76.dp))
            }
        }
    }
}

@Composable
private fun DtmfKeypad(onDigit: (Char) -> Unit, callId: String) {
    val keys = listOf("123", "456", "789", "*0#")
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { digit ->
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .size(if (LocalCompact.current) 54.dp else 68.dp)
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
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        if (checked) Color.White else Color.White.copy(alpha = if (enabled) 0.12f else 0.05f),
        label = "fondo",
    )
    val tint by animateColorAsState(
        if (checked) Color(0xFF0A0E1F) else Color.White.copy(alpha = if (enabled) 1f else 0.35f),
        label = "icono",
    )
    val size = if (LocalCompact.current) 56.dp else 68.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(background)
                .clickable(enabled = enabled, onClick = onClick)
                .semantics {
                    role = Role.Switch
                    stateDescription = if (checked) "activado" else "desactivado"
                },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = if (enabled) 0.85f else 0.35f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun BigRoundButton(
    icon: ImageVector,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = if (LocalCompact.current) 64.dp else 76.dp,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(
            Modifier
                .size(size)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(color)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(34.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
    }
}
