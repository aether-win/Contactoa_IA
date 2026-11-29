package app.vinculo

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.Palette
import app.vinculo.core.data.ThemeMode

/** Muestra de color de cada paleta (su color primario en modo claro). */
private val swatches = mapOf(
    Palette.Nocturno to Color(0xFF2457D6),
    Palette.Turquesa to Color(0xFF00796B),
    Palette.Indigo to Color(0xFF4553B5),
    Palette.Coral to Color(0xFFB3412E),
)

@Composable
fun AppearanceDialog(
    settings: AppSettings,
    onThemeMode: (ThemeMode) -> Unit,
    onPalette: (Palette) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onAmoled: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.appearance_title)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.appearance_done)) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.appearance_theme), style = MaterialTheme.typography.labelLarge)
                val modes = listOf(
                    ThemeMode.System to stringResource(R.string.appearance_system),
                    ThemeMode.Light to stringResource(R.string.appearance_light),
                    ThemeMode.Dark to stringResource(R.string.appearance_dark),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { i, (mode, label) ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                        ) { Text(label, maxLines = 1) }
                    }
                }

                Text(stringResource(R.string.appearance_palette), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Palette.entries.forEach { palette ->
                        val selected = settings.palette == palette && !settings.dynamicColor
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                onClick = { onPalette(palette); onDynamicColor(false) },
                                shape = CircleShape,
                                color = swatches.getValue(palette),
                                border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                                modifier = Modifier.size(48.dp),
                            ) {
                                if (selected) Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                                }
                            }
                            Text(paletteName(palette), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.appearance_amoled), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.appearance_amoled_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.amoled,
                        onCheckedChange = onAmoled,
                        enabled = settings.themeMode != ThemeMode.Light,
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.appearance_dynamic),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(checked = settings.dynamicColor, onCheckedChange = onDynamicColor)
                    }
                }
            }
        },
    )
}

@Composable
private fun paletteName(palette: Palette): String = when (palette) {
    Palette.Nocturno -> stringResource(R.string.palette_nocturno)
    Palette.Turquesa -> stringResource(R.string.palette_turquesa)
    Palette.Indigo -> stringResource(R.string.palette_indigo)
    Palette.Coral -> stringResource(R.string.palette_coral)
}
