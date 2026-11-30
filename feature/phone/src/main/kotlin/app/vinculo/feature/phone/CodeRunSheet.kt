package app.vinculo.feature.phone

import app.vinculo.core.calls.CodeRunner
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import android.os.SystemClock
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.vinculo.core.calls.CodeError
import app.vinculo.core.calls.CodeMethod
import app.vinculo.core.calls.CodeOutcome
import app.vinculo.core.data.SimLine
import app.vinculo.core.model.PhoneNumbers
import app.vinculo.core.model.UssdText

/** Estado de un código enviado desde el marcador. */
internal sealed interface CodeRun {
    val code: String
    /** Hay dos SIM y no se sabe por cuál enviarlo: se pregunta. */
    data class ChooseSim(override val code: String, val sims: List<SimCodes>) : CodeRun
    data class Running(override val code: String, val sim: SimCodes?) : CodeRun
    data class Done(override val code: String, val sim: SimCodes?, val outcome: CodeOutcome) : CodeRun
}

/**
 * Hoja con el envío de un código: SIM que se usa, «Enviando…», la respuesta del operador
 * (solo si Android la confirma) o el diagnóstico del error con alternativas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CodeRunSheet(
    run: CodeRun,
    onChooseSim: (SimCodes) -> Unit,
    onRetry: () -> Unit,
    onSystemDialog: () -> Unit,
    onOpenSystemDialer: () -> Unit,
    onSaveNumber: (SimLine, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp).navigationBarsPadding().testTag("hoja_codigo")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(run.code, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                val sim = (run as? CodeRun.Running)?.sim ?: (run as? CodeRun.Done)?.sim
                sim?.let { SimTag(it) }
            }
            Spacer(Modifier.height(12.dp))
            AnimatedContent(targetState = run, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, contentKey = { it::class }, label = "codigo") { r ->
                when (r) {
                    is CodeRun.ChooseSim -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.cr_choose_sim), style = MaterialTheme.typography.bodyLarge)
                        r.sims.forEach { s ->
                            OutlinedButton(onClick = { onChooseSim(s) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.SimCard, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.cp_sim_chip, s.sim.slot + 1, s.operator?.name ?: s.sim.carrier.ifBlank { "?" }))
                            }
                        }
                    }
                    is CodeRun.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(16.dp))
                        Text(stringResource(R.string.cr_sending), style = MaterialTheme.typography.bodyLarge)
                    }
                    is CodeRun.Done -> Outcome(r, onRetry, onSystemDialog, onOpenSystemDialer, onSaveNumber, onDismiss) { text ->
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(r.code, text))
                    }
                }
            }
        }
    }
}

@Composable
private fun SimTag(s: SimCodes) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SimCard, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.cp_sim_chip, s.sim.slot + 1, s.operator?.name ?: s.sim.carrier.ifBlank { "?" }),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun Outcome(
    r: CodeRun.Done,
    onRetry: () -> Unit,
    onSystemDialog: () -> Unit,
    onOpenSystemDialer: () -> Unit,
    onSaveNumber: (SimLine, String) -> Unit,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
) {
    when (val o = r.outcome) {
        is CodeOutcome.Response -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.cr_response), style = MaterialTheme.typography.titleMedium)
            }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                SelectionContainer {
                    Text(
                        o.text.ifBlank { stringResource(R.string.cr_response_empty) },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(16.dp).testTag("respuesta_ussd"),
                    )
                }
            }
            // Si la respuesta trae un número de teléfono, ofrecer guardarlo como número de la SIM.
            val number = remember(o.text) { UssdText.phoneNumber(o.text) }
            if (number != null && r.sim != null) {
                FilledTonalButton(onClick = { onSaveNumber(r.sim.sim, number) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cr_save_number, PhoneNumbers.display(number), r.sim.sim.slot + 1))
                }
            }
            if (o.menu) {
                Text(stringResource(R.string.cr_menu_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onSystemDialog, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cr_continue_system)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onCopy(o.text) }) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cr_copy))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cr_close)) }
            }
        }
        is CodeOutcome.HandedOff -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(
                    when (o.method) {
                        CodeMethod.SecretCode -> R.string.cr_handed_secret
                        else -> R.string.cr_handed_network
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cr_close)) }
            }
        }
        is CodeOutcome.Failed -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(stringResource(errorTitle(o.error)), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(errorText(o.error)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // Tras un fallo de la API puede seguir abierta la sesión USSD anterior: se espera
            // unos segundos antes de permitir otro envío (sin reintentos automáticos).
            val wait = rememberCooldown(CodeRunner.lastUssdFailureAt, COOLDOWN_MS)
            val waitLabel = if (wait > 0) " · " + stringResource(R.string.cr_wait, wait) else ""
            when (o.error) {
                CodeError.UssdFailed -> {
                    Button(onClick = onSystemDialog, enabled = wait == 0, modifier = Modifier.fillMaxWidth().testTag("abrir_dialogo_sistema")) {
                        Text(stringResource(R.string.cr_try_system) + waitLabel)
                    }
                    OutlinedButton(onClick = onRetry, enabled = wait == 0, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cr_retry)) }
                }
                CodeError.ServiceUnavailable, CodeError.NotConfirmed, CodeError.ExecutionFailed -> {
                    FilledTonalButton(onClick = onRetry, enabled = wait == 0, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cr_retry) + waitLabel) }
                    OutlinedButton(onClick = onSystemDialog, enabled = wait == 0, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cr_try_system)) }
                }
                else -> Unit
            }
            if (o.canOpenSystemDialer) {
                OutlinedButton(onClick = onOpenSystemDialer, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cr_open_system_dialer)) }
            }
            Row {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cr_close)) }
            }
        }
    }
}

private fun errorTitle(e: CodeError): Int = when (e) {
    CodeError.Invalid -> R.string.cr_e_invalid
    CodeError.MissingHash -> R.string.cr_e_missing_hash
    CodeError.TooLong -> R.string.cr_e_too_long
    CodeError.NoPermission -> R.string.cr_e_permission
    CodeError.NoSim -> R.string.cr_e_no_sim
    CodeError.SimNotReady -> R.string.cr_e_sim_not_ready
    CodeError.UssdFailed -> R.string.cr_e_rejected
    CodeError.ServiceUnavailable -> R.string.cr_e_unavailable
    CodeError.RadioOff -> R.string.cr_e_radio_off
    CodeError.Busy -> R.string.cr_e_busy
    CodeError.ChooseSim -> R.string.cr_e_choose_sim
    CodeError.NotConfirmed -> R.string.cr_e_not_confirmed
    CodeError.Restricted -> R.string.cr_e_restricted
    CodeError.NotDefaultDialer -> R.string.cr_e_not_dialer
    CodeError.ExecutionFailed -> R.string.cr_e_failed
}

private fun errorText(e: CodeError): Int = when (e) {
    CodeError.Invalid -> R.string.cr_e_invalid_text
    CodeError.MissingHash -> R.string.cr_e_missing_hash_text
    CodeError.TooLong -> R.string.cr_e_too_long_text
    CodeError.NoPermission -> R.string.cr_e_permission_text
    CodeError.NoSim -> R.string.cr_e_no_sim_text
    CodeError.SimNotReady -> R.string.cr_e_sim_not_ready_text
    CodeError.UssdFailed -> R.string.cr_e_rejected_text
    CodeError.ServiceUnavailable -> R.string.cr_e_unavailable_text
    CodeError.RadioOff -> R.string.cr_e_radio_off_text
    CodeError.Busy -> R.string.cr_e_busy_text
    CodeError.ChooseSim -> R.string.cr_e_choose_sim_text
    CodeError.NotConfirmed -> R.string.cr_e_not_confirmed_text
    CodeError.Restricted -> R.string.cr_e_restricted_text
    CodeError.NotDefaultDialer -> R.string.cr_e_not_dialer_text
    CodeError.ExecutionFailed -> R.string.cr_e_failed_text
}

private const val COOLDOWN_MS = 4_000L

/** Segundos que faltan desde [since] (reloj elapsedRealtime) hasta cumplir [millis]; 0 = listo. */
@Composable
private fun rememberCooldown(since: Long, millis: Long): Int {
    fun left() = if (since == 0L) 0 else ((millis - (SystemClock.elapsedRealtime() - since)).coerceAtLeast(0) + 999).toInt() / 1000
    var seconds by remember(since) { mutableIntStateOf(left()) }
    LaunchedEffect(since) {
        while (seconds > 0) {
            delay(250)
            seconds = left()
        }
    }
    return seconds
}
