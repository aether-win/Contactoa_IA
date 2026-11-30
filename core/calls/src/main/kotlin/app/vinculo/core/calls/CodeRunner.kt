package app.vinculo.core.calls

import java.util.concurrent.atomic.AtomicBoolean
import app.vinculo.core.model.UssdRoute
import app.vinculo.core.model.CodeRouting
import app.vinculo.core.model.CodePath
import android.telecom.PhoneAccount
import android.telephony.ServiceState
import android.provider.Settings
import android.os.SystemClock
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
    /** La app de Teléfono del fabricante recibió el código y lo envía ella. */
    SystemApp,
    /** La app de Teléfono del fabricante se abrió con el código escrito: falta pulsar llamar. */
    SystemAppPrefilled,
}

/** Errores que se pueden diagnosticar. */
enum class CodeError {
    Invalid, MissingHash, TooLong, NoPermission, NoSim, SimNotReady,
    /**
     * La API USSD devolvió USSD_RETURN_FAILURE. Android no da el motivo: puede ser un menú del
     * operador (la API los informa como fallo), otra sesión USSD aún abierta, o un rechazo real.
     */
    UssdFailed,
    ServiceUnavailable, NotConfirmed, Restricted, NotDefaultDialer, ExecutionFailed,
    /** Modo avión o radio apagada: no se envía nada. */
    RadioOff,
    /** Ya hay un código en curso o se acaba de enviar el mismo: no se duplica. */
    Busy,
    /** Hay varias SIM y no se sabe por cuál enviarlo. */
    ChooseSim,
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
    /** Mismo código otra vez antes de este tiempo = doble pulsación: no se envía dos veces. */
    private const val DUPLICATE_WINDOW_MS = 3_000L

    private val inFlight = AtomicBoolean(false)
    @Volatile private var lastSent: Pair<String, Long>? = null

    /** Momento del último USSD_RETURN_FAILURE (para que la interfaz espere antes de reintentar). */
    @Volatile var lastUssdFailureAt: Long = 0L
        private set

    /**
     * Envía [input] por [sim] (null = la única SIM, o la predeterminada de voz).
     * [route] decide los USSD: [UssdRoute.InApp] solo para códigos de respuesta única.
     */
    suspend fun run(context: Context, input: String, sim: SimLine?, route: UssdRoute = UssdRoute.System): CodeOutcome {
        val app = context.applicationContext
        val analysis = MmiClassifier.analyze(input)
        val code = analysis.code
        when (CodeRouting.pathFor(analysis.kind, route)) {
            CodePath.Invalid -> return CodeOutcome.Failed(
                when (analysis.problem) {
                    CodeProblem.MissingHash -> CodeError.MissingHash
                    CodeProblem.TooLong -> CodeError.TooLong
                    else -> CodeError.Invalid
                },
                canOpenSystemDialer = false, sim = sim,
            )
            CodePath.SystemDialerOnly -> return CodeOutcome.Failed(CodeError.Restricted, canOpenSystemDialer = hasSystemDialer(app), sim = sim)
            else -> Unit
        }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return CodeOutcome.Failed(CodeError.NoPermission, false, sim)
        }
        if (analysis.kind == CodeKind.DialerSecret) return secret(app, code, sim)

        val lines = SimCards.lines(app)
        if (SimCards.canReadSims(app) && lines.isEmpty()) return CodeOutcome.Failed(CodeError.NoSim, false, sim)
        // SIM explícita; si no, la única; si hay dos, la predeterminada de voz o se pide elegir.
        val target = sim ?: lines.singleOrNull() ?: run {
            val voice = SubscriptionManager.getDefaultVoiceSubscriptionId()
            lines.firstOrNull { it.subscriptionId == voice }
        }
        if (target == null && lines.size > 1) return CodeOutcome.Failed(CodeError.ChooseSim, false, null)
        if (target != null && !target.ready) return CodeOutcome.Failed(CodeError.SimNotReady, false, target)
        if (radioOff(app, target)) return CodeOutcome.Failed(CodeError.RadioOff, false, target)

