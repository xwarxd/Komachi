package mihon.feature.translation

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import mihon.app.di.AppGraph
import mihon.core.metro.metroGraph
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the app running and shows a notification for as long as [TranslationManager] has work. Stopping the worker,
 * from the notification or by the system, stops that work.
 */
class TranslationWorker(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var manager: TranslationManager

    init {
        graph.inject(this)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = ForegroundInfo(
        Notifications.ID_TRANSLATION_PROGRESS,
        TranslationNotifier.progressNotification(applicationContext, id, manager.job.value, manager.queue.value.size),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
    )

    override suspend fun doWork(): Result {
        if (!manager.isWorking) return Result.success()
        try {
            setForegroundSafely()
            while (manager.isWorking) {
                applicationContext.notify(
                    Notifications.ID_TRANSLATION_PROGRESS,
                    TranslationNotifier.progressNotification(
                        applicationContext,
                        id,
                        manager.job.value,
                        manager.queue.value.size,
                    ),
                )
                delay(1.seconds)
            }
        } catch (e: CancellationException) {
            manager.cancel()
            throw e
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "Translation"

        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<TranslationWorker>()
                .addTag(TAG)
                .build()
            // Not REPLACE, which would stop the running worker and the work with it
            WorkManager.getInstance(context)
                .enqueueUniqueWork(TAG, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
