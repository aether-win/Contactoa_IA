package app.vinculo.feature.phone

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vinculo.core.designsystem.component.color
import app.vinculo.core.designsystem.component.label
import app.vinculo.core.designsystem.component.vector
import app.vinculo.core.model.CodeCategory
import app.vinculo.core.model.ServiceCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Elemento de la lista del panel: cabecera de sección, pareja de favoritos o código. */
private sealed interface PanelRow {
    val key: String
    data class Header(val title: Int?, val favorites: Boolean) : PanelRow {
        override val key get() = "h_" + (title ?: 0) + favorites
    }
    /** Favoritos: dos por fila, como accesos destacados. */
    data class Favorites(val codes: List<ServiceCode>, val index: Int) : PanelRow {
        override val key get() = "f_" + codes.joinToString("_") { it.id }
    }
    data class Item(val code: ServiceCode, val index: Int, val last: Boolean) : PanelRow {
        override val key get() = "c_" + code.id
    }
}

/**
 * Panel «Códigos» del marcador. Se despliega hacia arriba desde el botón «Códigos» (abajo a
 * la izquierda, junto al de llamar). Arriba los favoritos como accesos destacados y debajo el
 * resto por categorías, en una lista compacta con desplazamiento. Tocar un código lo escribe
 * en el marcador (no lo envía) y cierra el panel.
 */
