package app.vinculo.core.designsystem.component

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vinculo.core.designsystem.theme.avatarTones
import kotlin.math.abs

/** Origen de imágenes desacoplado de la capa de datos. Lo provee el módulo :app. */
fun interface PhotoProvider {
    suspend fun load(uri: String, sizePx: Int): ImageBitmap?
}

val LocalPhotoProvider = staticCompositionLocalOf { PhotoProvider { _, _ -> null } }

/**
 * Avatar circular: muestra la foto si existe y, mientras tanto o si no hay,
 * las iniciales sobre un color estable derivado del nombre.
 */
@Composable
fun ContactAvatar(
    name: String,
    photoUri: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val provider = LocalPhotoProvider.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val photo by produceState<ImageBitmap?>(null, photoUri, sizePx) {
        value = photoUri?.let { provider.load(it, sizePx) }
    }

    Box(
        modifier = modifier.size(size).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = photo, label = "avatar") { bitmap ->
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size),
                )
            } else {
                Initials(name, size)
            }
        }
    }
}

@Composable
private fun Initials(name: String, size: Dp) {
    val tone = toneFor(name)
    Box(
        modifier = Modifier.size(size).background(tone.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialsOf(name),
            color = tone,
            fontWeight = FontWeight.SemiBold,
            fontSize = (size.value * 0.38f).sp,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

private fun toneFor(name: String): Color = avatarTones[abs(name.hashCode()) % avatarTones.size]

/** "Ana María López" -> "AL"; "+504 9999" -> "#". */
internal fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.firstOrNull()?.isLetter() == true }
    return when {
        words.isEmpty() -> "#"
        words.size == 1 -> words[0].take(1).uppercase()
        else -> (words.first().take(1) + words.last().take(1)).uppercase()
    }
}
