package app.vinculo.core.messaging.scheduling

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.vinculo.core.messaging.Messaging
import java.util.concurrent.TimeUnit

/**
 * Envía un mensaje programado. Es el respaldo de [ExactSchedule]: WorkManager sobrevive a
 * reinicios, pero Android puede retrasarlo unos minutos en ahorro de energía. Quien llega
 * primero (alarma exacta o este trabajador) «reclama» el mensaje borrándolo de la lista de
 * programados antes de enviarlo, así nunca se envía dos veces.
 */
class ScheduledSendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1)
        val messaging = Messaging.get(applicationContext)
        val item = messaging.database.scheduled().get(id) ?: return Result.success()
        if (messaging.database.scheduled().delete(id) == 0) return Result.success() // ya lo envió la alarma
        ExactSchedule.cancel(applicationContext, id)
        val sent = messaging.repository.send(item.threadId, item.body, item.subscriptionId)
        return if (sent.isSuccess) Result.success() else Result.failure()
    }

    companion object {
        private const val KEY_ID = "id"

        private fun name(id: Long) = "programado-$id"

        fun schedule(context: Context, id: Long, sendAt: Long) {
            val delay = (sendAt - System.currentTimeMillis()).coerceAtLeast(0)
            val request = OneTimeWorkRequestBuilder<ScheduledSendWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_ID to id))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(name(id), ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context, id: Long) {
            WorkManager.getInstance(context).cancelUniqueWork(name(id))
        }
    }
}
