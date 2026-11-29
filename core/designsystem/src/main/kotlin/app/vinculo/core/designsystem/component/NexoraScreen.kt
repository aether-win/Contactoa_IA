package app.vinculo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pantalla principal de Nexora: cabecera grande pensada para usar con una mano.
 * El título ocupa la parte alta (cerca de un tercio de la pantalla) y queda abajo, al
 * alcance del pulgar; al desplazar el contenido se pliega en una barra compacta.
 *
 * En modo selección solo cambia el texto del título ([selectionTitle]) y las acciones:
 * la cabecera mantiene su altura, así la lista no salta.
 *
 * [content] debe ser desplazable (LazyColumn, verticalScroll) para que la cabecera se pliegue.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexoraScreen(
    title: String,
    modifier: Modifier = Modifier,
    selectionTitle: String? = null,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    contentWindowInsets: WindowInsets = WindowInsets(0, 0, 0, 0),
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val expandedHeight: Dp = (screenHeight * 0.27f).coerceIn(152.dp, 280.dp)
    val headline = selectionTitle ?: title
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = contentWindowInsets,
        topBar = {
            LargeTopAppBar(
                title = {
                    // Cambio suave entre el título normal y el de selección (sin cambiar la altura).
                    AnimatedContent(
                        targetState = headline,
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 }) togetherWith
                                (fadeOut(tween(120)) + slideOutVertically(tween(180)) { -it / 3 })
                        },
                        label = "titulo",
                    ) { text ->
                        Text(
                            text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                },
                navigationIcon = navigationIcon,
                actions = actions,
                expandedHeight = expandedHeight,
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = floatingActionButton,
        containerColor = MaterialTheme.colorScheme.background,
        content = content,
    )
}

/** Radio de los grupos de filas (tarjetas redondeadas). */
val NexoraGroupRadius: Dp = 26.dp

/** Forma de una fila dentro de un grupo: redondeada solo arriba en la primera y abajo en la última. */
fun nexoraGroupShape(index: Int, count: Int): Shape {
    val top = if (index == 0) NexoraGroupRadius else 0.dp
    val bottom = if (index == count - 1) NexoraGroupRadius else 0.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * Fila de un grupo: márgenes laterales, fondo de tarjeta y esquinas según su posición.
 * Las filas consecutivas de un mismo grupo forman una sola tarjeta con separadores finos.
 */
@Composable
fun Modifier.nexoraGroupItem(index: Int, count: Int, selected: Boolean = false): Modifier =
    this
        .padding(horizontal = 12.dp)
        .clip(nexoraGroupShape(index, count))
        .background(
            if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        )

/** Separador fino entre filas de un grupo, dentro de la tarjeta (no se dibuja tras la última). */
@Composable
fun NexoraGroupDivider(index: Int, count: Int, startIndent: Dp = 72.dp) {
    if (index < count - 1) {
        Box(Modifier.fillMaxWidth().padding(start = startIndent, end = 16.dp)) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

/** Título pequeño encima de un grupo («Favoritos», «A»…), alineado con la tarjeta. */
@Composable
fun NexoraGroupHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 8.dp),
    )
}

/** Margen inferior estándar para que el último elemento no quede bajo el botón flotante. */
val NexoraListBottomPadding = PaddingValues(bottom = 104.dp)
