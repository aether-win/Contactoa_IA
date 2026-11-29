package app.vinculo.feature.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.ToneKind
import app.vinculo.core.data.TonePreview
import app.vinculo.core.designsystem.component.NexoraScreen
import app.vinculo.core.designsystem.component.SectionCard

/**
 * Elegir el tono de llamada o de mensaje: el predeterminado de Android, los tonos del
 * sistema y los propios añadidos desde un archivo. Cada uno tiene botón para escucharlo.
 */
@Composable
fun TonePickerRoute(viewModel: SoundsViewModel, kind: ToneKind, onBack: () -> Unit) {
    val s by viewModel.appSettings.collectAsStateWithLifecycle()
    val system by viewModel.systemTones.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val preview = remember { TonePreview(context) }
    var playing by remember { mutableStateOf<String?>(null) }
    DisposableEffect(preview) {
        preview.onStopped = { playing = null }
        onDispose { preview.stop() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { preview.stop() }
    LaunchedEffect(kind) { viewModel.loadTones(kind) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { m ->
            val text = when (m) {
                is ToneMessage.Added -> context.getString(R.string.tn_added, m.title)
                ToneMessage.NotAudio -> context.getString(R.string.tn_not_audio)
                ToneMessage.TooBig -> context.getString(R.string.tn_too_big)
                ToneMessage.Failed -> context.getString(R.string.tn_failed)
                ToneMessage.NoSound -> context.getString(R.string.tn_no_sound)
                ToneMessage.UnsupportedVideo -> context.getString(R.string.tn_video_format)
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.import(kind, it) } }

    val selected = if (kind == ToneKind.Call) s.callRingtone else s.messageTone
    val toggle: (String) -> Unit = { stored ->
        if (playing == stored) {
            preview.stop()
        } else {
            val uri = viewModel.uriToPlay(kind, stored)
            if (uri != null) {
                preview.play(uri, kind)
                playing = stored
            }
        }
    }
    val choose: (String) -> Unit = { stored -> viewModel.choose(kind, stored) }

    NexoraScreen(
        title = stringResource(if (kind == ToneKind.Call) R.string.tn_call_title else R.string.tn_message_title),
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.st_back)) } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(stringResource(R.string.tn_mine)) {
                    ListItem(
                        modifier = Modifier.clickable { picker.launch(arrayOf("audio/*", "application/ogg", "video/*")) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Rounded.AudioFile, null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(stringResource(R.string.tn_add_file), color = MaterialTheme.colorScheme.primary) },
                        supportingContent = { Text(stringResource(R.string.tn_add_file_hint)) },
                    )
                    s.customTones.forEach { tone ->
                        ToneRow(
                            title = tone.title,
                            selected = selected == tone.uri,
                            playing = playing == tone.uri,
                            onSelect = { choose(tone.uri) },
                            onPlay = { toggle(tone.uri) },
                            onDelete = {
                                if (playing == tone.uri) preview.stop()
                                viewModel.removeCustom(tone.uri)
                            },
                        )
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.tn_general)) {
                    ToneRow(
                        title = stringResource(R.string.tn_default),
                        subtitle = stringResource(R.string.tn_default_hint),
                        selected = selected.isBlank(),
                        playing = playing == "",
                        onSelect = { choose("") },
                        onPlay = { toggle("") },
                    )
                    if (kind == ToneKind.Message) {
                        ToneRow(
                            title = stringResource(R.string.tn_silent),
                            selected = selected == AppSettings.SILENT_TONE,
                            playing = false,
                            icon = Icons.Rounded.MusicOff,
                            onSelect = { choose(AppSettings.SILENT_TONE) },
                            onPlay = null,
                        )
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.tn_system)) {
                    val list = system[kind]
                    if (list == null) {
                        Box(Modifier.padding(24.dp)) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
                    }
                    list.orEmpty().forEach { tone ->
                        ToneRow(
                            title = tone.title,
                            selected = selected == tone.uri,
                            playing = playing == tone.uri,
                            onSelect = { choose(tone.uri) },
                            onPlay = { toggle(tone.uri) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToneRow(
    title: String,
    selected: Boolean,
    playing: Boolean,
    onSelect: () -> Unit,
    onPlay: (() -> Unit)?,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier.clickable(role = Role.RadioButton, onClick = onSelect),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        headlineContent = { Text(title, maxLines = 1) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = {
            androidx.compose.foundation.layout.Row {
                onDelete?.let { delete ->
                    IconButton(onClick = delete) { Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.tn_delete)) }
                }
                when {
                    onPlay != null -> FilledTonalIconButton(onClick = onPlay, shape = CircleShape) {
                        AnimatedContent(playing, label = "reproducir") { on ->
                            Icon(
                                if (on) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                stringResource(if (on) R.string.tn_stop else R.string.tn_play),
                            )
                        }
                    }
                    icon != null -> Icon(icon, null, modifier = Modifier.padding(12.dp))
                }
            }
        },
    )
}
