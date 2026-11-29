package app.vinculo.feature.messaging.media

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.vinculo.core.data.VinculoFileProvider
import app.vinculo.core.designsystem.component.LocalPhotoProvider
import app.vinculo.feature.messaging.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Visor de adjuntos: imágenes con zoom, reproductor de vídeo y de audio, guardar y compartir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaViewerScreen(uri: String, mimeType: String, name: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val fileName = name ?: ("adjunto." + mimeType.substringAfter('/'))
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { target ->
        if (target != null) {
            val ok = runCatching {
                context.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                    context.contentResolver.openOutputStream(target)?.use { input.copyTo(it) }
                }
            }.isSuccess
            if (ok) Toast.makeText(context, R.string.m_saved, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = { Text(fileName, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.m_back)) } },
                actions = {
                    IconButton(onClick = { save.launch(fileName) }) { Icon(Icons.Rounded.Download, stringResource(R.string.m_save)) }
                    IconButton(onClick = { share(context, uri, mimeType, fileName) }) { Icon(Icons.Rounded.Share, stringResource(R.string.m_share)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).background(Color.Black), contentAlignment = Alignment.Center) {
            when {
                mimeType.startsWith("image/") -> ZoomableImage(uri)
                mimeType.startsWith("video/") -> VideoPlayer(uri)
                mimeType.startsWith("audio/") -> AudioPlayer(uri, fileName)
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, null, tint = Color.White, modifier = Modifier.size(72.dp))
                    Text(fileName, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(uri: String) {
    val provider = LocalPhotoProvider.current
    val px = with(LocalDensity.current) { (LocalConfiguration.current.screenHeightDp.dp).roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, uri) { value = provider.load(uri, px) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    bitmap?.let {
        Image(
            it,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        if (scale > 1f) { offsetX += pan.x; offsetY += pan.y } else { offsetX = 0f; offsetY = 0f }
                    }
                }
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
        )
    }
}

@Composable
private fun VideoPlayer(uri: String) {
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { ctx ->
            VideoView(ctx).apply {
                val controller = MediaController(ctx)
                controller.setAnchorView(this)
                setMediaController(controller)
                setVideoURI(Uri.parse(uri))
                setOnPreparedListener { start() }
            }
        },
        onRelease = { it.stopPlayback() },
    )
}

@Composable
private fun AudioPlayer(uri: String, name: String) {
    val context = LocalContext.current
    val player = remember(uri) { runCatching { MediaPlayer.create(context, Uri.parse(uri)) }.getOrNull() }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    DisposableEffect(player) {
        player?.setOnCompletionListener { playing = false; progress = 0f }
        onDispose { player?.release() }
    }
    LaunchedEffect(playing) {
        while (playing && isActive) {
            player?.let { if (it.duration > 0) progress = it.currentPosition.toFloat() / it.duration }
            delay(250)
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier.padding(32.dp),
    ) {
        Icon(Icons.Rounded.AudioFile, null, tint = Color.White, modifier = Modifier.size(96.dp))
        Text(name, color = Color.White, style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        FilledIconButton(
            onClick = {
                val p = player ?: return@FilledIconButton
                if (playing) p.pause() else p.start()
                playing = !playing
            },
            modifier = Modifier.size(72.dp),
        ) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (playing) R.string.m_pause else R.string.m_play),
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

/** Copia el adjunto a una carpeta temporal propia y lo comparte con permiso de lectura puntual. */
private fun share(context: Context, uri: String, mimeType: String, name: String) {
    runCatching {
        val dir = VinculoFileProvider.dir(context, "compartir")
        dir.listFiles()?.forEach { it.delete() } // no acumular copias
        val safeName = name.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val file = File(dir, safeName)
        context.contentResolver.openInputStream(Uri.parse(uri))?.use { input -> file.outputStream().use { input.copyTo(it) } }
        val shared = VinculoFileProvider.uriFor(context, file)
        val intent = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, shared)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null))
    }
}
