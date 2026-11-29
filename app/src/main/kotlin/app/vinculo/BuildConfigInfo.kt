package app.vinculo

import android.content.Context

/** Datos de la versión instalada (sin depender de BuildConfig). */
object BuildConfigInfo {
    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
}
