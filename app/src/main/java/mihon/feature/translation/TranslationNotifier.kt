package mihon.feature.translation

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.WorkManager
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.util.UUID
import mihon.icons.materialsymbols.R as MaterialSymbolsR

internal object TranslationNotifier {

    fun progressNotification(
        context: Context,
        workerId: UUID,
        job: TranslationJob?,
        queued: Int,
    ): Notification = context.notificationBuilder(Notifications.CHANNEL_TRANSLATION_PROGRESS) {
        setSmallIcon(R.drawable.ic_komachi)
        setContentTitle(job?.title ?: context.stringResource(MR.strings.translations))
        setContentText(job?.message)
        if (queued > 0) setSubText(context.stringResource(MR.strings.translation_queued_count, queued))
        setProgress(job?.total ?: 0, job?.current ?: 0, job?.progress == null)
        setOngoing(true)
        setOnlyAlertOnce(true)
        setContentIntent(openIntent(context, TranslationActivity.newIntent(context), 0))
        addAction(
            MaterialSymbolsR.drawable.rounded_close,
            context.stringResource(MR.strings.action_cancel),
            WorkManager.getInstance(context).createCancelPendingIntent(workerId),
        )
    }.build()

    fun showResult(context: Context, message: TranslationMessage, title: String?) {
        // One per project, so a queue of chapters doesn't leave only the last one's result
        val id = message.work?.hashCode() ?: Notifications.ID_TRANSLATION_RESULT
        context.notify(id, Notifications.CHANNEL_TRANSLATION_RESULT) {
            setSmallIcon(R.drawable.ic_komachi)
            setContentTitle(title ?: context.stringResource(MR.strings.translations))
            setContentText(message.text)
            setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
            setAutoCancel(true)
            setContentIntent(openIntent(context, TranslationActivity.newIntent(context, message.work), id))
        }
    }

    private fun openIntent(context: Context, intent: Intent, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
