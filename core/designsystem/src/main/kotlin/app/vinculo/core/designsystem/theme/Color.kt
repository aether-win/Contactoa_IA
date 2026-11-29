package app.vinculo.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Paletas originales del proyecto. Nocturno es la paleta de marca de Nexora. */
enum class VinculoPalette { Nocturno, Turquesa, Indigo, Coral }

internal fun schemeFor(palette: VinculoPalette, dark: Boolean): ColorScheme = when (palette) {
    VinculoPalette.Nocturno -> if (dark) nocturnoDark else nocturnoLight
    VinculoPalette.Turquesa -> if (dark) turquesaDark else turquesaLight
    VinculoPalette.Indigo -> if (dark) indigoDark else indigoLight
    VinculoPalette.Coral -> if (dark) coralDark else coralLight
}

// Nocturno (predeterminada, marca Nexora): azul nocturno, azul eléctrico y acentos violeta/lavanda.
private val nocturnoLight = lightColorScheme(
    primary = Color(0xFF2457D6), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF), onPrimaryContainer = Color(0xFF001849),
    secondary = Color(0xFF5D52A0), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5DEFF), onSecondaryContainer = Color(0xFF190E5B),
    tertiary = Color(0xFF7A3FA8), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF2DAFF), onTertiaryContainer = Color(0xFF2E0049),
    background = Color(0xFFF8F8FF), onBackground = Color(0xFF191B26),
    surface = Color(0xFFF8F8FF), onSurface = Color(0xFF191B26),
    surfaceVariant = Color(0xFFE1E2F0), onSurfaceVariant = Color(0xFF444759),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F2FC),
    surfaceContainer = Color(0xFFECECF7), surfaceContainerHigh = Color(0xFFE6E6F1),
    surfaceContainerHighest = Color(0xFFE0E1EC), outline = Color(0xFF75778B),
    outlineVariant = Color(0xFFC5C6D6),
)
private val nocturnoDark = darkColorScheme(
    primary = Color(0xFF8FB4FF), onPrimary = Color(0xFF002E6B),
    primaryContainer = Color(0xFF1F4FC2), onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFC6B8FF), onSecondary = Color(0xFF2E2160),
    secondaryContainer = Color(0xFF45387A), onSecondaryContainer = Color(0xFFE6DEFF),
    tertiary = Color(0xFFE0B6FF), onTertiary = Color(0xFF46166B),
    tertiaryContainer = Color(0xFF5E2F85), onTertiaryContainer = Color(0xFFF3DAFF),
    background = Color(0xFF0A0E1F), onBackground = Color(0xFFE2E4F2),
    surface = Color(0xFF0A0E1F), onSurface = Color(0xFFE2E4F2),
    surfaceVariant = Color(0xFF2A3047), onSurfaceVariant = Color(0xFFC3C7DD),
    surfaceContainerLowest = Color(0xFF060914), surfaceContainerLow = Color(0xFF10152A),
    surfaceContainer = Color(0xFF141A31), surfaceContainerHigh = Color(0xFF1C233D),
    surfaceContainerHighest = Color(0xFF262D48), outline = Color(0xFF8C91A8),
    outlineVariant = Color(0xFF3A4058),
)

// Turquesa (predeterminada de Vínculo hasta la marca Nexora): verde azulado con acento coral.
private val turquesaLight = lightColorScheme(
    primary = Color(0xFF00796B), onPrimary = Color.White,
    primaryContainer = Color(0xFFB2EFE5), onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF4A635F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE8E2), onSecondaryContainer = Color(0xFF05201C),
    tertiary = Color(0xFFC2563F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD2), onTertiaryContainer = Color(0xFF3D0600),
    background = Color(0xFFF6FAF8), onBackground = Color(0xFF171D1C),
    surface = Color(0xFFF6FAF8), onSurface = Color(0xFF171D1C),
    surfaceVariant = Color(0xFFDAE5E2), onSurfaceVariant = Color(0xFF3F4947),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F5F3),
    surfaceContainer = Color(0xFFEAEFED), surfaceContainerHigh = Color(0xFFE4EAE8),
    surfaceContainerHighest = Color(0xFFDFE4E2), outline = Color(0xFF6F7977),
    outlineVariant = Color(0xFFBEC9C6),
)
private val turquesaDark = darkColorScheme(
    primary = Color(0xFF7ED8C8), onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005047), onPrimaryContainer = Color(0xFFB2EFE5),
    secondary = Color(0xFFB1CCC6), onSecondary = Color(0xFF1C3531),
    secondaryContainer = Color(0xFF334B47), onSecondaryContainer = Color(0xFFCCE8E2),
    tertiary = Color(0xFFFFB4A3), onTertiary = Color(0xFF611205),
    tertiaryContainer = Color(0xFF8A2A19), onTertiaryContainer = Color(0xFFFFDAD2),
    background = Color(0xFF0F1513), onBackground = Color(0xFFDEE4E1),
    surface = Color(0xFF0F1513), onSurface = Color(0xFFDEE4E1),
    surfaceVariant = Color(0xFF3F4947), onSurfaceVariant = Color(0xFFBEC9C6),
    surfaceContainerLowest = Color(0xFF0A0F0E), surfaceContainerLow = Color(0xFF171D1C),
    surfaceContainer = Color(0xFF1B2120), surfaceContainerHigh = Color(0xFF252B2A),
    surfaceContainerHighest = Color(0xFF303635), outline = Color(0xFF889391),
    outlineVariant = Color(0xFF3F4947),
)

