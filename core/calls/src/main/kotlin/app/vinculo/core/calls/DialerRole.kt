package app.vinculo.core.calls

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

/** Rol de app de teléfono predeterminada (ROLE_DIALER) y llamadas a través de Telecom. */
object DialerRole {

    /** true si Nexora es la app de teléfono predeterminada. */
    fun isHeld(context: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
    } else {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName
    }

    /** Diálogo del sistema para elegir Nexora como app de teléfono. */
    fun requestIntent(context: Context): Intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
    } else {
        Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
            .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
    }

    /**
     * Llama a través de Telecom (la llamada vuelve a Nexora por su InCallService). Requiere
     * CALL_PHONE. Con [sim] se fuerza esa SIM; si no, Android usa la predeterminada o la pide.
     * Devuelve false si no se pudo (sin permiso o sin servicio de telefonía).
     */
    @SuppressLint("MissingPermission")
    fun placeCall(context: Context, number: String, sim: PhoneAccountHandle? = null): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return false
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return false
        val extras = Bundle().apply { sim?.let { putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) } }
        return runCatching { telecom.placeCall(Uri.fromParts("tel", number, null), extras) }.isSuccess
    }

    /**
     * Marca las llamadas perdidas como vistas (registro de llamadas) y quita su aviso. Solo
     * funciona siendo la app de teléfono predeterminada; si no, no hace nada.
     */
    @SuppressLint("MissingPermission")
    fun clearMissedCalls(context: Context) {
        if (!isHeld(context)) return
        runCatching { context.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification() }
        MissedCalls.cancel(context)
    }

    /** Nombre visible de una SIM (para elegir con cuál llamar). */
    @SuppressLint("MissingPermission")
    fun simLabel(context: Context, handle: PhoneAccountHandle): String {
        val telecom = context.getSystemService(TelecomManager::class.java)
        return runCatching { telecom?.getPhoneAccount(handle)?.label?.toString() }.getOrNull()?.takeIf(String::isNotBlank)
            ?: "SIM"
    }
}
