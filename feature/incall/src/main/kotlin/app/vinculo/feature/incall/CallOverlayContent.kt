package app.vinculo.feature.incall

import android.telecom.CallAudioState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.calls.CallInfo
import app.vinculo.core.calls.CallManager
import app.vinculo.core.calls.CallPhase
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.designsystem.component.ContactAvatar

private val CapsuleColor = Color(0xFF10142A)
private val CapsuleBorder = Color.White.copy(alpha = 0.10f)

/**
 * Contenido de la ventana flotante: cápsula (mini ventana) o tarjeta (ventana emergente).
 * Al tocar la cápsula se abre la tarjeta con todos los controles; la flecha la recoge.
 * Después de contestar se convierte en un control de la llamada en curso.
 */
@Composable
fun CallOverlayContent(
    style: IncomingCallStyle,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    quickReplies: List<String>,
    onOpenFullScreen: () -> Unit,
) {
    val calls by CallManager.calls.collectAsStateWithLifecycle()
    val audio by CallManager.audio.collectAsStateWithLifecycle()
    var last by remember { mutableStateOf<CallInfo?>(null) }
    val main = CallManager.primary(calls)
    if (main != null) last = main
    val call = main ?: last ?: return
    val phase = main?.phase ?: CallPhase.Ended

    // Entra con animación pero con su tamaño real desde el primer fotograma: la ventana se
    // ajusta al contenido y con tamaño 0 Android no la mostraría.
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }

    val screenWidth = LocalConfiguration.current.screenWidthDp
    val cardWidth = (screenWidth - 24).coerceAtMost(420).dp

    AnimatedVisibility(
        visibleState = appear,
        enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(tween(180)),
    ) {
        // La ventana se ajusta al contenido: cambiar su tamaño en cada fotograma da tirones.
        // Por eso el tamaño cambia de una vez (snap) y lo que se anima es el contenido:
        // aparece desde arriba con un zoom y desvanecido suaves (resorte), como una cápsula viva.
        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                val top = TransformOrigin(0.5f, 0f)
                (fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.86f, transformOrigin = top)) togetherWith
                    (fadeOut(tween(90)) + scaleOut(tween(120), targetScale = 0.94f, transformOrigin = top)) using
                    SizeTransform(clip = false) { _, _ -> snap() }
            },
            label = "cápsula",
        ) { open ->
            if (open) {
                OverlayCard(
                    call = call,
                    phase = phase,
                    muted = audio.muted,
                    speaker = audio.route == CallAudioState.ROUTE_SPEAKER,
                    replies = quickReplies(quickReplies),
                    width = cardWidth,
                    canCollapse = true,
                    onCollapse = { onExpandedChange(false) },
                    onOpenFullScreen = onOpenFullScreen,
                )
            } else {
                OverlayCapsule(call, phase, onExpand = { onExpandedChange(true) })
            }
        }
    }
    // En «ventana emergente» la llamada empieza abierta; en «mini» empieza como cápsula.
    LaunchedEffect(style) { if (style == IncomingCallStyle.Popup) onExpandedChange(true) }
}