// Índigo: azul profundo con acento ámbar.
private val indigoLight = lightColorScheme(
    primary = Color(0xFF4553B5), onPrimary = Color.White,
    primaryContainer = Color(0xFFDEE0FF), onPrimaryContainer = Color(0xFF000E5E),
    secondary = Color(0xFF5B5D72), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0F9), onSecondaryContainer = Color(0xFF181A2C),
    tertiary = Color(0xFF8B5000), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCBE), onTertiaryContainer = Color(0xFF2C1600),
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE3E1EC), onSurfaceVariant = Color(0xFF46464F),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFEFEDF4), surfaceContainerHigh = Color(0xFFE9E7EF),
    surfaceContainerHighest = Color(0xFFE4E1E9), outline = Color(0xFF777680),
    outlineVariant = Color(0xFFC7C5D0),
)
private val indigoDark = darkColorScheme(
    primary = Color(0xFFBAC3FF), onPrimary = Color(0xFF0F2185),
    primaryContainer = Color(0xFF2B3A9C), onPrimaryContainer = Color(0xFFDEE0FF),
    secondary = Color(0xFFC4C5DD), onSecondary = Color(0xFF2D2F42),
    secondaryContainer = Color(0xFF434659), onSecondaryContainer = Color(0xFFE0E0F9),
    tertiary = Color(0xFFFFB870), onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF693C00), onTertiaryContainer = Color(0xFFFFDCBE),
    background = Color(0xFF131318), onBackground = Color(0xFFE4E1E9),
    surface = Color(0xFF131318), onSurface = Color(0xFFE4E1E9),
    surfaceVariant = Color(0xFF46464F), onSurfaceVariant = Color(0xFFC7C5D0),
    surfaceContainerLowest = Color(0xFF0E0E13), surfaceContainerLow = Color(0xFF1B1B21),
    surfaceContainer = Color(0xFF1F1F25), surfaceContainerHigh = Color(0xFF2A292F),
    surfaceContainerHighest = Color(0xFF35343A), outline = Color(0xFF91909A),
    outlineVariant = Color(0xFF46464F),
)

// Coral: cálido con acento verde azulado.
private val coralLight = lightColorScheme(
    primary = Color(0xFFB3412E), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD3), onPrimaryContainer = Color(0xFF3E0400),
    secondary = Color(0xFF775750), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD3), onSecondaryContainer = Color(0xFF2C1510),
    tertiary = Color(0xFF00696B), onTertiary = Color.White,
    tertiaryContainer = Color(0xFF9CF0F2), onTertiaryContainer = Color(0xFF002021),
    background = Color(0xFFFFF8F6), onBackground = Color(0xFF231917),
    surface = Color(0xFFFFF8F6), onSurface = Color(0xFF231917),
    surfaceVariant = Color(0xFFF5DDD8), onSurfaceVariant = Color(0xFF534340),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF0ED),
    surfaceContainer = Color(0xFFFCEAE6), surfaceContainerHigh = Color(0xFFF6E4E0),
    surfaceContainerHighest = Color(0xFFF1DFDB), outline = Color(0xFF85736F),
    outlineVariant = Color(0xFFD8C2BD),
)
private val coralDark = darkColorScheme(
    primary = Color(0xFFFFB4A6), onPrimary = Color(0xFF640E03),
    primaryContainer = Color(0xFF8E2A19), onPrimaryContainer = Color(0xFFFFDAD3),
    secondary = Color(0xFFE7BDB4), onSecondary = Color(0xFF442A24),
    secondaryContainer = Color(0xFF5D3F39), onSecondaryContainer = Color(0xFFFFDAD3),
    tertiary = Color(0xFF80D4D6), onTertiary = Color(0xFF003738),
    tertiaryContainer = Color(0xFF004F51), onTertiaryContainer = Color(0xFF9CF0F2),
    background = Color(0xFF1A110F), onBackground = Color(0xFFF1DFDB),
    surface = Color(0xFF1A110F), onSurface = Color(0xFFF1DFDB),
    surfaceVariant = Color(0xFF534340), onSurfaceVariant = Color(0xFFD8C2BD),
    surfaceContainerLowest = Color(0xFF140C0A), surfaceContainerLow = Color(0xFF231917),
    surfaceContainer = Color(0xFF271D1B), surfaceContainerHigh = Color(0xFF322825),
    surfaceContainerHighest = Color(0xFF3D3230), outline = Color(0xFFA08C88),
    outlineVariant = Color(0xFF534340),
)

/** Colores suaves para el fondo de los avatares con iniciales. */
internal val avatarTones = listOf(
    Color(0xFF26A69A), Color(0xFF5C6BC0), Color(0xFFEF6C4F), Color(0xFF8D6E63),
    Color(0xFF7E57C2), Color(0xFF43A047), Color(0xFFF9A825), Color(0xFF29B6F6),
)