        // Sin duplicados: una petición a la vez y nunca el mismo código dos veces seguidas.
        val now = SystemClock.elapsedRealtime()
        lastSent?.let { (last, at) -> if (last == code && now - at < DUPLICATE_WINDOW_MS) return CodeOutcome.Failed(CodeError.Busy, false, target) }
        if (!inFlight.compareAndSet(false, true)) return CodeOutcome.Failed(CodeError.Busy, false, target)
        lastSent = code to now
        try {
            val path = CodeRouting.pathFor(analysis.kind, route)
            val outcome = when (path) {
                CodePath.UssdApi -> ussd(app, code, target)
                CodePath.Telecom -> viaTelecom(app, code, target)
                CodePath.SystemDialerApp -> viaSystemApp(app, code, target)
                else -> CodeOutcome.Failed(CodeError.Invalid, false, target)
            }
            CodeLog.add(app, code, target, path.name, outcome)
            return outcome
        } finally {
            inFlight.set(false)
        }
    }

    /** Modo avión o radio de la SIM apagada (estado POWER_OFF). Ante la duda, no bloquea. */
    @SuppressLint("MissingPermission")
    private fun radioOff(context: Context, sim: SimLine?): Boolean {
        val airplane = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }.getOrDefault(false)
        if (airplane) return true
        val base = context.getSystemService(TelephonyManager::class.java) ?: return false
        val tm = sim?.let { runCatching { base.createForSubscriptionId(it.subscriptionId) }.getOrNull() } ?: base
        val state = runCatching { tm.serviceState?.state }.getOrNull() ?: return false
        return state == ServiceState.STATE_POWER_OFF
    }

    @SuppressLint("MissingPermission")
    private suspend fun ussd(context: Context, code: String, sim: SimLine?): CodeOutcome {
        val base = context.getSystemService(TelephonyManager::class.java)
            ?: return CodeOutcome.Failed(CodeError.ExecutionFailed, hasSystemDialer(context), sim)
        // Siempre por la suscripción de la SIM elegida: sin ella, Android usa la predeterminada.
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
                        val error = if (failureCode == TelephonyManager.USSD_ERROR_SERVICE_UNAVAIL) {
                            CodeError.ServiceUnavailable
                        } else {
                            lastUssdFailureAt = SystemClock.elapsedRealtime()
                            CodeError.UssdFailed
                        }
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

    /**
     * Entrega el código a la app de Teléfono del fabricante (en Samsung, la que procesa los menús
     * USSD sin el aviso de error). Si esa app acepta ACTION_CALL lo envía ella; si no, se abre
     * con el código escrito y el usuario pulsa llamar. Nunca se da por enviado sin más.
     */
    @SuppressLint("MissingPermission")
    private fun viaSystemApp(context: Context, code: String, sim: SimLine?): CodeOutcome {
        val target = systemDialers(context).firstOrNull() ?: return viaTelecom(context, code, sim)
        val uri = Uri.fromParts("tel", code, null)
        val handle = sim?.let { phoneAccountFor(context, it) }
        val call = Intent(Intent.ACTION_CALL, uri).setPackage(target.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .apply { handle?.let { putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) } }
        @Suppress("DEPRECATION")
        val accepts = runCatching { context.packageManager.resolveActivity(call, 0) }.getOrNull() != null
        if (accepts && runCatching { context.startActivity(call) }.isSuccess) return CodeOutcome.HandedOff(CodeMethod.SystemApp, sim)
        val dial = Intent(Intent.ACTION_DIAL, uri).setComponent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (runCatching { context.startActivity(dial) }.isSuccess) {
            CodeOutcome.HandedOff(CodeMethod.SystemAppPrefilled, sim)
        } else {
            CodeOutcome.Failed(CodeError.ExecutionFailed, false, sim)
        }
    }

    /** ¿Hay app de Teléfono del fabricante a la que entregar los menús? */
    fun hasSystemApp(context: Context): Boolean = hasSystemDialer(context)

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
        // Antes de Android 11: el id de la cuenta suele ser el id de suscripción o el ICCID. En el
        // último recurso solo cuentan las cuentas de SIM (no SIP ni apps de VoIP).
        val simHandles = handles.filter { h ->
            runCatching { telecom.getPhoneAccount(h)?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) }.getOrNull() == true
        }
        return handles.firstOrNull { it.id == sim.subscriptionId.toString() } ?: simHandles.getOrNull(sim.slot)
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

    /** Nombre visible de la app de Teléfono del sistema («Teléfono»), si la hay. */
    fun systemDialerLabel(context: Context): String? {
        val target = systemDialers(context).firstOrNull() ?: return null
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationInfo(target.packageName, 0).loadLabel(pm).toString()
        }.getOrNull()
    }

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
