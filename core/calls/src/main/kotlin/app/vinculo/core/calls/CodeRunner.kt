package app.vinculo.core.calls

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import app.vinculo.core.data.SimCards
import app.vinculo.core.data.SimLine
import app.vinculo.core.model.CodeKind
import app.vinculo.core.model.CodeProblem
import app.vinculo.core.model.MmiClassifier
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Por dónde se envió un código. */
enum class CodeMethod {
    /** TelephonyManager.sendUssdRequest: Android devuelve la respuesta del operador. */
    UssdApi,
    /** Telecom (como una llamada): la red procesa el código y Android muestra el resultado. */
    Telecom,
    /** Código secreto entregado a las apps del sistema (sendDialerSpecialCode). */
    SecretCode,
    /** Marcador del sistema, con el código ya escrito. */
    SystemDialer,
}

/** Errores que se pueden diagnosticar. */
enum class CodeError {
    Invalid, MissingHash, TooLong, NoPermission, NoSim, SimNotReady, OperatorRejected, ServiceUnavailable,
    NotConfirmed, Restricted, NotDefaultDialer, ExecutionFailed,
}

sealed interface CodeOutcome {
    /** Android confirmó la respuesta del operador (USSD). [menu]: pide elegir una opción. */
    data class Response(val text: String, val menu: Boolean, val sim: SimLine?) : CodeOutcome
    /** Se entregó al sistema, que mostrará el resultado; Nexora no recibe la respuesta. */
    data class HandedOff(val method: CodeMethod, val sim: SimLine?) : CodeOutcome
    data class Failed(val error: CodeError, val canOpenSystemDialer: Boolean, val sim: SimLine?) : CodeOutcome
}

/**
 * Motor de códigos MMI/USSD con APIs oficiales de Android (ADR-0018):
 *  - USSD (*594#): TelephonyManager.sendUssdRequest por la SIM elegida; la respuesta llega en
 *    texto. Si es un menú que pide contestar, solo se puede seguir en el diálogo del sistema
 *    (se ofrece reenviarlo por Telecom).
 *  - Servicios suplementarios (*#21#, ##002#…) y números cortos (*611): Telecom.placeCall con
 *    la cuenta de la SIM; la red los procesa y Android muestra el resultado.
 *  - Códigos secretos (*#*#…#*#*): sendDialerSpecialCode, siendo la app de teléfono.
 *  - IMEI (*#06#): Android no deja leerlo a otras apps → marcador del sistema.
 * Nunca se da por ejecutado algo que Android no confirmó, ni se inventan respuestas.
 */
object CodeRunner {
    private const val USSD_TIMEOUT_MS = 35_000L

    /** [sim] null = la SIM predeterminada de Android para llamadas/USSD. */
    suspend fun run(context: Context, input: String, sim: SimLine?, forceSystemDialog: Boolean = false): CodeOutcome {
        val app = context.applicationContext
        val analysis = MmiClassifier.analyze(input)
        val code = analysis.code
        when (analysis.kind) {
            CodeKind.Invalid -> return CodeOutcome.Failed(
                when (analysis.problem) {
                    CodeProblem.MissingHash -> CodeError.MissingHash
                    CodeProblem.TooLong -> CodeError.TooLong
                    else -> CodeError.Invalid
                },
                canOpenSystemDialer = false, sim = sim,
            )
            CodeKind.Empty -> return CodeOutcome.Failed(CodeError.Invalid, false, sim)
            CodeKind.DeviceInfo -> return CodeOutcome.Failed(CodeError.Restricted, canOpenSystemDialer = hasSystemDialer(app), sim = sim)
            else -> Unit
        }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return CodeOutcome.Failed(CodeError.NoPermission, false, sim)
        }
        if (analysis.kind == CodeKind.DialerSecret) return secret(app, code, sim)

        val sims = SimCards.lines(app)
        if (SimCards.canReadSims(app) && sims.isEmpty()) return CodeOutcome.Failed(CodeError.NoSim, false, sim)
        if (sim != null && !sim.ready) return CodeOutcome.Failed(CodeError.SimNotReady, false, sim)

