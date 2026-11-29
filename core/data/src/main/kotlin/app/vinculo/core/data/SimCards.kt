package app.vinculo.core.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

/** Una SIM activa con su número, si el operador lo guardó en ella. */
data class SimLine(
    val slot: Int,
    val subscriptionId: Int,
    val name: String,
    val carrier: String,
    /** Número leído de la SIM; vacío si el operador no lo guarda (frecuente). */
    val detectedNumber: String,
    val color: Int,
)

/** Lee las SIM activas y sus números (READ_PHONE_STATE y, para el número, READ_PHONE_NUMBERS). */
object SimCards {
    fun hasPermissions(context: Context): Boolean =
        granted(context, Manifest.permission.READ_PHONE_STATE) && granted(context, Manifest.permission.READ_PHONE_NUMBERS)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun lines(context: Context): List<SimLine> {
        if (!granted(context, Manifest.permission.READ_PHONE_STATE)) return emptyList()
        val manager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val canReadNumber = granted(context, Manifest.permission.READ_PHONE_NUMBERS)
        return try {
            manager.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }.map { info ->
                val number = if (!canReadNumber) "" else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching { manager.getPhoneNumber(info.subscriptionId) }.getOrNull().orEmpty()
                } else {
                    info.number.orEmpty()
                }
                SimLine(
                    slot = info.simSlotIndex,
                    subscriptionId = info.subscriptionId,
                    name = info.displayName?.toString().orEmpty(),
                    carrier = info.carrierName?.toString().orEmpty(),
                    detectedNumber = number.trim(),
                    color = info.iconTint,
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }
}
