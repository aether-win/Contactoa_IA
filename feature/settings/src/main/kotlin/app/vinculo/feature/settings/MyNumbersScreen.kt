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
private fun SimCardView(line: SimLine, number: String, fromSim: Boolean, onEdit: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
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
                        if (!fromSim) {
                            TextButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.mn_edit)) }
                        }
                    }
                } else {
                    Text(stringResource(R.string.mn_unknown), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onEdit) { Text(stringResource(R.string.mn_write)) }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}