/** Mini ventana: cápsula con foto, nombre y botones de contestar/rechazar o colgar. */
@Composable
private fun OverlayCapsule(call: CallInfo, phase: CallPhase, onExpand: () -> Unit) {
    val caller = rememberCaller(call.number)
    val name = caller.name ?: call.number.takeIf(String::isNotBlank)?.let(::prettyNumber) ?: stringResource(R.string.i_unknown)
    val elapsed = rememberElapsed(call, phase)
    val ringing = phase == CallPhase.Incoming
    val pulse = if (ringing) {
        rememberInfiniteTransition(label = "pulso").animateFloat(
            0.35f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "luz",
        ).value
    } else 1f
    Row(
        Modifier
            .shadow(12.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(CapsuleColor)
            .border(1.dp, CapsuleBorder, CircleShape)
            .clickable(onClick = onExpand)
            .semantics { contentDescription = name }
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .widthIn(max = 340.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Accept.copy(alpha = if (ringing) 0.35f * pulse else 0f)))
            ContactAvatar(name, caller.photo, size = 34.dp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.widthIn(min = 60.dp, max = 170.dp)) {
            Text(name, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when (phase) {
                    CallPhase.Incoming -> stringResource(R.string.i_incoming)
                    CallPhase.Active -> formatElapsed(elapsed)
                    CallPhase.Holding -> stringResource(R.string.i_on_hold)
                    CallPhase.Ended, CallPhase.Disconnecting -> stringResource(R.string.i_ended)
                    else -> stringResource(R.string.i_dialing)
                },
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(10.dp))
        when (phase) {
            CallPhase.Incoming -> {
                CircleAction(Icons.Rounded.CallEnd, stringResource(R.string.i_decline), Decline, 36) { CallManager.reject(call.id) }
                Spacer(Modifier.width(8.dp))
                CircleAction(Icons.Rounded.Call, stringResource(R.string.i_answer), Accept, 36) { CallManager.answer(call.id) }
            }
            CallPhase.Ended -> Spacer(Modifier.width(4.dp))
            else -> CircleAction(Icons.Rounded.CallEnd, stringResource(R.string.i_hang_up), Decline, 36) { CallManager.hangUp(call.id) }
        }
    }
}

/** Ventana emergente pequeña: tarjeta con datos de la llamada y controles. */
@Composable
private fun OverlayCard(
    call: CallInfo,
    phase: CallPhase,
    muted: Boolean,
    speaker: Boolean,
    replies: List<String>,
    width: androidx.compose.ui.unit.Dp,
    canCollapse: Boolean,
    onCollapse: () -> Unit,
    onOpenFullScreen: () -> Unit,
) {
    val caller = rememberCaller(call.number)
    val number = call.number.takeIf(String::isNotBlank)?.let(::prettyNumber)
    val name = caller.name ?: number ?: stringResource(R.string.i_unknown)
    val elapsed = rememberElapsed(call, phase)
    var replying by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .width(width)
            .shadow(16.dp, shape, clip = false)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(NightTop, CapsuleColor)))
            .border(1.dp, CapsuleBorder, shape)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ContactAvatar(name, caller.photo, size = 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        when (phase) {
                            CallPhase.Incoming -> stringResource(R.string.i_incoming)
                            CallPhase.Active -> formatElapsed(elapsed)
                            CallPhase.Holding -> stringResource(R.string.i_on_hold)
                            CallPhase.Ended, CallPhase.Disconnecting -> stringResource(R.string.i_ended)
                            else -> stringResource(R.string.i_dialing)
                        },
                        number.takeIf { caller.name != null } ?: if (call.number.isNotBlank() && caller.name == null) stringResource(R.string.i_not_saved) else null,
                    ).joinToString(" · "),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SmallIcon(Icons.Rounded.OpenInFull, stringResource(R.string.i_open_full), onOpenFullScreen)
            if (canCollapse) SmallIcon(Icons.Rounded.ExpandLess, stringResource(R.string.i_collapse), onCollapse)
        }
        Spacer(Modifier.height(14.dp))
        when (phase) {
            CallPhase.Incoming -> {
                AnimatedVisibility(replying, enter = fadeIn(tween(160)), exit = fadeOut(tween(90))) {
                    Column(Modifier.padding(bottom = 10.dp)) {
                        replies.forEach { text ->
                            Text(
                                text,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { CallManager.reject(call.id, text) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallIcon(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.i_reply)) { replying = !replying }
                    PillButton(Icons.Rounded.CallEnd, stringResource(R.string.i_decline), Decline, Modifier.weight(1f)) { CallManager.reject(call.id) }
                    PillButton(Icons.Rounded.Call, stringResource(R.string.i_answer), Accept, Modifier.weight(1f)) { CallManager.answer(call.id) }
                }
            }
            CallPhase.Ended -> Unit
            else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ToggleCircle(Icons.Rounded.MicOff, stringResource(R.string.i_mute), muted) { CallManager.setMuted(!muted) }
                ToggleCircle(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.i_speaker), speaker) { CallManager.toggleSpeaker() }
                PillButton(Icons.Rounded.CallEnd, stringResource(R.string.i_hang_up), Decline, Modifier.weight(1f)) { CallManager.hangUp(call.id) }
            }
        }
    }
}

@Composable
private fun CircleAction(icon: ImageVector, label: String, color: Color, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size((size * 0.55f).dp)) }
}

@Composable
private fun PillButton(icon: ImageVector, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(46.dp).clip(CircleShape).background(color).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun ToggleCircle(icon: ImageVector, label: String, checked: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (checked) Color.White else Color.White.copy(alpha = 0.12f), label = "fondo")
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = if (checked) CapsuleColor else Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun SmallIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick).graphicsLayer { alpha = 0.9f },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp)) }
}
