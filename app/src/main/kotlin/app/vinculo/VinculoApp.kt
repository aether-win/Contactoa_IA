package app.vinculo

import android.app.Application

class VinculoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this) // primero: así queda registrado cualquier error posterior
        container = AppContainer(this)
    }
}
