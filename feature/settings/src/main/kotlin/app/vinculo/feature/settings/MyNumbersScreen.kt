package app.vinculo.feature.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.data.SimCards
import kotlinx.coroutines.launch
import app.vinculo.core.model.UssdText
import app.vinculo.core.model.ServiceCode
import app.vinculo.core.model.OperatorRegistry
import app.vinculo.core.model.MmiClassifier
import app.vinculo.core.model.CodeKind
import app.vinculo.core.model.CodeCategory
import app.vinculo.core.data.ServiceCodeStore
import app.vinculo.core.calls.CodeRunner
import app.vinculo.core.calls.CodeOutcome
import app.vinculo.core.calls.CodeError
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import app.vinculo.core.data.SimLine
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.designsystem.component.NexoraScreen
import app.vinculo.core.model.PhoneNumbers

/**
 * «Mis números»: cada SIM (SIM 1, SIM 2) con su operador y su número. Android solo da el
 * número si el operador lo guardó en la SIM; si no, el usuario lo escribe una vez aquí.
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
    var editing by remember { mutableStateOf<SimLine?>(null) }
    val codes by remember { ServiceCodeStore.get(context) }.codes.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var detection by remember { mutableStateOf<Detection?>(null) }
    var pendingDetect by remember { mutableStateOf<Pair<SimLine, ServiceCode>?>(null) }
    fun detect(line: SimLine, code: ServiceCode) {
        detection = Detection.Running(line, code)
        scope.launch {
            val outcome = CodeRunner.run(context, code.code, line)
            val region = line.countryIso.uppercase().ifBlank { PhoneNumbers.DEFAULT_REGION }
            detection = when (outcome) {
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
    // Código «Mi número» de la biblioteca del operador de la SIM (detectado o elegido a mano).
    fun numberCodeFor(line: SimLine): ServiceCode? {
        val chosen = s.simOperators[line.slot]
        val op = if (chosen != null) OperatorRegistry.byKey(chosen) else line.operator
        val lib = op?.library ?: return null
        return codes.firstOrNull { it.library == lib && it.category == CodeCategory.Number && !it.hidden && MmiClassifier.analyze(it.code).kind == CodeKind.Ussd }
    }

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
                item {
                    NoticeBox(stringResource(R.string.mn_permission), stringResource(R.string.mn_allow)) {
                        permissions.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS))
                    }
                }
            }
            if (lines.isEmpty() && hasPermission) {
                item {
                    EmptyState(icon = Icons.Rounded.SimCard, title = stringResource(R.string.mn_none_title), message = stringResource(R.string.mn_none_message))
                }
            }
            items(lines, key = { it.subscriptionId }) { line ->
                val manual = s.simNumbers[line.slot].orEmpty()
                val number = line.detectedNumber.ifBlank { manual }
                SimCardView(
                    line = line,
                    number = number,
                    fromSim = line.detectedNumber.isNotBlank(),
                    onEdit = { editing = line },
                    detectCode = if (line.detectedNumber.isBlank()) numberCodeFor(line)?.code else null,
                    onDetect = {
                        val code = numberCodeFor(line) ?: return@SimCardView
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                            detect(line, code)
                        } else {
                            pendingDetect = line to code
                            callPermission.launch(Manifest.permission.CALL_PHONE)
                        }
                    },
                    onCopy = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.mn_title), PhoneNumbers.display(number)))
                        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.mn_copied, Toast.LENGTH_SHORT).show()
                    },
                    onShare = {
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

    detection?.let { d ->
        DetectionDialog(
            d,
            onSave = { number -> viewModel.setSimNumber(d.line.slot, number); detection = null },
            onWrite = { detection = null; editing = d.line },
            onDismiss = { detection = null },
        )
    }

    editing?.let { line ->
        var text by remember(line.slot) { mutableStateOf(s.simNumbers[line.slot].orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.mn_edit_title, line.slot + 1)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { c -> c.isDigit() || c in "+ -()" }.take(24) },
                    label = { Text(stringResource(R.string.mn_number)) },
                    placeholder = { Text("+504 9964-3422") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = text.trim()
                    viewModel.setSimNumber(line.slot, PhoneNumbers.toE164(clean) ?: clean)
                    editing = null
                }) { Text(stringResource(R.string.tn_save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.st_cancel)) } },
        )
    }
}

@Composable
private fun SimCardView(
    line: SimLine,
    number: String,
    fromSim: Boolean,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    detectCode: String? = null,
    onDetect: () -> Unit = {},
) {
    val primary = MaterialTheme.colorScheme.primary
    val tint = if (line.color != 0) Color(line.color).copy(alpha = 1f) else primary
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.35f), tint.copy(alpha = 0.08f))))
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tint), contentAlignment = Alignment.Center) {
                        Text("${line.slot + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(stringResource(R.string.mn_sim, line.slot + 1), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            listOf(line.carrier, line.name).filter(String::isNotBlank).distinct().joinToString(" · ").ifBlank { stringResource(R.string.mn_no_carrier) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
                if (number.isNotBlank()) {
                    Text(PhoneNumbers.display(number), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(if (fromSim) R.string.mn_from_sim else R.string.mn_manual),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onCopy) { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.mn_copy)) }
                        TextButton(onClick = onShare) { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.mn_share)) }
                        if (!fromSim && detectCode != null) {
                            TextButton(onClick = onDetect) { Text(stringResource(R.string.mn_verify)) }
                        }
                        if (!fromSim) {
                            TextButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.mn_edit)) }
                        }
                    }
                } else {
                    Text(stringResource(R.string.mn_unknown), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onEdit) { Text(stringResource(R.string.mn_write)) }
                        if (detectCode != null) {
                            OutlinedButton(onClick = onDetect, modifier = Modifier.testTag("detectar_numero_${line.slot}")) {
                                Text(stringResource(R.string.mn_detect, detectCode))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

/** Estado de «Detectar con el código del operador». */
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
private fun DetectionDialog(d: Detection, onSave: (String) -> Unit, onWrite: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
                    is Detection.Failed -> Text(stringResource(detectionError(d.error)))
                }
            }
        },
        confirmButton = {
            when {
                d is Detection.Answer && d.number != null ->
                    TextButton(onClick = { onSave(d.number) }, modifier = Modifier.testTag("guardar_numero_detectado")) { Text(stringResource(R.string.tn_save)) }
                d is Detection.Running -> {}
                else -> TextButton(onClick = onWrite) { Text(stringResource(R.string.mn_write)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(if (d is Detection.Running) R.string.st_cancel else R.string.mn_close)) } },
    )
}

private fun detectionError(e: CodeError): Int = when (e) {
    CodeError.NoPermission -> R.string.mn_err_permission
    CodeError.NoSim, CodeError.SimNotReady -> R.string.mn_err_sim
    CodeError.OperatorRejected -> R.string.mn_err_rejected
    CodeError.ServiceUnavailable -> R.string.mn_err_unavailable
    CodeError.NotConfirmed -> R.string.mn_err_timeout
    else -> R.string.mn_err_generic
}
