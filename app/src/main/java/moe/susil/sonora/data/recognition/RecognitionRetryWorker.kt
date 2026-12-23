package moe.susil.sonora.data.recognition

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** No microphone access in this worker. Only the user-approved fingerprint is retried. */
class RecognitionRetryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val scope = inputData.getString("scope") ?: return Result.failure()
        val id = inputData.getString("id") ?: return Result.failure()
        val history = RecognitionHistory.forWorker(applicationContext, scope)
        val item = history.pending().firstOrNull { it.id == id } ?: return Result.success()
        if (runAttemptCount >= 4) {
            history.finishPending(id, null)
            return Result.success()
        }
        return when (val result = SongRecognizer.matchFingerprint(item.fingerprint)) {
            is RecognitionResult.Found -> {
                history.finishPending(id, result.match)
                Result.success()
            }
            is RecognitionResult.DeferredMatch, RecognitionResult.RateLimited -> Result.retry()
            RecognitionResult.NoMatch, RecognitionResult.Failed -> {
                history.finishPending(id, null)
                Result.success()
            }
        }
    }
}

/** Prune expired fingerprints even if the network never returns. No I/O to the recognition service. */
class RecognitionExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val scope = inputData.getString("scope") ?: return Result.failure()
        RecognitionHistory.forWorker(applicationContext, scope).pending()
        return Result.success()
    }
}

internal object RecognitionRetry {
    private fun tag(scope: String) = "sonora-recognition-" + scope

    fun schedule(context: Context, scope: String, item: PendingRecognition) {
        val work = OneTimeWorkRequestBuilder<RecognitionRetryWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf("scope" to scope, "id" to item.id))
            .addTag(tag(scope))
            .build()
        val manager = WorkManager.getInstance(context)
        manager.enqueueUniqueWork(tag(scope) + "-" + item.id, ExistingWorkPolicy.KEEP, work)
        val delay = (item.createdAt + PENDING_MAX_AGE_MS - System.currentTimeMillis()).coerceAtLeast(0L)
        val cleanup = OneTimeWorkRequestBuilder<RecognitionExpiryWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("scope" to scope))
            .addTag(tag(scope))
            .build()
        manager.enqueueUniqueWork(tag(scope) + "-expiry-" + item.id, ExistingWorkPolicy.KEEP, cleanup)
    }

    fun cancel(context: Context, scope: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag(tag(scope))
    }
}