        return when (analysis.kind) {
            CodeKind.Ussd -> if (forceSystemDialog) viaTelecom(app, code, sim) else ussd(app, code, sim)
            CodeKind.Supplementary, CodeKind.ShortNumber, CodeKind.PhoneNumber -> viaTelecom(app, code, sim)
            else -> CodeOutcome.Failed(CodeError.Invalid, false, sim)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun ussd(context: Context, code: String, sim: SimLine?): CodeOutcome {
        val base = context.getSystemService(TelephonyManager::class.java)
            ?: return CodeOutcome.Failed(CodeError.ExecutionFailed, hasSystemDialer(context), sim)
        val subId = sim?.subscriptionId ?: SubscriptionManager.getDefaultVoiceSubscriptionId()
        val telephony = if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            runCatching { base.createForSubscriptionId(subId) }.getOrDefault(base)
        } else base
        val outcome = withTimeoutOrNull(USSD_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val callback = object : TelephonyManager.UssdResponseCallback() {
                    override fun onReceiveUssdResponse(t: TelephonyManager, request: String, response: CharSequence) {
                        val text = response.toString().trim()
                        if (cont.isActive) cont.resume(CodeOutcome.Response(text, MmiClassifier.looksLikeMenu(text), sim))
                    }

                    override fun onReceiveUssdResponseFailed(t: TelephonyManager, request: String, failureCode: Int) {
                        val error = if (failureCode == TelephonyManager.USSD_ERROR_SERVICE_UNAVAIL) CodeError.ServiceUnavailable else CodeError.OperatorRejected
                        if (cont.isActive) cont.resume(CodeOutcome.Failed(error, hasSystemDialer(context), sim))
                    }
                }
                try {
                    telephony.sendUssdRequest(code, callback, Handler(Looper.getMainLooper()))
                } catch (_: SecurityException) {
                    if (cont.isActive) cont.resume(CodeOutcome.Failed(CodeError.NoPermission, false, sim))
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(CodeOutcome.Failed(CodeError.ExecutionFailed, hasSystemDialer(context), sim))
                }
            }
        }
        return outcome ?: CodeOutcome.Failed(CodeError.NotConfirmed, hasSystemDialer(context), sim)
    }

    /** Como una llamada, por la SIM elegida: la red procesa el código y Android muestra el resultado. */
    @SuppressLint("MissingPermission")
    private fun viaTelecom(context: Context, code: String, sim: SimLine?): CodeOutcome {
        val handle = sim?.let { phoneAccountFor(context, it) }
        val ok = if (DialerRole.isHeld(context)) {
            DialerRole.placeCall(context, code, handle)
        } else {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_CALL, Uri.fromParts("tel", code, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .apply { handle?.let { putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) } },
                )
            }.isSuccess
        }
        return if (ok) CodeOutcome.HandedOff(CodeMethod.Telecom, sim) else CodeOutcome.Failed(CodeError.ExecutionFailed, hasSystemDialer(context), sim)
    }

    @SuppressLint("MissingPermission")
    private fun secret(context: Context, code: String, sim: SimLine?): CodeOutcome {
        val digits = MmiClassifier.secretDigits(code) ?: return CodeOutcome.Failed(CodeError.Invalid, false, sim)
        if (!DialerRole.isHeld(context)) return CodeOutcome.Failed(CodeError.NotDefaultDialer, hasSystemDialer(context), sim)
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val ok = runCatching { telephony?.sendDialerSpecialCode(digits) }.isSuccess
        return if (ok) CodeOutcome.HandedOff(CodeMethod.SecretCode, sim) else CodeOutcome.Failed(CodeError.ExecutionFailed, hasSystemDialer(context), sim)
    }

    /** Cuenta de Telecom de una SIM (para que el código salga por esa SIM y no por otra). */
    @SuppressLint("MissingPermission")
    fun phoneAccountFor(context: Context, sim: SimLine): PhoneAccountHandle? {
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return null
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val handles = runCatching { telecom.callCapablePhoneAccounts }.getOrNull().orEmpty()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && telephony != null) {
            handles.firstOrNull { h -> runCatching { telephony.getSubscriptionId(h) }.getOrNull() == sim.subscriptionId }?.let { return it }
        }
        // Antes de Android 11: el id de la cuenta suele ser el id de suscripción o el ICCID.
        return handles.firstOrNull { it.id == sim.subscriptionId.toString() } ?: handles.getOrNull(sim.slot)
    }

    // ------------------------------------------------------------------ marcador del sistema

    /** Apps de marcador distintas de Nexora (primero las del sistema). */
    private fun systemDialers(context: Context): List<ComponentName> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "", null))
        @Suppress("DEPRECATION")
        val found = runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull().orEmpty()
        return found.filter { it.activityInfo.packageName != context.packageName }
            .sortedByDescending { (it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
    }

    fun hasSystemDialer(context: Context): Boolean = systemDialers(context).isNotEmpty()

    /** Abre el marcador del sistema con el código escrito (sin enviarlo). */
    fun openInSystemDialer(context: Context, code: String): Boolean {
        val target = systemDialers(context).firstOrNull() ?: return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", code, null)).setComponent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }
}
