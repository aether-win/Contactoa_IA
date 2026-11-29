package app.vinculo

import android.app.Application
import app.vinculo.core.calls.CallUi
import app.vinculo.feature.incall.CallOverlayController

class VinculoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this) // primero: así queda registrado cualquier error posterior
        container = AppContainer(this)
        // Ventana flotante de llamada (ventana emergente y mini ventana): la pinta :feature:incall.
        CallUi.overlay = CallOverlayController(this)
    }
}
