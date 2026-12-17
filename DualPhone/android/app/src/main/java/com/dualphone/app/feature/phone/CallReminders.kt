package com.dualphone.app.feature.phone

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.android.EntryPointAccessors
import java.util.concurrent.TimeUnit

/**
 * Chantier T7 : rappel post-appel. Le worker WorkManager notifie
 * « Rappeler X » avec une action d'appel direct (CALL_PHONE déjà requise
 * par l'app pour placer ses appels).
 */
class CallReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val name = inputData.getString(KEY_NAME).orEmpty()
        val number = inputData.getString(KEY_NUMBER)
        val entry = EntryPointAccessors.fromApplication(
            applicationContext,
            com.dualphone.app.feature.phone.HubEntry::class.java,
        )
        entry.callNotifier().reminder(name, number)
        return Result.success()
    }

    companion object {
        const val KEY_NAME = "name"
        const val KEY_NUMBER = "number"
        const val WORK_PREFIX = "dualphone_call_reminder_"
    }
}

/** Planification des rappels « Rappeler X » : une demande unique par numéro. */
object CallReminderScheduler {

    /** Programme un rappel dans [delayMs] ; remplace un rappel en attente pour le même numéro. */
    fun schedule(context: Context, number: String?, name: String?, delayMs: Long) {
        if (delayMs <= 0L) return
        val workName = workNameFor(number)
        val request = OneTimeWorkRequestBuilder<CallReminderWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    CallReminderWorker.KEY_NAME to name.orEmpty(),
                    CallReminderWorker.KEY_NUMBER to number.orEmpty(),
                ),
            )
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, request)
    }

    /** Annule le rappel en attente pour ce numéro (s'il existe). */
    fun cancel(context: Context, number: String?) {
        WorkManager.getInstance(context).cancelUniqueWork(workNameFor(number))
    }

    private fun workNameFor(number: String?): String =
        CallReminderWorker.WORK_PREFIX +
            (number?.filter(Char::isDigit)?.takeIf { it.isNotEmpty() } ?: "any")

    const val TAG = "call_reminder"
}
