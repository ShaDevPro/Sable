package app.sable.worker

import android.content.Context
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.sable.SableApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OtpCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SableApp
        app.graph.messaging.deleteExpiredOtps()
        return Result.success()
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SableApp
        val settings = app.graph.settings.get()
        if (settings.backupTree.isBlank() || settings.backupDays <= 0) return Result.success()
        val tree = android.net.Uri.parse(settings.backupTree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = "sable-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json"
        val uri = runCatching {
            DocumentsContract.createDocument(applicationContext.contentResolver, parent, "application/json", name)
        }.getOrNull() ?: return Result.retry()
        val pass = settings.backupPass.takeIf { it.isNotBlank() }?.let {
            runCatching { app.graph.vault.decrypt(it) }.getOrNull()
        }
        return runCatching {
            app.graph.backup.exportJson(uri, pass)
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