@Composable
internal fun CodesPanel(
    state: CodesPanelState,
    selectedSlot: Int?,
    onSelectSlot: (Int) -> Unit,
    onPick: (ServiceCode, SimCodes?) -> Unit,
    onManage: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = state.sims.firstOrNull { it.sim.slot == selectedSlot } ?: state.sims.firstOrNull()
    Surface(
        modifier = modifier.testTag("panel_codigos"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        shadowElevation = 10.dp,
    ) {
        Column {
            // Cabecera compacta: título, SIM · operador y acceso a la gestión.
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.cp_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    AnimatedContent(
                        targetState = current?.let { operatorLine(it) } ?: stringResource(R.string.cp_no_sim),
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                        label = "operador",
                    ) { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                }
                IconButton(onClick = onManage) { Icon(Icons.Rounded.Tune, stringResource(R.string.cp_manage), Modifier.size(20.dp)) }
            }
            // Con dos SIM: selector compacto (los códigos y el envío son de la SIM elegida).
            if (state.sims.size > 1) {
                SimSelector(state.sims, current, onSelectSlot)
            }
            if (current != null && current.operator == null && !current.manual) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.cp_unknown_operator),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onManage) { Text(stringResource(R.string.cp_choose_operator)) }
                }
            }
            HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            AnimatedContent(
                targetState = current?.sim?.slot to (current?.operator?.key),
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                label = "biblioteca",
            ) { _ ->
                val codes = state.codesFor(current)
                val rows = remember(codes) { buildRows(codes) }
                if (codes.isEmpty()) {
                    Text(
                        stringResource(R.string.cp_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.testTag("lista_codigos"),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 10.dp),
                    ) {
                        items(rows, key = { it.key }) { row ->
                            when (row) {
                                is PanelRow.Header -> SectionTitle(row)
                                is PanelRow.Favorites -> Row(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    row.codes.forEachIndexed { i, c ->
                                        FavoriteTile(c, row.index + i, Modifier.weight(1f)) { onPick(c, current) }
                                    }
                                    if (row.codes.size == 1) Spacer(Modifier.weight(1f))
                                }
                                is PanelRow.Item -> CodeRow(row.code, row.index) { onPick(row.code, current) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimSelector(sims: List<SimCodes>, current: SimCodes?, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        sims.forEach { s ->
            val selected = s.sim.slot == current?.sim?.slot
            val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, label = "sim")
            val fg by animateColorAsState(if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, label = "sim-texto")
            Row(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(11.dp)).background(bg)
                    .clickable { onSelect(s.sim.slot) }.testTag("sim_codigos_${s.sim.slot}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SimCard, null, Modifier.size(16.dp), tint = fg)
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.cp_sim_chip, s.sim.slot + 1, s.operator?.name ?: s.sim.carrier.ifBlank { "?" }),
                    style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun operatorLine(s: SimCodes): String {
    val name = s.operator?.name ?: stringResource(R.string.cp_operator_unknown)
    return stringResource(if (s.manual) R.string.cp_sim_line_manual else R.string.cp_sim_line, s.sim.slot + 1, name)
}

private fun buildRows(codes: List<ServiceCode>): List<PanelRow> {
    val rows = ArrayList<PanelRow>()
    var i = 0
    val favorites = codes.filter { it.favorite }
    if (favorites.isNotEmpty()) {
        rows += PanelRow.Header(null, favorites = true)
        favorites.chunked(2).forEach { pair -> rows += PanelRow.Favorites(pair, i); i += pair.size }
    }
    CodeCategory.entries.forEach { cat ->
        val inCat = codes.filter { !it.favorite && it.category == cat }
        if (inCat.isNotEmpty()) {
            rows += PanelRow.Header(cat.label(), favorites = false)
            inCat.forEachIndexed { n, c -> rows += PanelRow.Item(c, i++, last = n == inCat.lastIndex) }
        }
    }
    return rows
}

@Composable
private fun SectionTitle(row: PanelRow.Header) {
    Row(Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (row.favorites) {
            Icon(Icons.Rounded.Star, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            if (row.favorites) stringResource(R.string.cp_favorites) else stringResource(row.title ?: R.string.cp_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (row.favorites) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun rememberAppear(index: Int): Animatable<Float, AnimationVector1D> {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceAtMost(10) * 24L)
        appear.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
    }
    return appear
}

/** Icono del código en un cuadrado redondeado con su color suave (sin círculos ni bordes). */
@Composable
private fun CodeGlyph(code: ServiceCode, chosen: Boolean, size: androidx.compose.ui.unit.Dp = 32.dp) {
    val tint = code.color.color()
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(tint.copy(alpha = if (chosen) 0.32f else 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = chosen,
            transitionSpec = { (fadeIn(tween(120)) + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut(tween(80)) + scaleOut(targetScale = 0.6f)) },
            label = "icono-elegido",
        ) { picked ->
            Icon(if (picked) Icons.Rounded.Check else code.icon.vector(), null, tint = tint, modifier = Modifier.size(size * 0.56f))
        }
    }
}

/** Acceso destacado de un favorito: icono, nombre y código. */
@Composable
private fun FavoriteTile(code: ServiceCode, index: Int, modifier: Modifier, onPick: () -> Unit) {
    val appear = rememberAppear(index)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var chosen by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed || chosen) 0.96f else 1f, label = "pulsar-fav")
    val bg by animateColorAsState(
        if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "fav-elegido",
    )
    val scope = rememberCoroutineScope()
    Row(
        modifier
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 10.dp.toPx()
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = ripple()) {
                if (chosen) return@clickable
                chosen = true
                scope.launch { delay(150); onPick() } // deja ver la selección antes de cerrar
            }
            .heightIn(min = 56.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("codigo_" + code.id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodeGlyph(code, chosen, 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(code.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(code.code, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Fila compacta: icono, nombre (y descripción) y el código alineado a la derecha. */
@Composable
private fun CodeRow(code: ServiceCode, index: Int, onPick: () -> Unit) {
    val appear = rememberAppear(index)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var chosen by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed || chosen) 0.98f else 1f, label = "pulsar")
    val bg by animateColorAsState(
        if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent,
        label = "elegido",
    )
    val scope = rememberCoroutineScope()
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 10.dp.toPx()
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = ripple()) {
                if (chosen) return@clickable
                chosen = true
                scope.launch { delay(150); onPick() }
            }
            .heightIn(min = 52.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("codigo_" + code.id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodeGlyph(code, chosen)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(code.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (code.description.isNotBlank()) {
                Text(code.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(code.code, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}
