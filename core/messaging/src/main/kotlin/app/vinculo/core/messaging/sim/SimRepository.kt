package app.vinculo.core.messaging.sim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import app.vinculo.core.messaging.model.SimCard

/** SIMs activas del teléfono. Requiere READ_PHONE_STATE; sin él devuelve lista vacía. */
class SimRepository(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun activeSims(): List<SimCard> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) return emptyList()
        val manager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return try {
            manager.activeSubscriptionInfoList.orEmpty()
                .sortedBy { it.simSlotIndex }
                .map {
                    SimCard(
                        subscriptionId = it.subscriptionId,
                        slotIndex = it.simSlotIndex,
                        displayName = it.displayName?.toString().orEmpty().ifBlank { "SIM ${it.simSlotIndex + 1}" },
                        carrierName = it.carrierName?.toString().orEmpty(),
                        color = it.iconTint,
                    )
                }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /** Números propios conocidos de las SIM (para excluirse de los grupos MMS). Puede estar vacío. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun ownNumbers(): List<String> {
        val manager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return try {
            manager.activeSubscriptionInfoList.orEmpty().mapNotNull { info ->
                val number = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    runCatching { manager.getPhoneNumber(info.subscriptionId) }.getOrNull()
                } else {
                    info.number
                }
                number?.takeIf(String::isNotBlank)
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /**
     * true si el teléfono admite dos o más SIM pero falta READ_PHONE_STATE para listarlas.
     * Contar las ranuras no necesita permisos; así el permiso se pide solo al querer elegir SIM.
     */
    @Suppress("DEPRECATION")
    fun needsPermissionToChoose(): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        ) return false
        val telephony = context.getSystemService(android.telephony.TelephonyManager::class.java) ?: return false
        val slots = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            telephony.activeModemCount
        } else {
            telephony.phoneCount
        }
        return slots > 1
    }

    /** SIM que el sistema usa por defecto para SMS (o -1 si se pregunta cada vez). */
    fun defaultSmsSubscriptionId(): Int = SubscriptionManager.getDefaultSmsSubscriptionId()
}
