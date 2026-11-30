package app.vinculo.feature.phone

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import app.vinculo.core.designsystem.component.CodeBadge
import app.vinculo.core.designsystem.component.label
import app.vinculo.core.model.CodeCategory
import app.vinculo.core.model.ServiceCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Elemento de la lista del panel: cabecera de sección o código. */
private sealed interface PanelRow {
    data class Header(val title: Int?, val favorites: Boolean) : PanelRow
    data class Item(val code: ServiceCode, val index: Int) : PanelRow
}

/**
 * Panel «Códigos» del marcador: tarjeta que se despliega desde el botón, con los códigos del
 * operador de la SIM elegida (favoritos primero y luego por categorías). Al tocar un código
 * se escribe en el marcador (no se ejecuta) y el panel se cierra.
 */
@Composable
internal fun CodesPanel(
    state: CodesPanelState,
    selectedSlot: Int?,
    onSelectSlot: (Int) -> Unit,
    onPick: (ServiceCode, SimCodes?) -> Unit,
    onManage: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = state.sims.firstOrNull { it.sim.slot == selectedSlot } ?: state.sims.firstOrNull()
    Surface(
        modifier = modifier.testTag("panel_codigos"),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
    ) {
        Column {
            // Cabecera: título, SIM y operador, gestionar y cerrar.
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.cp_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    AnimatedContent(
                        targetState = current?.let { operatorLine(it) } ?: stringResource(R.string.cp_no_sim),
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                        label = "operador",
                    ) { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                IconButton(onClick = onManage) { Icon(Icons.Rounded.Tune, stringResource(R.string.cp_manage)) }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.cp_close)) }
            }
            // Con dos SIM: elegir de cuál son los códigos (y por cuál se enviarán).
            if (state.sims.size > 1) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.sims.forEach { s ->
                        FilterChip(
                            selected = s.sim.slot == current?.sim?.slot,
                            onClick = { onSelectSlot(s.sim.slot) },
                            leadingIcon = { Icon(Icons.Rounded.SimCard, null, Modifier.size(18.dp)) },
                            label = { Text(stringResource(R.string.cp_sim_chip, s.sim.slot + 1, s.operator?.name ?: s.sim.carrier.ifBlank { "?" })) },
                        )
                    }
                }
            }
            if (current != null && current.operator == null && !current.manual) {
                Text(
                    stringResource(R.string.cp_unknown_operator),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
                TextButton(onClick = onManage, modifier = Modifier.padding(start = 8.dp)) { Text(stringResource(R.string.cp_choose_operator)) }
            }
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
                    LazyColumn(modifier = Modifier.testTag("lista_codigos"), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 12.dp)) {
                        items(rows, key = { r -> if (r is PanelRow.Item) "c_" + r.code.id else "h_" + (r as PanelRow.Header).title + r.favorites }) { row ->
                            when (row) {
                                is PanelRow.Header -> SectionTitle(row)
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
        favorites.forEach { rows += PanelRow.Item(it, i++) }
    }
    CodeCategory.entries.forEach { cat ->
        val inCat = codes.filter { !it.favorite && it.category == cat }
        if (inCat.isNotEmpty()) {
            rows += PanelRow.Header(cat.label(), favorites = false)
            inCat.forEach { rows += PanelRow.Item(it, i++) }
        }
    }
    return rows
}

@Composable
private fun SectionTitle(row: PanelRow.Header) {
    Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (row.favorites) {
            Icon(Icons.Rounded.Star, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            if (row.favorites) stringResource(R.string.cp_favorites) else stringResource(row.title ?: R.string.cp_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Fila de código: entra con un leve desplazamiento escalonado; al tocar se resalta y se elige. */
@Composable
private fun CodeRow(code: ServiceCode, index: Int, onPick: () -> Unit) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(10) * 28L))
        appear.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var chosen by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed || chosen) 0.97f else 1f, label = "pulsar")
    val bg by animateColorAsState(
        if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "elegido",
    )
    val scope = rememberCoroutineScope()
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 14.dp.toPx()
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                chosen = true
                scope.launch { delay(140); onPick() } // deja ver la selección antes de cerrar
            }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("codigo_" + code.id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodeBadge(code.icon, code.color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(code.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (code.description.isNotBlank()) {
                Text(code.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 10.dp, vertical = 4.dp),
        ) { Text(code.code, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace) }
    }
}
