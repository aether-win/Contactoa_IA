package app.vinculo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMissedOutgoing
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddCard
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vinculo.core.designsystem.R
import app.vinculo.core.model.CodeCategory
import app.vinculo.core.model.CodeColor
import app.vinculo.core.model.CodeIcon

/** Icono de cada tipo de código. */
fun CodeIcon.vector(): ImageVector = when (this) {
    CodeIcon.Number -> Icons.Rounded.Badge
    CodeIcon.Balance -> Icons.Rounded.AccountBalanceWallet
    CodeIcon.Data -> Icons.Rounded.SignalCellularAlt
    CodeIcon.Package -> Icons.Rounded.Inventory2
    CodeIcon.Recharge -> Icons.Rounded.AddCard
    CodeIcon.Forward -> Icons.AutoMirrored.Rounded.CallMissedOutgoing
    CodeIcon.Waiting -> Icons.Rounded.PhoneCallback
    CodeIcon.CallerId -> Icons.Rounded.VisibilityOff
    CodeIcon.Support -> Icons.Rounded.SupportAgent
    CodeIcon.Money -> Icons.Rounded.Payments
    CodeIcon.Info -> Icons.Rounded.Info
    CodeIcon.Voicemail -> Icons.Rounded.Voicemail
    CodeIcon.Star -> Icons.Rounded.Star
    CodeIcon.Code -> Icons.Rounded.Pin
}

/** Colores de la paleta de Nexora (se ven bien en claro y en oscuro). */
fun CodeColor.color(): Color = when (this) {
    CodeColor.Indigo -> Color(0xFF6C7BFF)
    CodeColor.Lavender -> Color(0xFFB39DFF)
    CodeColor.Teal -> Color(0xFF2BB5A8)
    CodeColor.Green -> Color(0xFF2EB872)
    CodeColor.Amber -> Color(0xFFE8A93B)
    CodeColor.Coral -> Color(0xFFEF6F5E)
    CodeColor.Rose -> Color(0xFFE5578A)
    CodeColor.Slate -> Color(0xFF7D8BA6)
}

fun CodeCategory.label(): Int = when (this) {
    CodeCategory.Number -> R.string.ds_code_cat_number
    CodeCategory.Balance -> R.string.ds_code_cat_balance
    CodeCategory.Data -> R.string.ds_code_cat_data
    CodeCategory.Packages -> R.string.ds_code_cat_packages
    CodeCategory.Recharge -> R.string.ds_code_cat_recharge
    CodeCategory.PhoneServices -> R.string.ds_code_cat_phone
    CodeCategory.Voicemail -> R.string.ds_code_cat_voicemail
    CodeCategory.Support -> R.string.ds_code_cat_support
    CodeCategory.Finance -> R.string.ds_code_cat_finance
    CodeCategory.Custom -> R.string.ds_code_cat_custom
}

/** Icono del código en un cuadrado redondeado de su color. */
@Composable
fun CodeBadge(icon: CodeIcon, color: CodeColor, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val c = color.color()
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(c.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon.vector(), contentDescription = null, tint = c, modifier = Modifier.size(size * 0.52f)) }
}
