package app.vinculo.core.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import app.vinculo.core.model.Operator
import app.vinculo.core.model.OperatorRegistry
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** Una SIM activa con su operador y su número, si el operador lo guardó en ella. */
data class SimLine(
    val slot: Int,
    val subscriptionId: Int,
    val name: String,
    val carrier: String,
    /** Número leído de la SIM; vacío si el operador no lo guarda (frecuente). */
    val detectedNumber: String,
    val color: Int,
    val mcc: String = "",
    val mnc: String = "",
    val countryIso: String = "",
    /** Operador reconocido por MCC/MNC o por nombre; null si es desconocido. */
    val operator: Operator? = null,
    /** La SIM está lista (no bloqueada por PIN ni ausente). */
    val ready: Boolean = true,
)

/**
 * SIM activas (SubscriptionManager): ranura, operador (MCC/MNC → [OperatorRegistry]), país,
 * estado y número. Permisos: READ_PHONE_STATE y, para el número, READ_PHONE_NUMBERS.
 * [observe] avisa al cambiar las SIM (se escucha solo mientras alguien la observa).
 */
object SimCards {
    fun hasPermissions(context: Context): Boolean =
        granted(context, Manifest.permission.READ_PHONE_STATE) && granted(context, Manifest.permission.READ_PHONE_NUMBERS)

    fun canReadSims(context: Context): Boolean = granted(context, Manifest.permission.READ_PHONE_STATE)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun lines(context: Context): List<SimLine> {
        if (!granted(context, Manifest.permission.READ_PHONE_STATE)) return emptyList()
        val manager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val canReadNumber = granted(context, Manifest.permission.READ_PHONE_NUMBERS)
        return try {
            manager.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }.map { info ->
                val perSim = runCatching { telephony?.createForSubscriptionId(info.subscriptionId) }.getOrNull()
                val (mcc, mnc) = mccMnc(info)
                val carrier = info.carrierName?.toString().orEmpty()
                val country = info.countryIso.orEmpty()
                SimLine(
                    slot = info.simSlotIndex,
                    subscriptionId = info.subscriptionId,
                    name = info.displayName?.toString().orEmpty(),
                    carrier = carrier,
                    detectedNumber = if (canReadNumber) number(manager, info, perSim) else "",
                    color = info.iconTint,
                    mcc = mcc,
                    mnc = mnc,
                    countryIso = country,
                    operator = OperatorRegistry.identify(mcc, mnc, carrier.ifBlank { info.displayName?.toString() }, country),
                    ready = runCatching { perSim?.simState == TelephonyManager.SIM_STATE_READY }.getOrDefault(true),
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @Suppress("DEPRECATION")
    private fun mccMnc(info: SubscriptionInfo): Pair<String, String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.mccString.orEmpty() to info.mncString.orEmpty()
        } else {
            (if (info.mcc > 0) info.mcc.toString() else "") to (if (info.mnc >= 0 && info.mcc > 0) info.mnc.toString().padStart(2, '0') else "")
        }

    /**
     * Número por capas: SubscriptionManager.getPhoneNumber (Android 13+, combina SIM, operador e
     * IMS), el número de la suscripción y el de la línea. Muchas SIM no lo traen: entonces vacío.
     */
    @SuppressLint("MissingPermission", "HardwareIds")
    @Suppress("DEPRECATION")
    private fun number(manager: SubscriptionManager, info: SubscriptionInfo, perSim: TelephonyManager?): String {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(runCatching { manager.getPhoneNumber(info.subscriptionId) }.getOrNull())
            }
            add(info.number)
            add(runCatching { perSim?.line1Number }.getOrNull())
        }
        return candidates.firstOrNull { !it.isNullOrBlank() && it.count(Char::isDigit) >= 6 }?.trim().orEmpty()
    }

    /** SIM activas al momento y cada vez que cambian (insertar, quitar, activar una eSIM…). */
    fun observe(context: Context): Flow<List<SimLine>> = callbackFlow {
        val app = context.applicationContext
        trySend(lines(app))
        val manager = app.getSystemService(SubscriptionManager::class.java)
        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                trySend(lines(app))
            }
        }
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager?.addOnSubscriptionsChangedListener(app.mainExecutor, listener)
            } else {
                Handler(Looper.getMainLooper()).post { manager?.addOnSubscriptionsChangedListener(listener) }
            }
        }.isSuccess
        awaitClose { if (registered) runCatching { manager?.removeOnSubscriptionsChangedListener(listener) } }
    }.conflate().distinctUntilChanged()
}
