package app.sable.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.sable.data.Notifier
import app.sable.db.SableDatabase
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Notifie un engagement extrait d'un SMS à son échéance (rendez-vous,
 * rappel…). Les engagements sans date (dueAt = 0) ne sont jamais notifiés.
 */
class EngagementWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1L)
        if (id <= 0L) return Result.success()
        val db = SableDatabase.create(applicationContext)
        val engagement = db.engagements().pending().firstOrNull { it.id == id } ?: return Result.success()
        Notifier(applicationContext).notifyEngagement(
            engagementId = engagement.id,
            conversationId = engagement.conversationId,
            title = engagement.title,
            address = engagement.address,
        )
        return Result.success()
    }

    companion object {
        private const val KEY_ID = "engagement_id"

        /** Planifie la notification à l'échéance ; remplace tout plan existant. */
        fun schedule(context: Context, engagementId: Long, dueAt: Long) {
            if (engagementId <= 0L || dueAt <= System.currentTimeMillis()) return
            val delay = Duration.ofMillis(dueAt - System.currentTimeMillis()).toMinutes().coerceAtLeast(1L)
            val request = OneTimeWorkRequestBuilder<EngagementWorker>()
                .setInitialDelay(delay, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_ID to engagementId))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "engagement-$engagementId",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun cancel(context: Context, engagementId: Long) {
            WorkManager.getInstance(context).cancelUniqueWork("engagement-$engagementId")
        }

        /** Replanifie tous les engagements futurs au démarrage de l'app. */
        suspend fun rescheduleAll(context: Context) {
            val db = SableDatabase.create(context)
            for (engagement in db.engagements().pending()) {
                if (engagement.dueAt > 0L) {
                    schedule(context, engagement.id, engagement.dueAt)
                }
            }
        }
    }
}
